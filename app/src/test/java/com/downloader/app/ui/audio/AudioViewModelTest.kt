package com.downloader.app.ui.audio

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.work.testing.WorkManagerTestInitHelper
import com.downloader.app.AppContainer
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.download.spec
import com.downloader.app.forgetFileRoots
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** With a player of its own in place of the service, which Robolectric does not connect to. */
@RunWith(RobolectricTestRunner::class)
class AudioViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = ViewModelStore()
    private val unplayable = MutableStateFlow<Set<String>>(emptySet())
    private val told = mutableListOf<String>()
    private var tracks = emptyMap<String, AudioTrack>()
    private lateinit var container: AppContainer
    private lateinit var player: ExoPlayer
    private val scope = MainScope()
    private lateinit var positions: AudioPositions
    private lateinit var sleep: SleepTimer

    /** What [positions] saved, by download id. */
    private val kept = mutableMapOf<Long, Long>()

    @Before
    fun setUp() {
        forgetDataStore("DataStoreSettingsRepositoryKt", "settingsDataStore")
        forgetDataStore("DataStorePlaybackStoreKt", "playbackDataStore")
        forgetFileRoots()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        container = AppContainer(app)
        runBlocking { container.scope.coroutineContext.job.children.toList().joinAll() }
        player = ExoPlayer.Builder(app).build()
        positions = AudioPositions(player, scope) { id, position, _ -> kept[id] = position }
        sleep = SleepTimer(MutableStateFlow(null), scope, setVolume = {}, pause = {})
        player.addListener(AudioSkipper(player, unplayable, { it.movedTo(tracks) }, positions::of, sleep::onTrackEnd) { told += it })
        player.addListener(positions)
    }

    @After
    fun tearDown() {
        scope.cancel()
        store.clear()
        player.release()
        runBlocking {
            container.scope.coroutineContext.job.cancelAndJoin()
            container.watchers.coroutineContext.job.cancelAndJoin()
        }
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    /** The app keeps one instance per process, which would bring the values of the previous test along. */
    private fun forgetDataStore(file: String, property: String) {
        val delegate = Class.forName("com.downloader.app.data.$file").getDeclaredField("$property\$delegate")
            .apply { isAccessible = true }.get(null)!!
        delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, null)
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(2_000) {
            // The player looks for errors on a timer, which only runs out when this clock moves.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
            if (condition()) return
            Thread.sleep(5)
        }
        throw AssertionError("Never happened: $what")
    }

    /** Silence needs no decoder. */
    private fun silence(minutes: Int = 1): ByteArray {
        val rate = 4_000
        val size = minutes * 60 * rate
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(rate).putInt(rate).putShort(1).putShort(8)
            .put("data".toByteArray()).putInt(size)
            .put(ByteArray(size) { 128.toByte() })
            .array()
    }

    private fun download(title: String, content: ByteArray = silence()): DownloadRecord = runBlocking {
        val spec = spec(Platform.YOUTUBE, inGallery = false).copy(kind = MediaKind.AUDIO, title = title, fileName = title)
        val id = container.downloads.enqueue(listOf(spec)).single()
        assertEquals(id, container.downloads.claimNext(setOf(spec.platform))?.id)
        val temp = File(app.cacheDir, "download-$id").apply { writeBytes(content) }
        val media = container.storage.save(temp, MediaMeta(spec.platform, spec.kind, null, title, "mp3"), toGallery = false)
        assertTrue(container.downloads.markDone(id, media))
        container.downloads.get(id)!!
    }

    private val DownloadRecord.uri get() = media!!.uri

    private fun create(uri: String?, saved: SavedStateHandle = SavedStateHandle()): AudioViewModel {
        val factory = viewModelFactory {
            initializer { AudioViewModel(app, container, uri, saved, unplayable, connect = { player }) }
        }
        val viewModel = ViewModelProvider(store, factory)[AudioViewModel::class.java]
        waitUntil("the screen opens") { viewModel.screen.value != AudioScreen.Loading }
        return viewModel
    }

    private val AudioViewModel.ready get() = screen.value as AudioScreen.Ready
    private fun playerTitles() = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaMetadata.title.toString() }

    @Test
    fun `the tapped audio plays in a queue with all the others`() {
        download("Satu")
        val second = download("Dua")
        download("Tiga")

        val viewModel = create(second.uri)

        assertEquals(listOf("Tiga", "Dua", "Satu"), viewModel.ready.queue.map { it.title })
        assertEquals("Dua", viewModel.ready.track.title)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun `audio that is already playing goes on and only the queue around it changes`() {
        val first = download("Satu")
        val viewModel = create(first.uri)
        waitUntil("the file is read") { player.duration > 0 }
        player.seekTo(20_000)
        download("Dua")

        viewModel.open(first.uri)

        waitUntil("the new download joins the queue") { playerTitles() == listOf("Dua", "Satu") }
        assertEquals("Satu", player.currentMediaItem?.mediaMetadata?.title)
        assertTrue("it did not start over", player.currentPosition >= 20_000)
    }

    @Test
    fun `audio that was left in the middle is opened there`() {
        val record = download("Satu")
        runBlocking { container.playback.setPosition(record.id, 20_000, 60_000) }

        create(record.uri)

        assertTrue(player.currentPosition >= 20_000)
    }

    @Test
    fun `long audio is remembered by its own id when another one starts`() {
        val long = download("Panjang", silence(minutes = 20))
        val short = download("Pendek")
        positions.load(emptyMap())
        val viewModel = create(long.uri)
        waitUntil("the file is read") { player.duration > 0 }
        viewModel.seekTo(600_000)

        viewModel.previousTrack()
        waitUntil("the other audio is open") { viewModel.ready.track.id == short.id.toString() && player.duration > 0 }

        assertEquals(setOf(long.id), kept.keys)
        assertTrue("kept at ${kept[long.id]}", kept.getValue(long.id) in 600_000L..700_000L)
        viewModel.next()
        assertTrue("it goes on", player.currentPosition >= 600_000)
    }

    @Test
    fun `tapping the open audio in the queue leaves it where it is`() {
        val long = download("Panjang", silence(minutes = 20))
        positions.load(emptyMap())
        val viewModel = create(long.uri)
        waitUntil("the file is read") { player.duration > 0 }
        viewModel.seekTo(600_000)
        player.pause()

        viewModel.jumpTo(viewModel.ready.index)

        assertTrue(player.playWhenReady)
        assertTrue(player.currentPosition >= 600_000)
        assertTrue("kept at ${kept[long.id]}", kept.getValue(long.id) >= 600_000)
    }

    @Test
    fun `skipping a broken file goes to where the next one was left`() {
        val long = download("Panjang", silence(minutes = 20))
        val broken = download("Rusak", "bukan audio".toByteArray())
        positions.load(mapOf(long.id to 600_000L))

        create(broken.uri)

        waitUntil("the next audio is loaded") { player.currentMediaItem?.mediaId == long.id.toString() && player.duration > 0 }
        assertTrue(player.currentPosition >= 600_000)
        assertFalse("nothing was forgotten", kept[long.id] == 0L)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun `a timer for this audio also stops when it breaks off`() {
        val next = download("Utuh")
        val broken = download("Rusak", "bukan audio".toByteArray())
        sleep.set(Sleep.AfterTrack)

        create(broken.uri)

        waitUntil("the next audio is loaded") { player.currentMediaItem?.mediaId == next.id.toString() && player.duration > 0 }
        assertFalse(player.playWhenReady)
        assertFalse("the timer is done", sleep.stopsAfterTrack)
    }

    @Test
    fun `what comes next follows the player and not the list`() {
        val first = download("Satu")
        download("Dua")
        val viewModel = create(first.uri)
        assertEquals("nothing follows the last one", null, viewModel.ready.upNext)

        player.repeatMode = Player.REPEAT_MODE_ALL
        waitUntil("the queue starts over") { viewModel.ready.upNext?.title == "Dua" }

        player.repeatMode = Player.REPEAT_MODE_ONE
        waitUntil("only this one plays") { viewModel.ready.upNext == null }
    }

    @Test
    fun `a file that is gone closes the screen`() {
        val only = download("Satu")
        runBlocking { container.storage.delete(only.media!!) }

        assertEquals(AudioScreen.Closed("File sudah tidak ada di HP ini"), create(only.uri).screen.value)
    }

    @Test
    fun `without anything to show the screen closes quietly`() = assertEquals(AudioScreen.Closed(null), create(null).screen.value)

    @Test
    fun `after Android stopped the app the last audio is back but does not play`() {
        val first = download("Satu")
        val second = download("Dua")
        val saved = SavedStateHandle(mapOf("opened" to true, "uri" to first.uri))

        val viewModel = create(second.uri, saved)

        assertEquals("Satu", viewModel.ready.track.title)
        assertFalse(player.playWhenReady)
    }

    @Test
    fun `a broken file is skipped`() {
        download("Utuh")
        val broken = download("Rusak", "bukan audio".toByteArray())

        create(broken.uri)

        waitUntil("the next audio is loaded") { player.currentMediaItem?.mediaMetadata?.title == "Utuh" && player.duration > 0 }
        assertEquals(listOf("\"Rusak\" tidak bisa diputar, jadi dilewati"), told)
    }

    @Test
    fun `a queue of broken files ends even while it repeats`() {
        val first = download("Satu", "bukan audio".toByteArray())
        val second = download("Dua", "bukan audio".toByteArray())
        player.repeatMode = Player.REPEAT_MODE_ALL

        create(second.uri)

        waitUntil("the player gives up") { !player.playWhenReady }
        assertEquals(setOf(first.id.toString(), second.id.toString()), unplayable.value)
        assertEquals(2, told.size)
    }

    /** As moving to another folder does: a new file, and the old one is gone. */
    private fun move(record: DownloadRecord) {
        val old = record.media!!
        val name = "moved-${record.id}.mp3"
        val file = File(app.filesDir, name).apply { writeBytes(silence()) }
        runBlocking { container.storage.delete(old) }
        tracks = tracks + (record.id.toString() to audioQueue(listOf(record)).single().copy(uri = file.toURI().toString()))
    }

    @Test
    fun `audio that was moved while it waited plays from its new place`() {
        val moved = download("Pindah")
        val open = download("Terbuka")
        create(open.uri)
        waitUntil("the open audio is loaded") { player.duration > 0 }

        move(moved)
        player.followMoves(tracks)
        player.seekToNextMediaItem()

        waitUntil("the moved audio is loaded") { player.currentMediaItem?.mediaMetadata?.title == "Pindah" && player.duration > 0 }
        assertEquals(emptyList<String>(), told)
    }

    @Test
    fun `the open audio is found again after it was moved`() {
        val record = download("Satu")
        move(record)
        val old = audioQueue(listOf(record)).single().toMediaItem()

        player.setMediaItem(old, 20_000)
        player.prepare()

        waitUntil("the moved audio is loaded") { player.duration > 0 }
        assertEquals(20_000, player.currentPosition)
        assertEquals(emptyList<String>(), told)
    }

    @Test
    fun `opening audio again after it was moved goes on where it was`() {
        val record = download("Satu")
        val viewModel = create(record.uri)
        waitUntil("the audio is loaded") { player.duration > 0 }
        viewModel.seekTo(20_000)

        runBlocking { container.manager.move(record.id, toGallery = true) }
        val moved = runBlocking { container.downloads.get(record.id)!!.media!!.uri }
        assertTrue(moved != record.uri)
        assertEquals(moved, runBlocking { viewModel.trackToShare()?.uri })

        viewModel.open(moved)
        waitUntil("the player has the new address") { player.currentMediaItem?.toTrack()?.uri == moved }
        assertTrue(player.currentPosition >= 20_000)
    }
}
