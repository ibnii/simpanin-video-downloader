package com.downloader.app.ui.player

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.session.MediaSession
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
import org.robolectric.shadows.AudioDeviceInfoBuilder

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
        // The lowest rate that Android plays.
        val rate = 4_000
        val size = 60 * rate
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(rate).putInt(rate).putShort(1).putShort(8)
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

    private fun open(
        source: VideoSource,
        saved: SavedStateHandle = SavedStateHandle(),
        measure: suspend (String) -> Float? = { readLoudness(app, it.toUri()) },
    ): PlayerViewModel {
        val factory = viewModelFactory { initializer { PlayerViewModel(app, container, source, measure, saved) } }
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

    @Test
    fun `a pause while the first video is loading keeps it paused`() {
        val video = downloadVideo()
        val loudness = CompletableDeferred<Float?>()
        val viewModel = open(VideoSource.Download(video.uri)) { loudness.await() }
        viewModel.onStart()
        assertTrue(viewModel.playback.value.wantsToPlay)
        assertNull("still loading", viewModel.loadedUri)

        viewModel.togglePlay()
        assertFalse(viewModel.playback.value.wantsToPlay)
        loudness.complete(null)
        waitUntil("the video is loaded") { viewModel.loadedUri == video.uri }

        assertFalse(viewModel.player.playWhenReady)
        viewModel.togglePlay()
        assertTrue(viewModel.player.playWhenReady)
    }

    /** Opens the second episode from the first, which is playing, and returns before it is loaded. */
    private fun openWhileLoading(loudness: CompletableDeferred<Float?>): Pair<PlayerViewModel, DownloadRecord> {
        val (first, second) = (1..2).map(::downloadEpisode)
        val viewModel = open(VideoSource.Download(first.uri)) { if (it == first.uri) null else loudness.await() }
        viewModel.onStart()
        viewModel.show(first.watchKey)
        waitUntil("the first episode is loaded") { viewModel.loadedUri == first.uri }
        assertTrue(viewModel.player.playWhenReady)
        viewModel.show(second.watchKey)
        assertNull("still loading", viewModel.loadedUri)
        assertTrue(viewModel.playback.value.wantsToPlay)
        return viewModel to second
    }

    @Test
    fun `handing the next episode to another app while it is loading keeps it paused`() {
        val loudness = CompletableDeferred<Float?>()
        val (viewModel, second) = openWhileLoading(loudness)

        assertEquals(second.uri, viewModel.clipForOtherApp()?.uri)
        viewModel.onStop()
        viewModel.onStart()
        loudness.complete(null)
        waitUntil("the second episode is loaded") { viewModel.loadedUri == second.uri }

        assertFalse(viewModel.player.playWhenReady)
        assertFalse(viewModel.playback.value.wantsToPlay)
    }

    @Test
    fun `an episode that loads while the app is left plays on return`() {
        val loudness = CompletableDeferred<Float?>()
        val (viewModel, second) = openWhileLoading(loudness)

        viewModel.onStop()
        loudness.complete(null)
        waitUntil("the second episode is loaded") { viewModel.loadedUri == second.uri }
        assertFalse("nothing plays in the background", viewModel.player.playWhenReady)

        viewModel.onStart()
        assertTrue(viewModel.player.playWhenReady)
        assertTrue(viewModel.playback.value.wantsToPlay)
    }

    private fun error(code: Int) = PlaybackException("broken", null, code)

    private fun openAt20Seconds(video: DownloadRecord): PlayerViewModel {
        val viewModel = open(video)
        viewModel.onStart()
        waitUntil("the duration is known", stepMs = 10) { viewModel.player.duration != C.TIME_UNSET }
        viewModel.togglePlay()
        viewModel.seekTo(20_000)
        return viewModel
    }

    @Test
    fun `errors say what is wrong with the video`() {
        mapOf(
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED to PlayFailure.FILE,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE to PlayFailure.FILE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED to PlayFailure.DAMAGED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED to PlayFailure.DAMAGED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED to PlayFailure.FORMAT,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED to PlayFailure.FORMAT,
            PlaybackException.ERROR_CODE_DECODING_FAILED to PlayFailure.FORMAT,
            PlaybackException.ERROR_CODE_UNSPECIFIED to PlayFailure.FORMAT,
        ).forEach { (code, failure) -> assertEquals(PlaybackException.getErrorCodeName(code), failure, playFailure(code)) }
    }

    @Test
    fun `a failed video is tried again from where it was`() {
        val viewModel = openAt20Seconds(downloadVideo())
        viewModel.onPlayerError(error(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED))
        waitUntil("the error is shown") { viewModel.playback.value.failed }

        viewModel.retry()

        assertNull(viewModel.playback.value.failure)
        assertTrue(viewModel.playback.value.wantsToPlay)
        assertEquals(20_000, viewModel.player.currentPosition)
    }

    @Test
    fun `a decoder error is only shown when it comes back`() {
        val video = downloadVideo()
        val viewModel = open(video)
        waitUntil("the video is loaded") { viewModel.loadedUri == video.uri }

        viewModel.onPlayerError(error(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        repeat(20) {
            passSeconds(0)
            assertNull(viewModel.playback.value.failure)
            Thread.sleep(5)
        }

        viewModel.onPlayerError(error(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        waitUntil("the error is shown") { viewModel.playback.value.failure == PlayFailure.FORMAT }
    }

    private fun tracks(vararg support: Pair<String, Int>) = Tracks(
        support.map { (mimeType, level) ->
            val format = Format.Builder().setSampleMimeType(mimeType).build()
            Tracks.Group(TrackGroup(mimeType, format), false, intArrayOf(level), booleanArrayOf(level == C.FORMAT_HANDLED))
        },
    )

    @Test
    fun `a video whose picture cannot be shown does not play its sound alone`() {
        val video = downloadVideo()
        val viewModel = open(video)
        viewModel.onStart()
        waitUntil("the video is loaded") { viewModel.loadedUri == video.uri }
        val sound = MimeTypes.AUDIO_AAC to C.FORMAT_HANDLED

        viewModel.onTracksChanged(tracks(sound))
        viewModel.onTracksChanged(tracks(sound, MimeTypes.VIDEO_H265 to C.FORMAT_EXCEEDS_CAPABILITIES))
        viewModel.onTracksChanged(
            tracks(sound, MimeTypes.VIDEO_AV1 to C.FORMAT_UNSUPPORTED_SUBTYPE, MimeTypes.VIDEO_H264 to C.FORMAT_HANDLED),
        )
        assertNull(viewModel.playback.value.failure)
        assertTrue(viewModel.player.playWhenReady)

        viewModel.onTracksChanged(tracks(sound, MimeTypes.VIDEO_AV1 to C.FORMAT_UNSUPPORTED_SUBTYPE))
        assertEquals(PlayFailure.FORMAT, viewModel.playback.value.failure)
        assertFalse(viewModel.player.playWhenReady)
    }

    private val audio get() = shadowOf(app.getSystemService(AudioManager::class.java))

    private fun changeFocus(change: Int) = audio.lastAudioFocusRequest.listener.onAudioFocusChange(change)

    /** Plays a video until a phone call holds it. */
    private fun openInCall(): PlayerViewModel {
        val viewModel = open(downloadVideo())
        viewModel.onStart()
        waitUntil("the sound is asked for", stepMs = 10) { audio.lastAudioFocusRequest != null }
        changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        waitUntil("the call holds the video") { !viewModel.playback.value.wantsToPlay }
        assertTrue(viewModel.player.playWhenReady)
        return viewModel
    }

    @Test
    fun `a video goes on by itself after a phone call`() {
        val viewModel = openInCall()

        changeFocus(AudioManager.AUDIOFOCUS_GAIN)

        waitUntil("the video goes on") { viewModel.playback.value.wantsToPlay }
    }

    @Test
    fun `a tap during a phone call plays the video`() {
        val viewModel = openInCall()
        val before = audio.lastAudioFocusRequest

        viewModel.togglePlay()

        assertTrue(viewModel.playback.value.wantsToPlay)
        waitUntil("the sound is asked for again") { audio.lastAudioFocusRequest !== before }
        assertTrue(viewModel.player.playWhenReady)
    }

    private fun plugIn(vararg types: Int) =
        audio.setOutputDevices(types.map { AudioDeviceInfoBuilder.newBuilder().setType(it).build() })

    @Test
    fun `only unplugging the headset while away keeps the video paused`() {
        val speaker = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        val headset = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        val viewModel = open(downloadVideo())
        plugIn(speaker)
        viewModel.onStart()
        assertTrue(viewModel.playback.value.wantsToPlay)

        viewModel.onStop()
        plugIn(speaker, headset)
        viewModel.onStart()
        assertTrue(viewModel.playback.value.wantsToPlay)

        viewModel.onStop()
        plugIn(speaker)
        viewModel.onStart()
        assertFalse(viewModel.playback.value.wantsToPlay)
        assertFalse(viewModel.player.playWhenReady)
    }

    @Test
    fun `dragging the timeline moves the picture and stops before the end`() {
        val viewModel = openAt20Seconds(downloadVideo())

        viewModel.drag(30_000)
        assertEquals(30_000, viewModel.playTime.value.positionMs)
        assertTrue(viewModel.playback.value.isDragging)
        assertTrue(viewModel.player.isScrubbingModeEnabled)
        viewModel.drag(60_000)
        assertEquals(59_500, viewModel.playTime.value.positionMs)

        repeat(2) { viewModel.endDrag() }
        assertFalse(viewModel.playback.value.isDragging)
        assertFalse(viewModel.player.isScrubbingModeEnabled)
        assertEquals(59_500, viewModel.player.currentPosition)
    }

    @Test
    fun `dragging does not look paused`() {
        val viewModel = openAt20Seconds(downloadVideo())
        viewModel.togglePlay()

        viewModel.drag(30_000)

        assertTrue(viewModel.playback.value.wantsToPlay)
    }

    @Test
    fun `an episode left while its timeline is dragged to the end is not watched`() {
        val (first, second) = (1..2).map(::downloadEpisode)
        val viewModel = open(first)
        viewModel.show(first.watchKey)
        waitUntil("the duration is known", stepMs = 10) { viewModel.player.duration != C.TIME_UNSET }
        viewModel.drag(60_000)

        viewModel.show(second.watchKey)
        finishSaving()

        assertFalse(viewModel.playback.value.isDragging)
        assertFalse(viewModel.player.isScrubbingModeEnabled)
        assertEquals(PlayTime(), viewModel.playTime.value)
        assertEquals(emptySet<Int>(), seen().watched)
    }

    private val PlayerViewModel.session
        get() = PlayerViewModel::class.java.getDeclaredField("session").apply { isAccessible = true }.get(this) as MediaSession?

    @Test
    fun `the buttons of earphones work like a tap and only while the player is shown`() {
        val loudness = CompletableDeferred<Float?>()
        val (viewModel, second) = openWhileLoading(loudness)
        val buttons = viewModel.session!!.player

        buttons.pause()
        assertFalse(viewModel.playback.value.wantsToPlay)
        buttons.prepare()
        buttons.play()
        assertTrue(viewModel.playback.value.wantsToPlay)
        buttons.stop()
        loudness.complete(null)
        waitUntil("the second episode is loaded") { viewModel.loadedUri == second.uri }
        assertFalse(viewModel.player.playWhenReady)

        viewModel.onStop()
        assertNull(viewModel.session)
        buttons.play()
        assertFalse(viewModel.player.playWhenReady)
    }

    @Test
    fun `two players can be open at once`() {
        val video = downloadVideo()
        val first = open(video)
        first.onStart()
        val second = PlayerViewModel(app, container, VideoSource.Download(video.uri))
        try {
            second.onStart()
            assertTrue(first.session!!.id != second.session!!.id)
        } finally {
            second.onStop()
            second.player.release()
        }
    }

    /** What is left after Android stopped the app in the background. */
    private fun SavedStateHandle.restored() = SavedStateHandle(keys().associateWith { get<Any>(it) })

    @Test
    fun `a video of another app goes on where it was after Android stopped the app`() {
        val source = VideoSource.Outside(downloadVideo().uri, "video/mp4")
        val saved = SavedStateHandle()
        val viewModel = open(source, saved)
        viewModel.onStart()
        leaveAt20Seconds(viewModel)
        store.clear()

        val again = open(source, saved.restored())
        again.onStart()

        waitUntil("the video is loaded") { again.loadedUri == source.uri }
        assertEquals(20_000, again.player.currentPosition)
        assertTrue(again.player.playWhenReady)
    }

    @Test
    fun `a paused video is still paused after Android stopped the app`() {
        val source = VideoSource.Outside(downloadVideo().uri, "video/mp4")
        val saved = SavedStateHandle()
        val viewModel = open(source, saved)
        viewModel.onStart()
        viewModel.togglePlay()
        leaveAt20Seconds(viewModel)
        store.clear()

        val again = open(source, saved.restored())
        again.onStart()

        waitUntil("the video is loaded") { again.loadedUri == source.uri }
        assertEquals(20_000, again.player.currentPosition)
        assertFalse(again.playback.value.wantsToPlay)
        assertFalse(again.player.playWhenReady)
        again.togglePlay()
        assertTrue(again.player.playWhenReady)
    }

    private fun openPlaying(record: DownloadRecord): PlayerViewModel {
        val viewModel = open(record)
        viewModel.onStart()
        // The screen of a drama tells which page it stopped at.
        if (record.spec.folder != null) {
            waitUntil("the drama is open") { viewModel.screen.value is PlayerScreen.Drama }
            viewModel.show(record.watchKey)
        }
        waitUntil("the video is loaded") { viewModel.loadedUri == record.uri }
        assertTrue(viewModel.player.playWhenReady)
        return viewModel
    }

    private fun PlayerViewModel.sleepIn(minutes: Int) =
        setSleepTimer(SleepTimer.inMinutes(minutes, SystemClock.elapsedRealtime()))

    @Test
    fun `the sleep timer pauses once its time is over, also after a pause by hand`() {
        val viewModel = openPlaying(downloadVideo())
        viewModel.sleepIn(15)
        viewModel.togglePlay()
        // Starts again shortly before, because the video itself is only a minute long.
        passSeconds(14 * 60 + 50)
        viewModel.togglePlay()
        assertTrue(viewModel.player.playWhenReady)

        passSeconds(11)

        assertFalse(viewModel.player.playWhenReady)
        assertNull(viewModel.sleepTimer.value)
    }

    @Test
    fun `a sleep timer that ends while the app is left keeps the video paused`() {
        val viewModel = openPlaying(downloadVideo())
        viewModel.sleepIn(15)
        viewModel.onStop()
        passSeconds(16 * 60)

        viewModel.onStart()

        assertFalse(viewModel.player.playWhenReady)
    }

    @Test
    fun `the episode that arrives after the sleep timer does not play by itself`() {
        val first = downloadEpisode(1)
        val third = downloadEpisode(3)
        val viewModel = openPlaying(first)
        viewModel.show("gap:2")
        viewModel.sleepIn(15)
        passSeconds(15 * 60 + 1)

        viewModel.show(third.watchKey)
        waitUntil("the third episode is loaded") { viewModel.loadedUri == third.uri }

        assertFalse(viewModel.player.playWhenReady)
    }

    @Test
    fun `the sleep timer of an episode ends with it and only once`() {
        val viewModel = openPlaying(downloadEpisode(1))
        viewModel.setSleepTimer(SleepTimer.AfterEpisode)

        viewModel.onPlaybackStateChanged(Player.STATE_ENDED)
        assertTrue(viewModel.playback.value.ended)
        assertTrue(viewModel.playback.value.staysHere)
        assertNull(viewModel.sleepTimer.value)

        viewModel.onPlaybackStateChanged(Player.STATE_READY)
        assertFalse(viewModel.playback.value.staysHere)
        viewModel.onPlaybackStateChanged(Player.STATE_ENDED)
        assertFalse(viewModel.playback.value.staysHere)
    }

    @Test
    fun `the guide holds the video and is seen once it is closed`() {
        val viewModel = openPlaying(downloadVideo())
        waitUntil("the saved answer is read") { viewModel.guide.value == GuideState.NEW }

        viewModel.openGuide()
        assertEquals(GuideState.OPEN, viewModel.guide.value)
        assertFalse(viewModel.player.playWhenReady)
        viewModel.closeGuide()
        assertTrue(viewModel.player.playWhenReady)
        assertEquals(GuideState.SEEN, viewModel.guide.value)
        finishSaving()
        assertTrue(runBlocking { container.playback.guideSeen.first() })

        viewModel.togglePlay()
        viewModel.openGuide()
        viewModel.closeGuide()
        assertFalse("it was paused before", viewModel.player.playWhenReady)
    }

    @Test
    fun `a video held by the guide plays again after Android stopped the app`() {
        val source = VideoSource.Outside(downloadVideo().uri, "video/mp4")
        val saved = SavedStateHandle()
        val viewModel = open(source, saved)
        viewModel.onStart()
        waitUntil("the video is loaded") { viewModel.loadedUri == source.uri }
        viewModel.openGuide()
        viewModel.onStop()
        store.clear()

        val again = open(source, saved.restored())
        again.onStart()

        waitUntil("the video is loaded") { again.loadedUri == source.uri }
        assertTrue(again.player.playWhenReady)
    }

    @Test
    fun `a video that fails takes the guide away without counting as seen`() {
        val viewModel = openPlaying(downloadVideo())
        viewModel.openGuide()

        viewModel.onPlayerError(error(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED))
        waitUntil("the error is shown") { viewModel.playback.value.failed }

        assertEquals(GuideState.NEW, viewModel.guide.value)
        finishSaving()
        assertFalse(runBlocking { container.playback.guideSeen.first() })
    }

    private companion object {
        const val DRAMA = "Cinta"
    }

    @Test
    fun `an episode that was paused when the app was left does not pause the next one`() {
        val (first, second) = (1..2).map(::downloadEpisode)
        val viewModel = open(first)
        viewModel.onStart()
        viewModel.show(first.watchKey)
        waitUntil("the first episode is loaded") { viewModel.loadedUri == first.uri }
        viewModel.player.pause()
        viewModel.onStop()
        viewModel.onStart()

        viewModel.show(second.watchKey)
        waitUntil("the second episode is loaded") { viewModel.loadedUri == second.uri }

        assertTrue(viewModel.player.playWhenReady)
        assertTrue(viewModel.playback.value.wantsToPlay)
    }
}
