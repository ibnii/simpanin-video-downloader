package com.downloader.app.ui.settings

import com.downloader.app.FakeSettings
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.ThemeMode
import com.downloader.app.extractor.ytdlp.YtDlpEngine
import com.downloader.app.ui.common.SAVE_FAILED
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
        val viewModel = SettingsViewModel(settings, {}, { null }, { YtDlpEngine.UpdateResult.FAILED })
        viewModel.setTheme(ThemeMode.DARK)
        advanceUntilIdle()

        assertEquals(SAVE_FAILED, viewModel.state.value.pendingMessage)
        assertEquals(ThemeMode.SYSTEM, viewModel.state.value.settings?.theme)
    }
}
