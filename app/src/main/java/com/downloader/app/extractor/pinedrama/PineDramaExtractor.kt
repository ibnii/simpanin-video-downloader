package com.downloader.app.extractor.pinedrama

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.Episode
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.continueDownloadTo
import com.downloader.app.extractor.retryDownloadWhenRefused
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.io.File

/** [preferredHeight] applies to every episode, because a drama offers no choice of its own. */
class PineDramaExtractor(private val http: OkHttpClient, private val preferredHeight: suspend () -> Int) : MediaExtractor {
    override val platforms = setOf(Platform.PINEDRAMA)

    private val api = PineDramaApi(http)
    private val panelLock = Mutex()
    private var cachedPanel: CachedPanel? = null

    override suspend fun resolve(link: ParsedLink): ResolvedMedia {
        val id = api.idFromShareLink(link.url)
            ?: throw DownloadException(DownloadError.UNSUPPORTED_LINK, "No drama id behind ${link.url}")
        val video = api.video(id)
        val collectionId = video?.collectionId ?: id
        val episodes = panel(collectionId, maxAgeMillis = 0)
        if (episodes.isEmpty()) throw DownloadException(DownloadError.NOT_FOUND, "No episodes for $collectionId")
        val described = video ?: api.video(episodes.first().videoId)
        return ResolvedMedia.Series(
            platform = Platform.PINEDRAMA,
            sourceUrl = link.url,
            title = described?.collectionName ?: "Drama $collectionId",
            thumbnailUrl = described?.coverUrl,
            collectionId = collectionId,
            episodes = episodes,
        )
    }

    override suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File {
        val (collectionId, videoId) = spec.selector.split(':', limit = 2)
        return retryDownloadWhenRefused(prepare = { playUrls(collectionId, videoId) }) { urls ->
            downloadFirst(urls, File(workDir, "episode.mp4"), onProgress)
        }
    }

    private suspend fun playUrls(collectionId: String, videoId: String): List<String> {
        // Free periods end without notice, so access is checked again right before downloading.
        val episode = panel(collectionId, PANEL_MAX_AGE).firstOrNull { it.videoId == videoId }
            ?: throw DownloadException(DownloadError.NOT_FOUND, "Episode $videoId is gone")
        if (!episode.isDownloadable) throw DownloadException(DownloadError.EPISODE_LOCKED, "Episode ${episode.number}")

        return api.video(videoId)?.playUrls(preferredHeight()).orEmpty()
            .ifEmpty { throw DownloadException(DownloadError.NOT_FOUND, "No stream for $videoId") }
    }

    private suspend fun downloadFirst(urls: List<String>, target: File, onProgress: (Int?) -> Unit): File {
        var failure: DownloadException? = null
        for (url in urls) {
            try {
                return http.continueDownloadTo(target, url, PINEDRAMA_USER_AGENT, onProgress)
            } catch (e: DownloadException) {
                if (e.error == DownloadError.STORAGE_FULL) throw e
                // A refusal may be over in a moment, so it says more than what went wrong elsewhere.
                if (failure?.error != DownloadError.RATE_LIMITED) failure = e
            }
        }
        throw checkNotNull(failure)
    }

    private suspend fun panel(collectionId: String, maxAgeMillis: Long): List<Episode> = panelLock.withLock {
        val now = System.currentTimeMillis()
        cachedPanel?.takeIf { it.collectionId == collectionId && now - it.loadedAt < maxAgeMillis }?.episodes
            ?: api.episodes(collectionId).also { cachedPanel = CachedPanel(collectionId, now, it) }
    }

    private class CachedPanel(val collectionId: String, val loadedAt: Long, val episodes: List<Episode>)

    private companion object {
        const val PANEL_MAX_AGE = 5 * 60_000L
    }
}
