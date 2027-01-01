package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.SubtitleOption
import com.downloader.app.core.hasRoomFor
import com.downloader.app.core.preferred
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

sealed interface LinkState {
    data object Reading : LinkState
    data class Failed(val error: DownloadError) : LinkState {
        /** What the site or the download engine said, for a report. */
        var detail: String? = null
            private set

        constructor(error: DownloadError, detail: String) : this(error) {
            this.detail = detail
        }
    }

    /** An album or a drama, where only the user knows which parts to take, or a video whose quality is asked. */
    data class Choosing(val media: ResolvedMedia) : LinkState
}

/** A pasted link that has not become a download yet. */
data class PendingLink(val id: Long, val link: ParsedLink, val state: LinkState) {
    /** Also true for the full address of a short link, which is what the downloads from it keep. */
    fun isFor(other: ParsedLink): Boolean =
        link == other || state is LinkState.Choosing && state.media.sourceUrl == other.url
}

/** A video that is not offered in the preferred quality and downloads in a lower one. */
data class LowerQuality(val title: String, val height: Int, val preferredHeight: Int)

/**
 * Reads pasted links. Single videos wait for a choice of quality, or download right away in the preferred one.
 * Lives as long as the app process: unlike downloads, links that are still being read are not stored.
 */
class LinkQueue(
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val resolve: suspend (ParsedLink) -> ResolvedMedia,
    private val enqueue: suspend (List<DownloadSpec>) -> List<Long>,
    private val replace: suspend (Long, DownloadSpec) -> Long,
    private val freeBytes: suspend () -> Long = { Long.MAX_VALUE },
    /** Whether the same thing is on this phone or on its way. */
    private val isKnown: suspend (DownloadSpec) -> Boolean = { false },
) {
    private val _pending = MutableStateFlow<List<PendingLink>>(emptyList())

    /** Newest first. */
    val pending: StateFlow<List<PendingLink>> = _pending.asStateFlow()

    private val _videos = MutableStateFlow<Map<Long, ResolvedMedia.Single>>(emptyMap())

    /** What the downloads started here offer besides the quality they use, by download id. */
    val videos: StateFlow<Map<Long, ResolvedMedia.Single>> = _videos.asStateFlow()

    private val _lowerQuality = Channel<LowerQuality>(Channel.UNLIMITED)

    /** Each one is delivered once, also when nobody was listening at the time. */
    val lowerQuality: Flow<LowerQuality> = _lowerQuality.receiveAsFlow()

    /** The subtitles of those downloads, which a change of quality keeps. */
    private val subtitles = ConcurrentHashMap<Long, SubtitleOption>()

    private val lastId = AtomicLong()
    private val jobs = ConcurrentHashMap<Long, Job>()
    private val slots = Semaphore(PARALLEL)

    /** Returns false when the same link is already being read or waits for a choice. */
    fun add(link: ParsedLink): Boolean {
        val entry = PendingLink(lastId.incrementAndGet(), link, LinkState.Reading)
        _pending.update { all ->
            if (all.any { it.isFor(link) && it.state !is LinkState.Failed }) return false
            listOf(entry) + all.filter { it.link != link }
        }
        read(entry.id, link)
        return true
    }

    fun retry(id: Long) {
        val entry = _pending.value.firstOrNull { it.id == id && it.state is LinkState.Failed } ?: return
        setState(id, LinkState.Reading)
        read(id, entry.link)
    }

    fun remove(id: Long) {
        _pending.update { all -> all.filter { it.id != id } }
        jobs.remove(id)?.cancel()
    }

    /** Downloads the video behind the link [id], which waits for this choice, as [option]. */
    suspend fun choose(id: Long, option: QualityOption, subtitle: SubtitleOption? = null) {
        val state = _pending.value.firstOrNull { it.id == id }?.state as? LinkState.Choosing
        val media = state?.media as? ResolvedMedia.Single ?: return
        withContext(NonCancellable) {
            download(media, option, subtitle)
            remove(id)
        }
    }

    /** Starts the download [id] again from zero as [option]. */
    suspend fun changeQuality(id: Long, option: QualityOption) {
        val media = _videos.value[id] ?: return
        // Stopping halfway would drop the old download without starting the new one.
        withContext(NonCancellable) {
            val subtitle = subtitles[id]
            remember(replace(id, spec(media, option, subtitle)), media, subtitle)
            // Only now, because a failed attempt leaves the old download, whose quality can be changed again.
            subtitles -= id
            _videos.update { it - id }
        }
    }

    private fun read(id: Long, link: ParsedLink) {
        jobs[id] = scope.launch {
            try {
                val media = slots.withPermit { resolve(link) }
                // From here on a cancellation would leave a download nobody asked to keep out of the list.
                withContext(NonCancellable) { accept(id, media) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                setState(id, LinkState.Failed(e.error, describeFailure(e)))
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                setState(id, LinkState.Failed(DownloadError.UNKNOWN, describeFailure(e)))
            }
        }
    }

    private suspend fun accept(id: Long, media: ResolvedMedia) {
        if (_pending.value.none { it.id == id }) return
        when (media) {
            is ResolvedMedia.Single -> {
                val current = settings.settings.first()
                val preferredHeight = current.preferredHeight(media.platform)
                val option = media.options.preferred(preferredHeight)
                    ?: throw DownloadException(DownloadError.UNKNOWN, "No format for ${media.sourceUrl}")
                // Without room for the usual quality, only the user knows whether to take a lower one or to clean up.
                // Whether it has to be there twice is up to the user as well.
                if (current.askQuality || !hasRoomFor(option.sizeBytes, freeBytes()) || isKnown(spec(media, option, null))) {
                    setState(id, LinkState.Choosing(media))
                    return
                }
                download(media, option)
                if (option.height != null && option.height < preferredHeight) {
                    _lowerQuality.trySend(LowerQuality(media.title, option.height, preferredHeight))
                }
                remove(id)
            }
            is ResolvedMedia.Gallery if media.items.size == 1 -> {
                val specs = DownloadSpecs.gallery(media, media.items, toGallery(media.platform))
                if (isKnown(specs.single())) {
                    setState(id, LinkState.Choosing(media))
                    return
                }
                val _ = enqueue(specs)
                remove(id)
            }
            else -> setState(id, LinkState.Choosing(media))
        }
    }

    private suspend fun download(media: ResolvedMedia.Single, option: QualityOption, subtitle: SubtitleOption? = null) =
        remember(enqueue(listOf(spec(media, option, subtitle))).first(), media, subtitle)

    private suspend fun spec(media: ResolvedMedia.Single, option: QualityOption, subtitle: SubtitleOption?) =
        DownloadSpecs.single(media, option, toGallery(media.platform), subtitle)

    private suspend fun toGallery(platform: Platform) = platform in settings.settings.first().galleryPlatforms

    private fun remember(downloadId: Long, media: ResolvedMedia.Single, subtitle: SubtitleOption?) {
        if (subtitle != null) subtitles[downloadId] = subtitle
        _videos.update { it + (downloadId to media) }
    }

    private fun setState(id: Long, state: LinkState) =
        _pending.update { all -> all.map { if (it.id == id) it.copy(state = state) else it } }

    private companion object {
        /** Reading YouTube keeps the phone's processor busy, so only a few at once. */
        const val PARALLEL = 2
    }
}
