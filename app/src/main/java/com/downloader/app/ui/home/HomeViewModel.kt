package com.downloader.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.Episode
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.link.parseLink
import com.downloader.app.ui.common.message
import com.downloader.app.ui.common.preferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface HomePhase {
    data object Idle : HomePhase
    data class Resolving(val link: ParsedLink, val showYouTubeHint: Boolean = false) : HomePhase
    data class Failed(val link: ParsedLink, val error: DownloadError) : HomePhase
    data class Ready(
        val media: ResolvedMedia,
        val saveToGallery: Boolean,
        val selectedOption: QualityOption? = null,
        val selectedGalleryIndices: Set<Int> = emptySet(),
    ) : HomePhase
}

data class HomeUiState(
    val linkInput: String = "",
    val inputError: String? = null,
    val phase: HomePhase = HomePhase.Idle,
    val isEnqueuing: Boolean = false,
    val pendingMessage: String? = null,
    val shouldOpenDownloads: Boolean = false,
)

class HomeViewModel(
    private val resolveLink: suspend (ParsedLink) -> ResolvedMedia,
    private val settings: SettingsRepository,
    private val enqueueDownloads: suspend (List<DownloadSpec>) -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var resolveJob: Job? = null
    private var latestRequestId = 0L

    fun onLinkInputChange(value: String) {
        _state.update { it.copy(linkInput = value, inputError = null) }
    }

    fun clearLinkInput() {
        _state.update { it.copy(linkInput = "", inputError = null) }
    }

    fun pasteFromClipboard(text: String?) {
        if (text.isNullOrBlank()) {
            _state.update { it.copy(inputError = "Clipboard kosong. Salin link dulu.") }
            return
        }
        submitText(text)
    }

    fun submitText(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            cancelActiveRequest()
            _state.update {
                it.copy(
                    linkInput = "",
                    inputError = "Tempel atau ketik link dulu.",
                    phase = HomePhase.Idle,
                )
            }
            return
        }

        val parsed = parseLink(trimmed)
        if (parsed == null) {
            cancelActiveRequest()
            _state.update {
                it.copy(
                    linkInput = trimmed,
                    inputError = DownloadError.UNSUPPORTED_LINK.message(),
                    phase = HomePhase.Idle,
                )
            }
            return
        }

        _state.update { it.copy(linkInput = trimmed, inputError = null) }
        startResolve(parsed)
    }

    fun retry() {
        val failed = _state.value.phase as? HomePhase.Failed ?: return
        startResolve(failed.link)
    }

    fun cancelResolve() {
        cancelActiveRequest()
        _state.update { it.copy(phase = HomePhase.Idle) }
    }

    fun reset() {
        cancelActiveRequest()
        _state.update { HomeUiState() }
    }

    fun selectQuality(option: QualityOption) {
        _state.update { current ->
            val ready = current.phase as? HomePhase.Ready ?: return@update current
            if (ready.media !is ResolvedMedia.Single) return@update current
            current.copy(phase = ready.copy(selectedOption = option))
        }
    }

    fun toggleGalleryItem(index: Int) {
        _state.update { current ->
            val ready = current.phase as? HomePhase.Ready ?: return@update current
            val gallery = ready.media as? ResolvedMedia.Gallery ?: return@update current
            if (index !in gallery.items.indices) return@update current
            val next = if (index in ready.selectedGalleryIndices) {
                ready.selectedGalleryIndices - index
            } else {
                ready.selectedGalleryIndices + index
            }
            current.copy(phase = ready.copy(selectedGalleryIndices = next))
        }
    }

    fun toggleAllGalleryItems() {
        _state.update { current ->
            val ready = current.phase as? HomePhase.Ready ?: return@update current
            val gallery = ready.media as? ResolvedMedia.Gallery ?: return@update current
            val all = gallery.items.indices.toSet()
            val next = if (ready.selectedGalleryIndices.size == gallery.items.size) emptySet() else all
            current.copy(phase = ready.copy(selectedGalleryIndices = next))
        }
    }

    fun setSaveToGallery(enabled: Boolean) {
        _state.update { current ->
            val ready = current.phase as? HomePhase.Ready ?: return@update current
            current.copy(phase = ready.copy(saveToGallery = enabled))
        }
    }

    fun enqueueCurrent() {
        val current = _state.value
        if (current.isEnqueuing) return
        val ready = current.phase as? HomePhase.Ready ?: return
        val specs = when (val media = ready.media) {
            is ResolvedMedia.Single -> {
                val option = ready.selectedOption ?: return
                listOf(DownloadSpecs.single(media, option, ready.saveToGallery))
            }
            is ResolvedMedia.Gallery -> {
                val selected = if (media.items.size == 1) {
                    media.items
                } else {
                    media.items.filterIndexed { index, _ -> index in ready.selectedGalleryIndices }
                }
                if (selected.isEmpty()) return
                DownloadSpecs.gallery(media, selected, ready.saveToGallery)
            }
            is ResolvedMedia.Series -> return
        }
        enqueueSpecs(specs)
    }

    fun enqueueSeries(episodes: List<Episode>) {
        val current = _state.value
        if (current.isEnqueuing) return
        val ready = current.phase as? HomePhase.Ready ?: return
        val series = ready.media as? ResolvedMedia.Series ?: return
        val specs = DownloadSpecs.series(series, episodes, ready.saveToGallery)
        if (specs.isEmpty()) return
        enqueueSpecs(specs)
    }

    fun onEffectsConsumed() {
        _state.update { it.copy(pendingMessage = null, shouldOpenDownloads = false) }
    }

    private fun startResolve(link: ParsedLink) {
        resolveJob?.cancel()
        val requestId = ++latestRequestId
        _state.update { it.copy(phase = HomePhase.Resolving(link)) }

        resolveJob = viewModelScope.launch {
            val hintJob = if (link.platform == Platform.YOUTUBE) {
                launch {
                    delay(YOUTUBE_HINT_DELAY_MS)
                    _state.update { current ->
                        val resolving = current.phase as? HomePhase.Resolving
                        if (requestId == latestRequestId && resolving != null) {
                            current.copy(phase = resolving.copy(showYouTubeHint = true))
                        } else {
                            current
                        }
                    }
                }
            } else {
                null
            }

            try {
                val media = resolveLink(link)
                hintJob?.cancel()
                val currentSettings = settings.settings.first()
                if (requestId != latestRequestId) return@launch

                val ready = HomePhase.Ready(
                    media = media,
                    saveToGallery = media.platform in currentSettings.galleryPlatforms,
                    selectedOption = (media as? ResolvedMedia.Single)?.options?.preferred(currentSettings.preferredHeight),
                    selectedGalleryIndices = (media as? ResolvedMedia.Gallery)?.items?.indices?.toSet().orEmpty(),
                )
                _state.update { it.copy(phase = ready) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                if (requestId == latestRequestId) {
                    _state.update { it.copy(phase = HomePhase.Failed(link, e.error)) }
                }
            } catch (_: Exception) {
                if (requestId == latestRequestId) {
                    _state.update { it.copy(phase = HomePhase.Failed(link, DownloadError.UNKNOWN)) }
                }
            } finally {
                hintJob?.cancel()
            }
        }
    }

    private fun enqueueSpecs(specs: List<DownloadSpec>) {
        viewModelScope.launch {
            _state.update { it.copy(isEnqueuing = true) }
            try {
                enqueueDownloads(specs)
                cancelActiveRequest()
                _state.update {
                    HomeUiState(
                        pendingMessage = "Ditambahkan ke unduhan",
                        shouldOpenDownloads = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                _state.update { it.copy(isEnqueuing = false, pendingMessage = e.error.message()) }
            } catch (_: Exception) {
                _state.update { it.copy(isEnqueuing = false, pendingMessage = DownloadError.UNKNOWN.message()) }
            }
        }
    }

    private fun cancelActiveRequest() {
        latestRequestId++
        resolveJob?.cancel()
        resolveJob = null
    }

    companion object {
        const val YOUTUBE_HINT_DELAY_MS = 6_000L
    }
}
