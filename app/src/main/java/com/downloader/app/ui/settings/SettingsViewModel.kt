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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A change that was just made, and how to take it back. */
class UndoableMessage(val text: String, val undo: () -> Unit)

data class SettingsUiState(
    /** Null until the saved settings are read, so the defaults never show in their place. */
    val settings: AppSettings? = null,
    /** Null while it is being read. */
    val engineVersion: String? = null,
    val isUpdatingEngine: Boolean = false,
    val pendingMessage: String? = null,
    val pendingUndo: UndoableMessage? = null,
    /** Shown in the panel about the gallery, which stays open over every other message. */
    val isGalleryUnsaved: Boolean = false,
    /** Brought back by an undo, until the page about subtitles shows it. That page otherwise keeps its own copy. */
    val restoredSubtitles: SubtitleStyle? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val applyNetworkSetting: suspend () -> Unit,
    private val engineVersions: Flow<String?>,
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
            // The engine also updates itself.
            engineVersions.collect { version -> _state.update { it.copy(engineVersion = version ?: BUNDLED_VERSION) } }
        }
    }

    fun setSaveToGallery(platform: Platform, enabled: Boolean) {
        onGalleryOpened()
        save(onFailure = { _state.update { it.copy(isGalleryUnsaved = true) } }) { settingsRepository.setSaveToGallery(platform, enabled) }
    }

    fun onGalleryOpened() {
        _state.update { it.copy(isGalleryUnsaved = false) }
    }

    fun setAskQuality(enabled: Boolean) = save { settingsRepository.setAskQuality(enabled) }

    fun setPreferredHeight(platform: Platform, height: Int) = save { settingsRepository.setPreferredHeight(setOf(platform), height) }

    fun setPreferredHeightEverywhere(height: Int) = save {
        val platforms = Platform.entries.filter { it.hasQuality }
        val before = settingsRepository.settings.first().let { settings -> platforms.groupBy(settings::preferredHeight) }
        settingsRepository.setPreferredHeight(platforms.toSet(), height)
        val undo: () -> Unit = {
            save { before.forEach { (old, those) -> settingsRepository.setPreferredHeight(those.toSet(), old) } }
        }
        _state.update { it.copy(pendingUndo = UndoableMessage("Semua platform sekarang ${height}p", undo)) }
    }

    fun setWifiOnly(enabled: Boolean) = save {
        settingsRepository.setWifiOnly(enabled)
        applyNetworkSetting()
    }

    fun setTheme(theme: ThemeMode) = save { settingsRepository.setTheme(theme) }

    fun setSubtitlesWithDub(value: Boolean?) = save { settingsRepository.setSubtitlesWithDub(value) }

    fun setSubtitleStyle(style: SubtitleStyle) = save { settingsRepository.setSubtitleStyle(style) }

    fun restoreSubtitleStyle(style: SubtitleStyle) {
        _state.update { it.copy(restoredSubtitles = style) }
        setSubtitleStyle(style)
    }

    fun onRestoredSubtitlesShown() {
        _state.update { it.copy(restoredSubtitles = null) }
    }

    fun setEpisodesAhead(count: Int) = save { settingsRepository.setEpisodesAhead(count) }

    private fun save(
        onFailure: () -> Unit = { _state.update { it.copy(pendingMessage = SAVE_FAILED) } },
        change: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                change()
            } catch (_: IOException) {
                onFailure()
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
            _state.update { it.copy(isUpdatingEngine = false, pendingMessage = result.message()) }
        }
    }

    fun onMessageConsumed() {
        _state.update { it.copy(pendingMessage = null) }
    }

    fun onUndoConsumed() {
        _state.update { it.copy(pendingUndo = null) }
    }

    private companion object {
        const val BUNDLED_VERSION = "bawaan aplikasi"
    }

    private fun YtDlpEngine.UpdateResult.message(): String = when (this) {
        YtDlpEngine.UpdateResult.UPDATED -> "Mesin unduh sudah diperbarui"
        YtDlpEngine.UpdateResult.ALREADY_LATEST -> "Mesin unduh sudah versi terbaru"
        YtDlpEngine.UpdateResult.BUSY -> "Versi baru dipasang setelah unduhan selesai"
        YtDlpEngine.UpdateResult.FAILED -> "Gagal memperbarui. Periksa internet, lalu coba lagi"
    }
}
