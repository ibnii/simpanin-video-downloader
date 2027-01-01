package com.downloader.app.ui.player

import android.os.Looper
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.work.testing.WorkManagerTestInitHelper
import com.downloader.app.core.DramaWatch
import com.downloader.app.forgetFileRoots
import com.downloader.app.AppContainer
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.download.spec
import com.downloader.app.ui.downloads.extractEpisodeNumber
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The clock of the main thread stands still until a test moves it, while files and databases work on real threads. */
@RunWith(RobolectricTestRunner::class)
class PlayerViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = ViewModelStore()
    private lateinit var container: AppContainer

    @Before
    fun setUp() {
        forgetDataStore("DataStoreSettingsRepositoryKt", "settingsDataStore")
        forgetDataStore("DataStorePlaybackStoreKt", "playbackDataStore")
        forgetFileRoots()
        // Never reports a network, so whatever gets queued here stays queued.
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        container = AppContainer(app)
        finishSaving()
    }

    @After
    fun tearDown() {
        store.clear()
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

    private fun waitUntil(what: String, stepMs: Long = 0, condition: () -> Boolean) {
        repeat(2_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(stepMs))
            if (condition()) return
            Thread.sleep(5)
        }
        throw AssertionError("Never happened: $what")
    }

    private fun passSeconds(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    /** Everything the app saves on its own runs in this scope, and none of it runs forever. */
    private fun finishSaving() = runBlocking { container.scope.coroutineContext.job.children.toList().joinAll() }

    /** A minute of silence. It needs no decoder to be recognized, so the player knows its duration. */
    private fun silence(): ByteArray {
        val size = 60_000
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(1_000).putInt(1_000).putShort(1).putShort(8)
            .put("data".toByteArray()).putInt(size)
            .put(ByteArray(size) { 128.toByte() })
            .array()
    }

    private fun download(spec: DownloadSpec): DownloadRecord = runBlocking {
        val id = container.downloads.enqueue(listOf(spec)).single()
        assertEquals(id, container.downloads.claimNext(setOf(spec.platform))?.id)
        val temp = File(app.cacheDir, "download-$id").apply { writeBytes(silence()) }
        val media = container.storage.save(temp, MediaMeta(spec.platform, spec.kind, spec.folder, spec.fileName, "mp4"), toGallery = false)
        assertTrue(container.downloads.markDone(id, media))
        container.downloads.get(id)!!
    }

    private fun downloadVideo() = download(spec(Platform.YOUTUBE, inGallery = false).copy(title = "Liburan", fileName = "Liburan"))

    private fun downloadEpisode(number: Int) = download(
        spec(Platform.PINEDRAMA, inGallery = false).copy(
            title = "$DRAMA - Episode $number", folder = DRAMA, fileName = "$DRAMA - E${number.toString().padStart(3, '0')}",
        ),
    )

    private val DownloadRecord.uri get() = media!!.uri
    private val DownloadRecord.watchKey get() = "watch:$id"

    /** The record stays, as after deleting the file in a gallery. */
    private fun deleteOutside(record: DownloadRecord) = runBlocking { container.storage.delete(record.media!!) }

    private fun open(source: VideoSource, measure: suspend (String) -> Float? = { readLoudness(app, it.toUri()) }): PlayerViewModel {
        val factory = viewModelFactory { initializer { PlayerViewModel(app, container, source, measure) } }
        val viewModel = ViewModelProvider(store, factory)[PlayerViewModel::class.java]
        waitUntil("the screen opens") { viewModel.screen.value != PlayerScreen.Loading }
        return viewModel
    }

    private fun open(record: DownloadRecord) = open(VideoSource.Download(record.uri))

    private val PlayerViewModel.loadedUri get() = player.currentMediaItem?.localConfiguration?.uri?.toString()
    private val PlayerViewModel.drama get() = screen.value as PlayerScreen.Drama
    private val PlayerViewModel.pageKeys get() = drama.pages.map { it.key }

    private fun seen() = runBlocking { container.playback.history.first().of(Platform.PINEDRAMA, DRAMA) }

    private fun lastEpisode() = seen().last

    @Test
    fun `a video of the user opens and is loaded`() {
        val video = downloadVideo()

        val viewModel = open(video)

        assertEquals(PlayerScreen.Video("Liburan", video.uri), viewModel.screen.value)
        waitUntil("the video is loaded") { viewModel.loadedUri == video.uri }
        assertEquals(video.id, viewModel.playback.value.recordId)
    }

    @Test
    fun `an unknown address is missing`() {
        downloadVideo()

        assertEquals(PlayerScreen.Missing, open(VideoSource.Download("content://unknown/1")).screen.value)
    }

    @Test
    fun `a video deleted outside the app is missing`() {
        val video = downloadVideo()
        deleteOutside(video)

        assertEquals(PlayerScreen.Missing, open(video).screen.value)
    }

    @Test
    fun `a playback error means missing only when the file is gone`() {
        val video = downloadVideo()
        val viewModel = open(video)
        waitUntil("the video is loaded") { viewModel.loadedUri == video.uri }
        val error = PlaybackException("broken", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)

        viewModel.onPlayerError(error)
        waitUntil("the error is shown") { viewModel.playback.value.failed }
        assertTrue(viewModel.screen.value is PlayerScreen.Video)

        deleteOutside(video)
        viewModel.onPlayerError(error)
        waitUntil("the video is missing") { viewModel.screen.value == PlayerScreen.Missing }
        assertNull(viewModel.loadedUri)
    }

    @Test
    fun `a video that was moved while it was open goes on from its new place`() {
        val video = downloadVideo()
        val viewModel = open(video)
        waitUntil("the video is loaded") { viewModel.loadedUri == video.uri }
        val moved = runBlocking {
            container.storage.copy(video.media!!, toGallery = false).also { container.downloads.updateMedia(video.id, it) }
        }
        deleteOutside(video)

        viewModel.onPlayerError(PlaybackException("broken", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED))

        waitUntil("the video is loaded again") { viewModel.loadedUri == moved.uri }
        assertFalse(viewModel.playback.value.failed)
    }

    @Test
    fun `a drama opens without any of its missing episodes`() {
        val first = downloadEpisode(1)
        val missing = downloadEpisode(2)
        val third = downloadEpisode(3)
        deleteOutside(missing)

        // The first pages already count, because the player may return to a saved page number.
        assertEquals(listOf(first.watchKey, "gap:2", third.watchKey, "gap:4"), open(third).pageKeys)
    }

    @Test
    fun `a drama opens on the chosen episode with the gaps around it`() {
        val second = downloadEpisode(2)
        val fifth = downloadEpisode(5)

        val viewModel = open(fifth)

        assertEquals(DRAMA, viewModel.drama.title)
        assertEquals(fifth.watchKey, viewModel.drama.startKey)
        assertEquals(
            listOf(
                DramaPage.Gap(1, 1, null), DramaPage.Watch(second, 2), DramaPage.Gap(3, 4, null),
                DramaPage.Watch(fifth, 5), DramaPage.Gap(6, null, null),
            ),
            viewModel.drama.pages,
        )
    }

    @Test
    fun `an episode deleted outside the app opens as the page that offers it again`() {
        val first = downloadEpisode(1)
        val second = downloadEpisode(2)
        val third = downloadEpisode(3)
        deleteOutside(second)

        val viewModel = open(second)

        assertEquals("gap:2", viewModel.drama.startKey)
        assertEquals(listOf(first.watchKey, "gap:2", third.watchKey, "gap:4"), viewModel.pageKeys)
    }

    @Test
    fun `a drama without any file left is missing`() {
        val only = downloadEpisode(1)
        deleteOutside(only)

        assertEquals(PlayerScreen.Missing, open(only).screen.value)
    }

    @Test
    fun `an episode deleted while the drama is open becomes a gap`() {
        val first = downloadEpisode(1)
        val second = downloadEpisode(2)
        val viewModel = open(first)
        assertEquals(listOf(first.watchKey, second.watchKey, "gap:3"), viewModel.pageKeys)

        deleteOutside(second)
        container.library.check()

        waitUntil("the episode is a gap") { viewModel.pageKeys == listOf(first.watchKey, "gap:2") }
        assertEquals("an open drama keeps its place", first.watchKey, viewModel.drama.startKey)
    }

    @Test
    fun `showing a page remembers its episode and loads only what can be watched`() {
        val first = downloadEpisode(1)
        val third = downloadEpisode(3)
        val viewModel = open(first)

        viewModel.show(first.watchKey)
        waitUntil("the first episode is loaded") { viewModel.loadedUri == first.uri }
        waitUntil("the first episode is remembered") { lastEpisode() == 1 }

        viewModel.show("gap:2")
        assertNull(viewModel.loadedUri)
        assertNull(viewModel.playback.value.recordId)
        waitUntil("the gap is remembered") { lastEpisode() == 2 }

        viewModel.show(third.watchKey)
        waitUntil("the third episode is loaded") { viewModel.loadedUri == third.uri }
        waitUntil("the third episode is remembered") { lastEpisode() == 3 }
    }

    /** Stops [viewModel] at 20 seconds, as when the user leaves the app. */
    @Test
    fun `an episode counts as watched near its end, not when it is skipped`() {
        val first = downloadEpisode(1)
        val second = downloadEpisode(2)
        val viewModel = open(first)
        viewModel.show(first.watchKey)
        waitUntil("the first duration is known", stepMs = 10) { viewModel.player.duration != C.TIME_UNSET }
        viewModel.seekTo(30_000)
        viewModel.show(second.watchKey)
        waitUntil("the second duration is known", stepMs = 10) {
            viewModel.loadedUri == second.uri && viewModel.player.duration != C.TIME_UNSET
        }
        viewModel.seekTo(56_000)
        viewModel.show(first.watchKey)
        finishSaving()

        assertEquals(DramaWatch(last = 1, watched = setOf(2)), seen())
    }

    private fun leaveAt20Seconds(viewModel: PlayerViewModel) {
        waitUntil("the duration is known", stepMs = 10) { viewModel.player.duration != C.TIME_UNSET }
        viewModel.seekTo(20_000)
        assertEquals(20_000, viewModel.player.currentPosition)
        viewModel.onStop()
        finishSaving()
    }

    @Test
    fun `a video of the user continues where it was left`() {
        val video = downloadVideo()
        leaveAt20Seconds(open(video))
        val saved: Long = runBlocking { container.playback.position(video.id) }
        assertEquals(20_000, saved)
        store.clear()

        val again = open(video)

        waitUntil("the video is loaded") { again.loadedUri == video.uri }
        assertEquals(20_000, again.player.currentPosition)
    }

    @Test
    fun `a video of another app keeps no position`() {
        val video = downloadVideo()

        val viewModel = open(VideoSource.Outside(video.uri, "video/mp4"))
        leaveAt20Seconds(viewModel)

        assertEquals(OUTSIDE_ID, viewModel.playback.value.recordId)
        assertTrue(runBlocking { container.playback.progress.first() }.isEmpty())
    }

    /** Opens the drama of [record] as if its 20 episodes were looked up before, which would need the network. */
    private fun openKnownDrama(record: DownloadRecord, episodesAhead: Int): PlayerViewModel {
        runBlocking { container.settings.setEpisodesAhead(episodesAhead) }
        val episodes = (1..20).map { Episode("v$it", it, EpisodeAccess.FREE) }
        val series = ResolvedMedia.Series(Platform.PINEDRAMA, "u", DRAMA, null, "1", episodes)
        return open(record).also {
            PlayerViewModel::class.java.getDeclaredField("resolved").apply { isAccessible = true }.set(it, series)
        }
    }

    private fun queuedEpisodes() = runBlocking { container.downloads.getAll() }
        .filter { it.status == DownloadStatus.QUEUED }.mapNotNull { extractEpisodeNumber(it.spec) }.sorted()

    @Test
    fun `the next episodes are downloaded once an episode was open for ten seconds`() {
        val first = downloadEpisode(1)
        val viewModel = openKnownDrama(first, episodesAhead = 2)

        viewModel.show(first.watchKey)
        passSeconds(9)
        // Leaves a request that came too early the time to show up.
        repeat(20) {
            passSeconds(0)
            assertEquals(emptyList<Int>(), queuedEpisodes())
            Thread.sleep(5)
        }

        passSeconds(2)
        waitUntil("the next episodes are queued") { queuedEpisodes() == listOf(2, 3) }
    }

    @Test
    fun `moving on within ten seconds downloads nothing for the episode that was left`() {
        val first = downloadEpisode(1)
        val tenth = downloadEpisode(10)
        val viewModel = openKnownDrama(first, episodesAhead = 1)

        viewModel.show(first.watchKey)
        passSeconds(9)
        viewModel.show(tenth.watchKey)
        // Long enough for both, had the first not been canceled.
        passSeconds(11)

        waitUntil("an episode is queued") { queuedEpisodes().isNotEmpty() }
        assertEquals(listOf(11), queuedEpisodes())
    }

    @Test
    fun `nothing is downloaded while enough episodes are ready`() {
        val first = downloadEpisode(1)
        val second = downloadEpisode(2)
        downloadEpisode(3)
        val viewModel = openKnownDrama(first, episodesAhead = 2)

        viewModel.show(first.watchKey)
        passSeconds(11)
        // Only one is left after the second episode, so this one does download, and shows that the first did not.
        viewModel.show(second.watchKey)
        passSeconds(11)

        waitUntil("episodes are queued") { queuedEpisodes().isNotEmpty() }
        assertEquals(listOf(4, 5), queuedEpisodes())
    }

    /** How many times as loud the sound is played. */
    private val PlayerViewModel.gain: Float
        get() {
            val volume = PlayerViewModel::class.java.getDeclaredField("volume").apply { isAccessible = true }.get(this)
            return BoostProcessor::class.java.getDeclaredField("target").apply { isAccessible = true }.getFloat(volume)
        }

    private fun savedLoudness(record: DownloadRecord) = runBlocking { container.playback.loudness(record.id) }

    @Test
    fun `the neighbours are measured after the first picture and leave the volume alone`() {
        val (first, second, third) = (1..3).map(::downloadEpisode)
        val measured = mutableListOf<String>()
        val viewModel = open(VideoSource.Download(second.uri)) { uri ->
            measured += uri
            if (uri == second.uri) -20f else if (uri == third.uri) -30f else null
        }
        viewModel.onStart()
        viewModel.show(second.watchKey)
        waitUntil("the second episode is loaded") { viewModel.loadedUri == second.uri }
        assertEquals(listOf(second.uri), measured)

        viewModel.onRenderedFirstFrame()
        waitUntil("the neighbours are measured") { measured.size == 3 }
        finishSaving()

        assertEquals(listOf(second.uri, third.uri, first.uri), measured)
        assertEquals("6 dB louder", 1.995f, viewModel.gain, 0.001f)
        assertEquals(listOf(null, -20f, -30f), listOf(first, second, third).map(::savedLoudness))

        viewModel.show(third.watchKey)
        waitUntil("the third episode is loaded") { viewModel.loadedUri == third.uri }
        assertEquals("16 dB louder", 6.31f, viewModel.gain, 0.01f)
        assertEquals("nothing is measured twice", 3, measured.size)
    }

    @Test
    fun `a measurement that ends after its video was left does not change the volume`() {
        val (first, second) = (1..2).map(::downloadEpisode)
        val loudness = CompletableDeferred<Float?>()
        runBlocking { container.playback.setLoudness(second.id, -14f) }
        val measured = mutableListOf<String>()
        val viewModel = open(VideoSource.Download(first.uri)) { uri ->
            measured += uri
            loudness.await()
        }
        viewModel.show(first.watchKey)
        waitUntil("the first episode is being measured") { measured.isNotEmpty() }

        viewModel.show(second.watchKey)
        waitUntil("the second episode is loaded") { viewModel.loadedUri == second.uri }
        loudness.complete(-30f)
        waitUntil("the first episode is measured after all") { savedLoudness(first) == -30f }

        assertEquals(1f, viewModel.gain, 0f)
        assertEquals(listOf(first.uri), measured)
    }

    @Test
    fun `leaving the app ends the measuring of a neighbour`() {
        val (first, second) = (1..2).map(::downloadEpisode)
        var isMeasuring = false
        var isCancelled = false
        val viewModel = open(VideoSource.Download(first.uri)) { uri ->
            if (uri == first.uri) return@open -20f
            isMeasuring = true
            try {
                CompletableDeferred<Float?>().await()
            } finally {
                isCancelled = true
            }
        }
        viewModel.onStart()
        viewModel.show(first.watchKey)
        waitUntil("the first episode is loaded") { viewModel.loadedUri == first.uri }
        viewModel.onRenderedFirstFrame()
        waitUntil("the second episode is being measured") { isMeasuring }

        viewModel.onStop()
        waitUntil("the measuring ends") { isCancelled }
        finishSaving()
        assertNull(savedLoudness(second))
    }

    @Test
    fun `the next video starts without the time of the previous one`() {
        val (first, second) = (1..2).map(::downloadEpisode)
        val viewModel = open(first)
        viewModel.show(first.watchKey)
        waitUntil("the duration is known", stepMs = 10) { viewModel.player.duration != C.TIME_UNSET }
        viewModel.slide(0.5f)
        assertEquals(PlayTime(30_000, 60_000, Slide(0, 30_000)), viewModel.playTime.value)
        assertTrue(viewModel.playback.value.isSliding)

        viewModel.show(second.watchKey)

        assertEquals(PlayTime(), viewModel.playTime.value)
        assertFalse(viewModel.playback.value.isSliding)
    }

    private companion object {
        const val DRAMA = "Cinta"
    }
}
