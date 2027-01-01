package com.downloader.app.download

import com.downloader.app.FakeSettings
import com.downloader.app.core.AppSettings
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.GalleryItem
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SubtitleOption
import com.downloader.app.sampleVideo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LinkQueueTest {
    private val youtube = ParsedLink("https://www.youtube.com/watch?v=abc", Platform.YOUTUBE)
    private val tiktok = ParsedLink("https://www.tiktok.com/@a/video/1", Platform.TIKTOK)
    private val instagram = ParsedLink("https://www.instagram.com/p/a/", Platform.INSTAGRAM)
    private val settings = FakeSettings(
        AppSettings(
            galleryPlatforms = setOf(Platform.TIKTOK),
            askQuality = false,
            preferredHeights = Platform.entries.associateWith { 720 },
        ),
    )
    private val enqueued = mutableListOf<DownloadSpec>()
    private val replaced = mutableListOf<Long>()

    private fun TestScope.queue(resolve: suspend (ParsedLink) -> ResolvedMedia) = LinkQueue(
        scope = this,
        settings = settings,
        resolve = resolve,
        enqueue = { specs -> specs.map { enqueued += it; enqueued.size.toLong() } },
        replace = { id, spec -> replaced += id; enqueued += spec; enqueued.size.toLong() },
    )

    @Test
    fun videoDownloadsInPreferredQualityWithoutAsking() = runTest {
        val queue = queue(::sampleVideo)
        queue.add(youtube)
        queue.add(tiktok)
        advanceUntilIdle()

        assertTrue(queue.pending.value.isEmpty())
        assertEquals(listOf("video:720", "video:720"), enqueued.map { it.selector })
        assertEquals(listOf(false, true), enqueued.map { it.toGallery })
        assertEquals(setOf(1L, 2L), queue.videos.value.keys)
    }

    @Test
    fun eachPlatformHasItsOwnQuality() = runTest {
        settings.setPreferredHeight(setOf(Platform.TIKTOK), 1080)
        val queue = queue(::sampleVideo)
        queue.add(youtube)
        queue.add(tiktok)
        advanceUntilIdle()

        assertEquals(
            mapOf(Platform.YOUTUBE to "video:720", Platform.TIKTOK to "video:1080"),
            enqueued.associate { it.platform to it.selector },
        )
    }

    @Test
    fun videoWaitsForItsQualityWhenAsked() = runTest {
        settings.setAskQuality(true)
        val queue = queue(::sampleVideo)
        queue.add(youtube)
        advanceUntilIdle()
        val waiting = queue.pending.value.single()
        assertEquals(LinkState.Choosing(sampleVideo(youtube)), waiting.state)
        assertTrue(enqueued.isEmpty())

        val audio = sampleVideo(youtube).options.last()
        queue.choose(waiting.id, audio)
        queue.choose(waiting.id, audio)
        assertEquals(listOf("audio:mp3"), enqueued.map { it.selector })
        assertTrue(queue.pending.value.isEmpty())
        assertEquals(setOf(1L), queue.videos.value.keys)
    }

    @Test
    fun sameLinkIsReadOnce() = runTest {
        val gate = CompletableDeferred<Unit>()
        val queue = queue { gate.await(); sampleVideo(it) }
        assertTrue(queue.add(youtube))
        assertFalse(queue.add(youtube))
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, enqueued.size)
    }

    @Test
    fun failedLinkStaysAndCanBeRetried() = runTest {
        var online = false
        val queue = queue { if (online) sampleVideo(it) else throw DownloadException(DownloadError.NO_INTERNET, "offline") }
        queue.add(youtube)
        advanceUntilIdle()
        val failed = queue.pending.value.single()
        assertEquals(LinkState.Failed(DownloadError.NO_INTERNET), failed.state)

        online = true
        queue.retry(failed.id)
        advanceUntilIdle()
        assertTrue(queue.pending.value.isEmpty())
        assertEquals(1, enqueued.size)
    }

    @Test
    fun pastingFailedLinkAgainReplacesItsRow() = runTest {
        val queue = queue { throw IllegalStateException() }
        queue.add(youtube)
        advanceUntilIdle()
        assertTrue(queue.add(youtube))
        advanceUntilIdle()
        assertEquals(LinkState.Failed(DownloadError.UNKNOWN), queue.pending.value.single().state)
    }

    @Test
    fun removedLinkIsNotDownloaded() = runTest {
        val queue = queue { CompletableDeferred<ResolvedMedia>().await() }
        queue.add(youtube)
        runCurrent()
        queue.remove(queue.pending.value.single().id)
        advanceUntilIdle()
        assertTrue(enqueued.isEmpty())
        assertTrue(queue.pending.value.isEmpty())
    }

    @Test
    fun albumWaitsForChoiceButSinglePhotoDoesNot() = runTest {
        fun album(size: Int) = ResolvedMedia.Gallery(
            Platform.INSTAGRAM, instagram.url, "Album", null, List(size) { GalleryItem("image:$it:best", MediaKind.IMAGE, null) },
        )
        var size = 3
        val queue = queue { album(size) }
        queue.add(instagram)
        advanceUntilIdle()
        assertEquals(LinkState.Choosing(album(3)), queue.pending.value.single().state)
        assertTrue(enqueued.isEmpty())
        assertFalse(queue.add(instagram))

        queue.remove(queue.pending.value.single().id)
        size = 1
        queue.add(instagram)
        advanceUntilIdle()
        assertEquals(listOf("image:0:best"), enqueued.map { it.selector })
        assertTrue(queue.pending.value.isEmpty())
    }

    @Test
    fun changingQualityReplacesDownloadAndCanBeRepeated() = runTest {
        val queue = queue(::sampleVideo)
        queue.add(youtube)
        advanceUntilIdle()
        val options = queue.videos.value.getValue(1L).options

        queue.changeQuality(1L, options.first())
        queue.changeQuality(2L, options.last())

        assertEquals(listOf(1L, 2L), replaced)
        assertEquals(listOf("video:720", "video:1080", "audio:mp3"), enqueued.map { it.selector })
        assertEquals(setOf(3L), queue.videos.value.keys)
    }

    @Test
    fun reportsOnlyVideosBelowThePreferredQuality() = runTest {
        val queue = queue(::sampleVideo)
        val reported = mutableListOf<LowerQuality>()
        backgroundScope.launch { queue.lowerQuality.collect { reported += it } }
        queue.add(youtube)
        advanceUntilIdle()
        runCurrent()
        assertTrue(reported.isEmpty())

        settings.setPreferredHeight(setOf(Platform.TIKTOK), 2160)
        queue.add(tiktok)
        advanceUntilIdle()
        runCurrent()
        assertEquals("video:1080", enqueued.last().selector)
        assertEquals(listOf(1080 to 2160), reported.map { it.height to it.preferredHeight })
    }

    @Test
    fun aVideoThatIsAlreadyHereIsNotDownloadedWithoutAsking() = runTest {
        val queue = LinkQueue(
            this, settings,
            resolve = ::sampleVideo,
            enqueue = { specs -> specs.map { enqueued += it; enqueued.size.toLong() } },
            replace = { _, _ -> error("unused") },
            isKnown = { spec -> spec.platform == Platform.YOUTUBE },
        )
        queue.add(youtube)
        queue.add(tiktok)
        advanceUntilIdle()
        assertEquals(youtube, queue.pending.value.single().link)
        assertEquals(Platform.TIKTOK, enqueued.single().platform)
    }

    @Test
    fun aVideoThatMayNotFitIsNotDownloadedWithoutAsking() = runTest {
        var free = 2_000_000_000L
        val queue = LinkQueue(
            this, settings,
            resolve = { link -> sampleVideo(link).let { it.copy(options = it.options.map { option -> option.copy(sizeBytes = 1_000_000_000) }) } },
            enqueue = { specs -> specs.map { enqueued += it; enqueued.size.toLong() } },
            replace = { _, _ -> error("unused") },
            freeBytes = { free },
        )
        queue.add(youtube)
        advanceUntilIdle()
        assertTrue(queue.pending.value.single().state is LinkState.Choosing)

        free = 3_000_000_000
        queue.add(tiktok)
        advanceUntilIdle()
        assertEquals(listOf(Platform.TIKTOK), enqueued.map { it.platform })
    }

    @Test
    fun subtitlesStayWhenTheQualityChanges() = runTest {
        settings.setAskQuality(true)
        val queue = queue(::sampleVideo)
        queue.add(youtube)
        advanceUntilIdle()
        val options = sampleVideo(youtube).options.filter { it.kind == MediaKind.VIDEO }
        queue.choose(queue.pending.value.single().id, options.first(), SubtitleOption("sub:id", "Indonesia", isAutomatic = false))
        queue.changeQuality(1, options.last())
        assertEquals(listOf(options.first(), options.last()).map { it.selector + ":sub:id" }, enqueued.map { it.selector })
    }

    @Test
    fun aFailedLinkKeepsWhatTheSiteSaid() = runTest {
        val queue = queue { throw DownloadException(DownloadError.PRIVATE, "ERROR: private") }
        queue.add(youtube)
        advanceUntilIdle()
        assertEquals("ERROR: private", (queue.pending.value.single().state as LinkState.Failed).detail)
    }

    @Test
    fun aQualityThatCouldNotBeChangedKeepsTheSubtitleForTheNextAttempt() = runTest {
        settings.setAskQuality(true)
        var fails = true
        val queue = LinkQueue(
            scope = this,
            settings = settings,
            resolve = ::sampleVideo,
            enqueue = { specs -> specs.map { enqueued += it; enqueued.size.toLong() } },
            replace = { _, spec -> if (fails) throw IllegalStateException("disk full") else { enqueued += spec; enqueued.size.toLong() } },
        )
        queue.add(youtube)
        advanceUntilIdle()
        val options = sampleVideo(youtube).options.filter { it.kind == MediaKind.VIDEO }
        queue.choose(queue.pending.value.single().id, options.first(), SubtitleOption("sub:id", "Indonesia", isAutomatic = false))

        assertTrue(runCatching { queue.changeQuality(1, options.last()) }.isFailure)
        fails = false
        queue.changeQuality(1, options.last())
        assertEquals(options.last().selector + ":sub:id", enqueued.last().selector)
    }
}
