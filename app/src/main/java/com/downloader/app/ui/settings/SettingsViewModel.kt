package com.downloader.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.downloader.app.core.AppSettings
import com.downloader.app.core.Platform
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.ThemeMode
import com.downloader.app.core.hasQuality
import com.downloader.app.extractor.ytdlp.YtDlpEngine
import com.downloader.app.ui.common.SAVE_FAILED
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    /** Null until the saved settings are read, so the defaults never show in their place. */
    val settings: AppSettings? = null,
    /** Null while it is being read. */
    val engineVersion: String? = null,
    val isUpdatingEngine: Boolean = false,
    val pendingMessage: String? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val applyNetworkSetting: suspend () -> Unit,
    private val readEngineVersion: suspend () -> String?,
    private val updateEngine: suspend () -> YtDlpEngine.UpdateResult,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            val version = loadVersion() ?: BUNDLED_VERSION
            _state.update { it.copy(engineVersion = version) }
        }
    }

    fun setSaveToGallery(platform: Platform, enabled: Boolean) = save { settingsRepository.setSaveToGallery(platform, enabled) }

    fun setAskQuality(enabled: Boolean) = save { settingsRepository.setAskQuality(enabled) }

    fun setPreferredHeight(platform: Platform, height: Int) = save { settingsRepository.setPreferredHeight(setOf(platform), height) }

    fun setPreferredHeightEverywhere(height: Int) = save {
        settingsRepository.setPreferredHeight(Platform.entries.filterTo(mutableSetOf()) { it.hasQuality }, height)
        _state.update { it.copy(pendingMessage = "Semua platform sekarang ${height}p") }
    }

    fun setWifiOnly(enabled: Boolean) = save {
        settingsRepository.setWifiOnly(enabled)
        applyNetworkSetting()
    }

    fun setTheme(theme: ThemeMode) = save { settingsRepository.setTheme(theme) }

    fun setSubtitlesWithDub(value: Boolean?) = save { settingsRepository.setSubtitlesWithDub(value) }

    fun setSubtitleStyle(style: SubtitleStyle) = save { settingsRepository.setSubtitleStyle(style) }

    fun setEpisodesAhead(count: Int) = save { settingsRepository.setEpisodesAhead(count) }

    private fun save(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (_: IOException) {
                _state.update { it.copy(pendingMessage = SAVE_FAILED) }
            }
        }
    }

    fun onUpdateEngineClick() {
        if (_state.value.isUpdatingEngine) return
        viewModelScope.launch {
            _state.update { it.copy(isUpdatingEngine = true) }
            val result = try {
                updateEngine()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                YtDlpEngine.UpdateResult.FAILED
            }
            val version = if (result == YtDlpEngine.UpdateResult.UPDATED || result == YtDlpEngine.UpdateResult.ALREADY_LATEST) {
                loadVersion() ?: _state.value.engineVersion
            } else {
                _state.value.engineVersion
            }
            _state.update {
                it.copy(
                    engineVersion = version,
                    isUpdatingEngine = false,
                    pendingMessage = result.message(),
                )
            }
        }
    }

    fun onMessageConsumed() {
        _state.update { it.copy(pendingMessage = null) }
    }

    private companion object {
        const val BUNDLED_VERSION = "bawaan aplikasi"
    }

    private suspend fun loadVersion(): String? = try {
        readEngineVersion()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun YtDlpEngine.UpdateResult.message(): String = when (this) {
        YtDlpEngine.UpdateResult.UPDATED -> "Mesin unduh sudah diperbarui"
        YtDlpEngine.UpdateResult.ALREADY_LATEST -> "Mesin unduh sudah versi terbaru"
        YtDlpEngine.UpdateResult.BUSY -> "Versi baru dipasang setelah unduhan selesai"
        YtDlpEngine.UpdateResult.FAILED -> "Gagal memperbarui. Periksa internet, lalu coba lagi"
    }
}
