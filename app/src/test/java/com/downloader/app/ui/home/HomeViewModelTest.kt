package com.downloader.app.ui.home

import com.downloader.app.core.AppSettings
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.message
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun unsupportedLinkShowsInputErrorWithoutCallingResolve() = runTest(dispatcher) {
        var resolveCalls = 0
        val viewModel = HomeViewModel(
            resolveLink = {
                resolveCalls++
                sampleSingle(it)
            },
            settings = FakeSettingsRepository(),
            enqueueDownloads = {},
        )

        viewModel.submitText("https://example.com/not-supported")
        advanceUntilIdle()

        assertEquals(0, resolveCalls)
        assertEquals(HomePhase.Idle, viewModel.state.value.phase)
        assertEquals(DownloadError.UNSUPPORTED_LINK.message(), viewModel.state.value.inputError)

        viewModel.pasteFromClipboard("   ")
        assertEquals("Clipboard kosong. Salin link dulu.", viewModel.state.value.inputError)
    }

    @Test
    fun resolveSuccessSelectsPreferredQualityAndGallerySetting() = runTest(dispatcher) {
        val settings = FakeSettingsRepository(
            AppSettings(
                galleryPlatforms = setOf(Platform.TIKTOK),
                preferredHeight = 720,
            ),
        )
        val viewModel = HomeViewModel(
            resolveLink = { sampleSingle(it) },
            settings = settings,
            enqueueDownloads = {},
        )

        viewModel.submitText("https://youtu.be/abc123")
        advanceUntilIdle()

        val ready = viewModel.state.value.phase as HomePhase.Ready
        assertEquals(Platform.YOUTUBE, ready.media.platform)
        assertEquals("video:720", ready.selectedOption?.selector)
        assertFalse(ready.saveToGallery)
        assertNull(viewModel.state.value.inputError)
    }

    @Test
    fun resolveFailureThenRetrySucceeds() = runTest(dispatcher) {
        var attempts = 0
        val viewModel = HomeViewModel(
            resolveLink = { link ->
                attempts++
                if (attempts == 1) {
                    throw DownloadException(DownloadError.NO_INTERNET, "offline")
                }
                sampleSingle(link)
            },
            settings = FakeSettingsRepository(),
            enqueueDownloads = {},
        )

        viewModel.submitText("https://youtu.be/abc123")
        advanceUntilIdle()

        val failed = viewModel.state.value.phase as HomePhase.Failed
        assertEquals(DownloadError.NO_INTERNET, failed.error)

        viewModel.retry()
        advanceUntilIdle()

        val ready = viewModel.state.value.phase as HomePhase.Ready
        assertEquals(2, attempts)
        assertEquals("https://www.youtube.com/watch?v=abc123", ready.media.sourceUrl)
    }

    @Test
    fun newRequestCancelsPreviousRequest() = runTest(dispatcher) {
        val firstGate = CompletableDeferred<ResolvedMedia>()
        val secondGate = CompletableDeferred<ResolvedMedia>()
        val gates = ArrayDeque(listOf(firstGate, secondGate))
        var firstCancelled = false

        val viewModel = HomeViewModel(
            resolveLink = { link ->
                val gate = gates.removeFirst()
                try {
                    gate.await()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    if (link.url.contains("first")) firstCancelled = true
                    throw e
                }
            },
            settings = FakeSettingsRepository(),
            enqueueDownloads = {},
        )

        viewModel.submitText("https://youtu.be/first")
        runCurrent()
        assertEquals(Platform.YOUTUBE, (viewModel.state.value.phase as HomePhase.Resolving).link.platform)

        viewModel.submitText("https://www.tiktok.com/@user/video/12345")
        runCurrent()

        assertTrue(firstCancelled)
        assertEquals(Platform.TIKTOK, (viewModel.state.value.phase as HomePhase.Resolving).link.platform)

        val secondLink = ParsedLink("https://www.tiktok.com/@user/video/12345", Platform.TIKTOK)
        secondGate.complete(sampleSingle(secondLink))
        advanceUntilIdle()

        val ready = viewModel.state.value.phase as HomePhase.Ready
        assertEquals(Platform.TIKTOK, ready.media.platform)
    }

    @Test
    fun youtubeShowsHintAfterSixSeconds() = runTest(dispatcher) {
        val gate = CompletableDeferred<ResolvedMedia>()
        val viewModel = HomeViewModel(
            resolveLink = { gate.await() },
            settings = FakeSettingsRepository(),
            enqueueDownloads = {},
        )

        viewModel.submitText("https://youtu.be/abc123")
        runCurrent()
        assertFalse((viewModel.state.value.phase as HomePhase.Resolving).showYouTubeHint)

        advanceTimeBy(HomeViewModel.YOUTUBE_HINT_DELAY_MS)
        runCurrent()
        assertTrue((viewModel.state.value.phase as HomePhase.Resolving).showYouTubeHint)

        gate.complete(sampleSingle(ParsedLink("https://www.youtube.com/watch?v=abc123", Platform.YOUTUBE)))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.phase is HomePhase.Ready)
    }

    private fun sampleSingle(link: ParsedLink): ResolvedMedia.Single = ResolvedMedia.Single(
        platform = link.platform,
        sourceUrl = link.url,
        title = "Judul uji",
        thumbnailUrl = null,
        author = "Pembuat",
        durationSeconds = 95,
        options = listOf(
            QualityOption("video:1080", "1080p", MediaKind.VIDEO, 1080),
            QualityOption("video:720", "720p", MediaKind.VIDEO, 720),
            QualityOption("audio:mp3", "Audio MP3", MediaKind.AUDIO, null),
        ),
    )

    private class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
        private val flow = MutableStateFlow(initial)
        override val settings: Flow<AppSettings> = flow

        override suspend fun setSaveToGallery(platform: Platform, enabled: Boolean) {
            val next = if (enabled) flow.value.galleryPlatforms + platform else flow.value.galleryPlatforms - platform
            flow.value = flow.value.copy(galleryPlatforms = next)
        }

        override suspend fun setPreferredHeight(height: Int) {
            flow.value = flow.value.copy(preferredHeight = height)
        }

        override suspend fun setWifiOnly(enabled: Boolean) {
            flow.value = flow.value.copy(wifiOnly = enabled)
        }

        override suspend fun setTheme(theme: ThemeMode) {
            flow.value = flow.value.copy(theme = theme)
        }
    }
}
