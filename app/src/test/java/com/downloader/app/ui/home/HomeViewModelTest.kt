package com.downloader.app.ui.home

import com.downloader.app.FakeSettings
import com.downloader.app.core.AppSettings
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.GalleryItem
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.download.LinkQueue
import com.downloader.app.sampleVideo
import com.downloader.app.ui.common.message
import com.downloader.app.ui.episodes.LanguageQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val settings = FakeSettings(AppSettings(galleryPlatforms = setOf(Platform.TIKTOK)))
    private val enqueued = mutableListOf<DownloadSpec>()
    private lateinit var links: LinkQueue

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        enqueue: suspend (List<DownloadSpec>) -> Unit = { enqueued += it },
        resolve: suspend (ParsedLink) -> ResolvedMedia,
    ): HomeViewModel {
        links = LinkQueue(backgroundScope, settings, resolve, { specs -> enqueued += specs; listOf(1L) }, { _, _ -> 2L })
        return HomeViewModel(links, settings, enqueue)
    }

    @Test
    fun pastedVideoGoesStraightToTheQueueWhenNothingIsAsked() = runTest(dispatcher) {
        settings.setAskQuality(false)
        val viewModel = viewModel(resolve = ::sampleVideo)
        viewModel.paste("Lihat ini https://youtu.be/abc123")
        testScheduler.advanceUntilIdle()
        testScheduler.runCurrent()
        assertEquals("https://www.youtube.com/watch?v=abc123", enqueued.single().sourceUrl)
        assertFalse(viewModel.state.value.isTyping)
    }

    @Test
    fun lowerQualityThanPreferredIsReported() = runTest(dispatcher) {
        settings.setAskQuality(false)
        settings.setPreferredHeight(setOf(Platform.YOUTUBE), 2160)
        val viewModel = viewModel { sampleVideo(it).copy(title = "Kopi") }
        viewModel.submit("https://youtu.be/abc")
        settle()
        assertEquals("“Kopi” tidak tersedia dalam 2160p. Diunduh dalam 1080p.", viewModel.state.value.pendingMessage)
    }

    @Test
    fun chosenQualityIsSuggestedNextTime() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::sampleVideo)
        viewModel.submit("https://youtu.be/abc")
        settle()
        val choice = viewModel.state.value.choice!!
        assertEquals("video:1080", choice.suggested?.selector)
        assertTrue(enqueued.isEmpty())

        viewModel.downloadVideo((choice.media as ResolvedMedia.Single).options.first { it.height == 720 })
        settle()
        viewModel.closeChoice()
        assertEquals(listOf("video:720"), enqueued.map { it.selector })
        assertEquals(720, settings.settings.value.preferredHeight(Platform.YOUTUBE))
        assertEquals(1080, settings.settings.value.preferredHeight(Platform.TIKTOK))

        viewModel.submit("https://youtu.be/def")
        settle()
        assertEquals("video:720", viewModel.state.value.choice?.suggested?.selector)
    }

    @Test
    fun acceptingALowerSuggestionKeepsTheUsualQuality() = runTest(dispatcher) {
        settings.setPreferredHeight(setOf(Platform.YOUTUBE), 2160)
        val viewModel = viewModel(resolve = ::sampleVideo)
        viewModel.submit("https://youtu.be/abc")
        settle()
        viewModel.downloadVideo(viewModel.state.value.choice!!.suggested!!)
        settle()
        assertEquals(listOf("video:1080"), enqueued.map { it.selector })
        assertEquals(2160, settings.settings.value.preferredHeight(Platform.YOUTUBE))
    }

    @Test
    fun severalVideosWaitInTheList() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::sampleVideo)
        viewModel.submit("https://youtu.be/abc")
        viewModel.submit("https://youtu.be/def")
        settle()
        assertNull(viewModel.state.value.choice)
        assertEquals(2, links.pending.value.size)
    }

    @Test
    fun failedLinkDoesNotKeepTheNextOneFromOpening() = runTest(dispatcher) {
        val viewModel = viewModel {
            if (it.platform == Platform.INSTAGRAM) throw DownloadException(DownloadError.PRIVATE, "private") else sampleVideo(it)
        }
        viewModel.submit(ALBUM)
        settle()
        viewModel.submit("https://youtu.be/abc")
        settle()
        assertEquals(2, links.pending.value.size)
        assertTrue(viewModel.state.value.choice?.media is ResolvedMedia.Single)
    }

    @Test
    fun textWithoutALinkIsToldApartFromAnUnsupportedOne() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::sampleVideo)
        fun errorFor(text: String): String? {
            viewModel.submit(text)
            return viewModel.state.value.inputError
        }
        for (text in listOf("resep kopi susu", "Halo. Apa kabar?", "dan/atau")) {
            assertEquals(text, "Tidak ada link di teks ini.", errorFor(text))
        }
        for (text in listOf("example.com", "lihat example.com/video ini", "https://example.com", "www.example.com")) {
            assertEquals(text, DownloadError.UNSUPPORTED_LINK.message(), errorFor(text))
        }
    }

    @Test
    fun unusableTextOpensTheFieldWithTheReason() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::sampleVideo)
        viewModel.paste("https://example.com/video")
        val state = viewModel.state.value
        assertTrue(state.isTyping)
        assertEquals("https://example.com/video", state.linkInput)
        assertEquals(DownloadError.UNSUPPORTED_LINK.message(), state.inputError)
        assertTrue(links.pending.value.isEmpty())

        viewModel.onLinkInputChange("https://youtu.be/abc")
        assertNull(viewModel.state.value.inputError)
    }

    @Test
    fun emptyClipboardOnlyShowsMessage() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::sampleVideo)
        viewModel.paste("  ")
        assertEquals("Clipboard kosong. Salin link dulu.", viewModel.state.value.pendingMessage)
        assertFalse(viewModel.state.value.isTyping)
    }

    @Test
    fun repeatedLinkIsReported() = runTest(dispatcher) {
        val viewModel = viewModel { awaitCancellation() }
        viewModel.submit("https://youtu.be/abc")
        viewModel.submit("https://youtu.be/abc")
        assertEquals(REPEATED, viewModel.state.value.pendingMessage)
        assertEquals(1, links.pending.value.size)
    }

    @Test
    fun repeatedLinkOpensItsClosedPickerAgain() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::drama)
        viewModel.submit(DRAMA)
        settle()
        viewModel.closeChoice()

        viewModel.submit(DRAMA)
        settle()
        assertEquals(links.pending.value.single().id, viewModel.state.value.choice?.linkId)
        assertNull(viewModel.state.value.pendingMessage)
    }

    @Test
    fun fullAddressOpensThePickerOfItsShortLink() = runTest(dispatcher) {
        val viewModel = viewModel { drama(it).copy(sourceUrl = DRAMA) }
        viewModel.submit("https://vt.tiktok.com/ZSabc/")
        settle()
        viewModel.closeChoice()

        // "Tambah" on the page of a drama sends the address its downloads keep.
        viewModel.submit(DRAMA)
        settle()
        assertEquals(links.pending.value.single().id, viewModel.state.value.choice?.linkId)
        assertNull(viewModel.state.value.pendingMessage)
    }

    @Test
    fun repeatedLinkOpensItsPickerWhileOthersWait() = runTest(dispatcher) {
        val viewModel = viewModel { if (it.platform == Platform.FREEREELS) drama(it) else sampleVideo(it) }
        viewModel.submit(DRAMA)
        viewModel.submit("https://youtu.be/abc")
        settle()
        assertNull(viewModel.state.value.choice)

        viewModel.submit(DRAMA)
        settle()
        assertTrue(viewModel.state.value.choice?.media is ResolvedMedia.Series)
        assertNull(viewModel.state.value.pendingMessage)
        assertEquals(2, links.pending.value.size)
    }

    @Test
    fun newLinkTakesThePlaceOfAnOpenPicker() = runTest(dispatcher) {
        val viewModel = viewModel { if (it.platform == Platform.INSTAGRAM) album(it) else drama(it) }
        viewModel.submit(ALBUM)
        settle()
        assertTrue(viewModel.state.value.choice?.media is ResolvedMedia.Gallery)

        viewModel.submit(DRAMA)
        assertNull(viewModel.state.value.choice)
        settle()
        assertTrue(viewModel.state.value.choice?.media is ResolvedMedia.Series)
        assertEquals("the album still waits", 2, links.pending.value.size)

        // Both wait now, so this only switches between them.
        viewModel.submit(ALBUM)
        settle()
        assertTrue(viewModel.state.value.choice?.media is ResolvedMedia.Gallery)
        assertNull(viewModel.state.value.pendingMessage)
        assertEquals(2, links.pending.value.size)
    }

    @Test
    fun textWithoutALinkLeavesThePickerOpen() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::album)
        viewModel.submit(ALBUM)
        settle()
        viewModel.submit("resep kopi")
        assertNotNull(viewModel.state.value.choice)
    }

    @Test
    fun repeatedLinkLeavesTheQualitySheetOpen() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::drama)
        viewModel.submit(DRAMA)
        settle()
        viewModel.closeChoice()
        viewModel.openQuality(7)

        viewModel.submit(DRAMA)
        settle()
        assertNull(viewModel.state.value.choice)
        assertEquals(7L, viewModel.state.value.qualityOf)
        assertEquals(REPEATED, viewModel.state.value.pendingMessage)
    }

    @Test
    fun repeatedLinkKeepsTheSelectionInItsOpenPicker() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::album)
        viewModel.submit(ALBUM)
        settle()
        viewModel.toggleItem(1)

        viewModel.submit(ALBUM)
        settle()
        assertEquals(setOf(0, 2), viewModel.state.value.choice?.selectedIndices)
        assertNull(viewModel.state.value.pendingMessage)
    }

    @Test
    fun onlyAlbumOpensByItselfAndLeavesTheListOnceDownloaded() = runTest(dispatcher) {
        val viewModel = viewModel(resolve = ::album)
        viewModel.submit(ALBUM)
        settle()

        val choice = viewModel.state.value.choice
        assertNotNull(choice)
        assertEquals(setOf(0, 1, 2), choice!!.selectedIndices)
        assertFalse(choice.saveToGallery)

        viewModel.toggleItem(1)
        viewModel.enqueueItems()
        settle()
        assertEquals(listOf("image:0:best", "image:2:best"), enqueued.map { it.selector })
        assertNull(viewModel.state.value.choice)
        assertTrue(links.pending.value.isEmpty())
    }

    @Test
    fun albumDoesNotInterruptOtherLinks() = runTest(dispatcher) {
        val viewModel = viewModel { if (it.platform == Platform.INSTAGRAM) album(it) else awaitCancellation() }
        viewModel.submit("https://youtu.be/abc")
        viewModel.submit(ALBUM)
        settle()
        assertNull(viewModel.state.value.choice)

        viewModel.openChoice(links.pending.value.first { it.link.platform == Platform.INSTAGRAM }.id)
        settle()
        assertNotNull(viewModel.state.value.choice)
        viewModel.closeChoice()
        assertEquals(2, links.pending.value.size)
    }

    @Test
    fun failedEnqueueKeepsTheChoice() = runTest(dispatcher) {
        val viewModel = viewModel(enqueue = { throw DownloadException(DownloadError.STORAGE_FULL, "full") }, resolve = ::album)
        viewModel.submit(ALBUM)
        settle()
        viewModel.enqueueItems()
        settle()
        assertEquals(DownloadError.STORAGE_FULL.message(), viewModel.state.value.pendingMessage)
        assertNotNull(viewModel.state.value.choice)
        assertFalse(viewModel.state.value.isEnqueuing)
    }

    @Test
    fun episodesWaitForTheAnswerAboutSubtitles() = runTest(dispatcher) {
        val viewModel = openDrama()
        assertEquals(LanguageQuestion.SubtitlesWithDub, viewModel.state.value.choice?.language?.question)
        assertTrue(enqueued.isEmpty())

        viewModel.answerLanguage(withSubtitles = false, remember = false)
        settle()
        assertEquals(listOf("d:e1:nosub", "d:e2:nosub"), enqueued.map { it.selector })
        assertNull(viewModel.state.value.choice)
        assertNull(settings.settings.value.subtitlesWithDub)
    }

    @Test
    fun rememberedAnswerIsNotAskedAgain() = runTest(dispatcher) {
        openDrama().answerLanguage(withSubtitles = false, remember = true)
        settle()
        assertEquals(false, settings.settings.value.subtitlesWithDub)

        enqueued.clear()
        assertNull(openDrama().state.value.choice)
        assertEquals(listOf("d:e1:nosub", "d:e2:nosub"), enqueued.map { it.selector })
    }

    @Test
    fun closingTheQuestionKeepsTheDramaOpen() = runTest(dispatcher) {
        val viewModel = openDrama()
        viewModel.dismissLanguage()
        settle()
        assertNotNull(viewModel.state.value.choice)
        assertNull(viewModel.state.value.choice?.language)
        assertTrue(enqueued.isEmpty())
    }

    private fun TestScope.openDrama(): HomeViewModel {
        val viewModel = viewModel(resolve = ::drama)
        viewModel.submit(DRAMA)
        settle()
        viewModel.enqueueEpisodes((viewModel.state.value.choice!!.media as ResolvedMedia.Series).episodes)
        settle()
        return viewModel
    }

    private fun drama(link: ParsedLink) = ResolvedMedia.Series(
        link.platform, link.url, "Drama", null, "d",
        List(2) { Episode("e${it + 1}", it + 1, EpisodeAccess.FREE, hasSubtitle = true) }, hasDub = true,
    )

    /** advanceUntilIdle skips background work, which is where the queue runs. */
    private fun TestScope.settle() = repeat(3) {
        testScheduler.runCurrent()
        advanceUntilIdle()
    }

    private fun album(link: ParsedLink) = ResolvedMedia.Gallery(
        link.platform, link.url, "Album", null, List(3) { GalleryItem("image:$it:best", MediaKind.IMAGE, null) },
    )

    private companion object {
        const val ALBUM = "https://www.instagram.com/p/abc/"
        const val DRAMA = "https://m.mydramawave.com/free-app/share/episode/d"
        const val REPEATED = "Link ini sudah ada di antrean."
    }
}
