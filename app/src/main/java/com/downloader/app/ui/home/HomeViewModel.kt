package com.downloader.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.Episode
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.PlaylistVideo
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.SubtitleOption
import com.downloader.app.core.link.parseLink
import com.downloader.app.core.preferred
import com.downloader.app.download.LinkQueue
import com.downloader.app.download.LinkState
import com.downloader.app.download.LowerQuality
import com.downloader.app.ui.common.message
import com.downloader.app.ui.episodes.LanguageQuestion
import com.downloader.app.ui.episodes.languageQuestion
import com.downloader.app.ui.episodes.wantsSubtitles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** An album or drama whose parts are being picked, or a video whose quality is. */
data class HomeChoice(
    val linkId: Long,
    val media: ResolvedMedia,
    val saveToGallery: Boolean,
    val selectedIndices: Set<Int> = emptySet(),
    /** For a video or a playlist: the quality that is selected at first. */
    val suggested: QualityOption? = null,
    val language: LanguageChoice? = null,
)

/** [episodes] wait until the user answered [question]. */
data class LanguageChoice(val question: LanguageQuestion, val episodes: List<Episode>)

data class HomeUiState(
    val isTyping: Boolean = false,
    val linkInput: String = "",
    val inputError: String? = null,
    /** The running download whose quality is being changed. */
    val qualityOf: Long? = null,
    val choice: HomeChoice? = null,
    val isEnqueuing: Boolean = false,
    val pendingMessage: String? = null,
)

class HomeViewModel(
    private val links: LinkQueue,
    private val settings: SettingsRepository,
    private val enqueueDownloads: suspend (List<DownloadSpec>) -> Unit,
    private val records: suspend () -> List<DownloadRecord> = { emptyList() },
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val offered = mutableSetOf<Long>()

    /** A link that took the place of an open picker. Its own one opens even though the other link still waits. */
    private var replacing: Long? = null

    init {
        viewModelScope.launch {
            links.pending.collect { all ->
                val new = all.filter { it.state is LinkState.Choosing && offered.add(it.id) }
                val current = _state.value
                val isFree = current.choice == null && current.qualityOf == null && !current.isTyping
                // With other links around, opening the picker by itself would interrupt the user. Failed ones only wait
                // to be tried again or removed.
                val next = new.firstOrNull { it.id == replacing }
                    ?: new.singleOrNull()?.takeIf { all.count { it.state !is LinkState.Failed } == 1 }
                if (next != null && isFree) openChoice(next.id)
            }
        }
        viewModelScope.launch {
            links.lowerQuality.collect { lower -> _state.update { it.copy(pendingMessage = lower.message()) } }
        }
    }

    fun toggleTyping() {
        _state.update { it.copy(isTyping = !it.isTyping, linkInput = "", inputError = null) }
    }

    fun onLinkInputChange(value: String) {
        _state.update { it.copy(linkInput = value, inputError = null) }
    }

    fun paste(text: String?) {
        if (text.isNullOrBlank()) {
            _state.update { it.copy(pendingMessage = "Clipboard kosong. Salin link dulu.") }
        } else {
            submit(text)
        }
    }

    /** A text without a usable link opens in the field, where it can be corrected. */
    fun submit(text: String) {
        val trimmed = text.trim()
        val link = parseLink(trimmed)
        val open = _state.value.choice
        // A picker left open would hide the one of the link that is asked for now.
        val isReplacing = link != null && open != null && links.pending.value.none { it.id == open.linkId && it.isFor(link) }
        _state.update {
            when {
                trimmed.isEmpty() -> it.copy(isTyping = true, inputError = "Ketik link dulu.")
                link == null -> it.copy(isTyping = true, linkInput = trimmed, inputError = if (hasAddress(trimmed)) DownloadError.UNSUPPORTED_LINK.message() else NO_LINK)
                else -> it.copy(
                    isTyping = false, linkInput = "", inputError = null, choice = if (isReplacing) null else it.choice,
                )
            }
        }
        if (link == null) return
        val isNew = links.add(link)
        if (isNew || isReplacing) {
            replacing = links.pending.value.firstOrNull { isReplacing && it.isFor(link) && it.state !is LinkState.Failed }?.id
        }
        if (!isNew) openAgain(link)
    }

    /** Sending a link that waits for a choice asks for exactly that one, so other links in the list do not matter. */
    private fun openAgain(link: ParsedLink) {
        val waiting = links.pending.value.firstOrNull { it.isFor(link) && it.state is LinkState.Choosing }
        val current = _state.value
        when {
            waiting != null && current.choice?.linkId == waiting.id -> Unit
            waiting != null && current.choice == null && current.qualityOf == null -> openChoice(waiting.id)
            else -> _state.update { it.copy(pendingMessage = "Link ini sudah ada di antrean.") }
        }
    }

    fun openQuality(downloadId: Long) = _state.update { it.copy(qualityOf = downloadId) }

    fun closeQuality() = _state.update { it.copy(qualityOf = null) }

    fun changeQuality(downloadId: Long, option: QualityOption) {
        launchReporting { links.changeQuality(downloadId, option) }
    }

    fun openChoice(linkId: Long) {
        val media = (links.pending.value.firstOrNull { it.id == linkId }?.state as? LinkState.Choosing)?.media ?: return
        viewModelScope.launch {
            val current = settings.settings.first()
            val toGallery = media.platform in current.galleryPlatforms
            val chosen = (media as? ResolvedMedia.Gallery)?.let { itemsToOffer(it, knownFiles(records(), it)) }.orEmpty()
            val options = (media as? ResolvedMedia.Single)?.options ?: (media as? ResolvedMedia.Playlist)?.options
            val suggested = options?.preferred(current.preferredHeight(media.platform))
            _state.update {
                // Something else, or this same picker, can have opened while the settings were read.
                if (it.choice != null || it.qualityOf != null) return@update it
                it.copy(choice = HomeChoice(linkId, media, toGallery, chosen, suggested))
            }
        }
    }

    /** The sheet closes itself. If this fails, the link is still in the list. */
    fun downloadVideo(option: QualityOption, subtitle: SubtitleOption? = null) {
        val choice = _state.value.choice ?: return
        launchReporting {
            links.choose(choice.linkId, option, subtitle)
            // The suggestion can be lower than the usual quality, just because this video has nothing better.
            if (option.height != null && option != choice.suggested) {
                settings.setPreferredHeight(setOf(choice.media.platform), option.height)
            }
        }
    }

    /** The link stays in the list, so the picker can be opened again. */
    fun closeChoice() = _state.update { it.copy(choice = null) }

    fun toggleItem(index: Int) = updateChoice { choice ->
        val selected = choice.selectedIndices
        choice.copy(selectedIndices = if (index in selected) selected - index else selected + index)
    }

    fun toggleAllItems() = updateChoice { choice ->
        val all = (choice.media as ResolvedMedia.Gallery).items.indices.toSet()
        choice.copy(selectedIndices = if (choice.selectedIndices == all) emptySet() else all)
    }

    fun setSaveToGallery(enabled: Boolean) = updateChoice { it.copy(saveToGallery = enabled) }

    fun enqueueItems() {
        val choice = _state.value.choice ?: return
        val gallery = choice.media as? ResolvedMedia.Gallery ?: return
        val items = gallery.items.filterIndexed { index, _ -> index in choice.selectedIndices }
        enqueueChosen(choice, DownloadSpecs.gallery(gallery, items, choice.saveToGallery))
    }

    fun enqueueVideos(videos: List<PlaylistVideo>, option: QualityOption) {
        val choice = _state.value.choice ?: return
        val playlist = choice.media as? ResolvedMedia.Playlist ?: return
        enqueueChosen(choice, DownloadSpecs.playlist(playlist, videos, option, choice.saveToGallery))
    }

    fun enqueueEpisodes(episodes: List<Episode>) {
        val choice = _state.value.choice ?: return
        val series = choice.media as? ResolvedMedia.Series ?: return
        launchReporting {
            val remembered = settings.settings.first().subtitlesWithDub
            val question = languageQuestion(series, episodes, remembered)
            if (question != null) {
                updateChoice { it.copy(language = LanguageChoice(question, episodes)) }
            } else {
                enqueueChosen(choice, DownloadSpecs.series(series, episodes, choice.saveToGallery, wantsSubtitles(series, remembered)))
            }
        }
    }

    fun answerLanguage(withSubtitles: Boolean, remember: Boolean) {
        val choice = _state.value.choice ?: return
        val series = choice.media as? ResolvedMedia.Series ?: return
        val episodes = choice.language?.episodes ?: return
        dismissLanguage()
        if (remember) launchReporting { settings.setSubtitlesWithDub(withSubtitles) }
        enqueueChosen(choice, DownloadSpecs.series(series, episodes, choice.saveToGallery, withSubtitles))
    }

    fun dismissLanguage() = updateChoice { it.copy(language = null) }

    fun onMessageConsumed() = _state.update { it.copy(pendingMessage = null) }

    private fun updateChoice(change: (HomeChoice) -> HomeChoice) =
        _state.update { it.copy(choice = it.choice?.let(change)) }

    private fun enqueueChosen(choice: HomeChoice, specs: List<DownloadSpec>) {
        if (specs.isEmpty() || _state.value.isEnqueuing) return
        _state.update { it.copy(isEnqueuing = true) }
        launchReporting {
            try {
                enqueueDownloads(specs)
                links.remove(choice.linkId)
                // Another link can have taken its place in the meantime.
                _state.update { if (it.choice?.linkId == choice.linkId) it.copy(choice = null) else it }
            } finally {
                _state.update { it.copy(isEnqueuing = false) }
            }
        }
    }

    private fun LowerQuality.message(): String {
        val name = if (title.length > MAX_TITLE) title.take(MAX_TITLE).trimEnd() + "…" else title
        return "“$name” tidak tersedia dalam ${preferredHeight}p. Diunduh dalam ${height}p."
    }

    private fun launchReporting(block: suspend () -> Unit) {
        viewModelScope.launch {
            val error = try {
                block()
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                e.error
            } catch (_: Exception) {
                DownloadError.UNKNOWN
            }
            _state.update { it.copy(pendingMessage = error.message()) }
        }
    }

    private companion object {
        /** Keeps the qualities at the end of the message in view. */
        const val MAX_TITLE = 40
        const val NO_LINK = "Tidak ada link di teks ini."

        /** Something with a scheme, "www." or a path, or a bare domain that is the whole text. */
        val ADDRESS = Regex("""(?i)[a-z][a-z0-9+.-]*://\S|\bwww\.\S|\b(?:[a-z0-9-]+\.)+[a-z]{2,}/|^(?:[a-z0-9-]+\.)+[a-z]{2,}$""")

        fun hasAddress(text: String): Boolean = ADDRESS.containsMatchIn(text)
    }
}
