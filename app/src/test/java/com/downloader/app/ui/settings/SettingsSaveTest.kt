package com.downloader.app.ui.settings

import com.downloader.app.FakeSettings
import com.downloader.app.core.AppSettings
import com.downloader.app.core.Platform
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.ThemeMode
import com.downloader.app.core.hasQuality
import com.downloader.app.extractor.ytdlp.YtDlpEngine
import com.downloader.app.ui.common.SAVE_FAILED
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsSaveTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a setting that cannot be saved is reported instead of closing the app`() = runTest {
        val settings = object : SettingsRepository by FakeSettings() {
            override suspend fun setTheme(theme: ThemeMode) = throw IOException("ENOSPC")
        }
        val viewModel = SettingsViewModel(settings, {}, emptyFlow(), { YtDlpEngine.UpdateResult.FAILED })
        viewModel.setTheme(ThemeMode.DARK)
        advanceUntilIdle()

        assertEquals(SAVE_FAILED, viewModel.state.value.pendingMessage)
        assertEquals(ThemeMode.SYSTEM, viewModel.state.value.settings?.theme)
    }

    @Test
    fun `one quality for every platform can be undone`() = runTest {
        val heights = mapOf(Platform.YOUTUBE to 1080, Platform.TIKTOK to 720, Platform.PINEDRAMA to 480)
        val settings = FakeSettings(AppSettings(preferredHeights = heights))
        val viewModel = SettingsViewModel(settings, {}, emptyFlow(), { YtDlpEngine.UpdateResult.FAILED })
        viewModel.setPreferredHeightEverywhere(360)
        advanceUntilIdle()
        assertTrue(Platform.entries.filter { it.hasQuality }.all { settings.settings.value.preferredHeight(it) == 360 })

        val change = checkNotNull(viewModel.state.value.pendingUndo)
        viewModel.onUndoConsumed()
        change.undo()
        advanceUntilIdle()

        heights.forEach { (platform, height) -> assertEquals(height, settings.settings.value.preferredHeight(platform)) }
        assertEquals(AppSettings.DEFAULT_HEIGHT, settings.settings.value.preferredHeight(Platform.INSTAGRAM))
        assertEquals(null, viewModel.state.value.pendingUndo)
    }

    @Test
    fun `a restored subtitle style is saved and kept until the page shows it`() = runTest {
        val settings = FakeSettings()
        val viewModel = SettingsViewModel(settings, {}, emptyFlow(), { YtDlpEngine.UpdateResult.FAILED })
        val style = SubtitleStyle(position = 40)
        viewModel.restoreSubtitleStyle(style)
        advanceUntilIdle()
        assertEquals(style, settings.settings.value.subtitleStyle)
        assertEquals(style, viewModel.state.value.restoredSubtitles)

        viewModel.onRestoredSubtitlesShown()
        assertEquals(null, viewModel.state.value.restoredSubtitles)
    }

    @Test
    fun `a gallery choice that cannot be saved is told in its own panel`() = runTest {
        val settings = object : SettingsRepository by FakeSettings() {
            override suspend fun setSaveToGallery(platform: Platform, enabled: Boolean) = throw IOException("ENOSPC")
        }
        val viewModel = SettingsViewModel(settings, {}, emptyFlow(), { YtDlpEngine.UpdateResult.FAILED })
        viewModel.setSaveToGallery(Platform.YOUTUBE, false)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isGalleryUnsaved)
        assertEquals(null, viewModel.state.value.pendingMessage)

        viewModel.onGalleryOpened()
        assertFalse(viewModel.state.value.isGalleryUnsaved)
    }

    @Test
    fun `an engine that updates itself changes the version on the page`() = runTest {
        val version = MutableStateFlow<String?>(null)
        val viewModel = SettingsViewModel(FakeSettings(), {}, version, { YtDlpEngine.UpdateResult.FAILED })
        advanceUntilIdle()
        assertEquals("bawaan aplikasi", viewModel.state.value.engineVersion)

        version.value = "2027.01.01"
        advanceUntilIdle()
        assertEquals("2027.01.01", viewModel.state.value.engineVersion)
    }
}
