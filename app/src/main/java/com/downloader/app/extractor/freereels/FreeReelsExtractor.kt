package com.downloader.app.extractor.freereels

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.NO_SUBTITLES
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.array
import com.downloader.app.extractor.parseObject
import com.downloader.app.extractor.retryWhenRefused
import com.downloader.app.extractor.string
import com.downloader.app.extractor.ytdlp.StreamProgress
import com.downloader.app.extractor.ytdlp.YtDlpEngine
import com.downloader.app.extractor.ytdlp.continueIn
import com.downloader.app.extractor.ytdlp.dropStaleResults
import com.downloader.app.extractor.ytdlp.finishedFile
import com.downloader.app.extractor.ytdlp.requireRoom
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient

/** Videos come as a playlist with separate sound tracks, so yt-dlp fetches and joins them. */
class FreeReelsExtractor(
    private val engine: YtDlpEngine,
    http: OkHttpClient,
    signKey: String,
    private val preferredHeight: suspend () -> Int,
) : MediaExtractor {
    override val platforms = setOf(Platform.FREEREELS)

    private val api = FreeReelsApi(http, signKey)
    private val dramaLock = Mutex()
    private var cachedDrama: CachedDrama? = null

    override suspend fun resolve(link: ParsedLink): ResolvedMedia {
        val id = api.seriesId(link.url)
            ?: throw DownloadException(DownloadError.UNSUPPORTED_LINK, "No drama id behind ${link.url}")
        val drama = drama(id, maxAgeMillis = 0)
        if (drama.episodes.isEmpty()) throw DownloadException(DownloadError.NOT_FOUND, "No episodes for $id")
        val playlist = drama.episodes.firstOrNull { it.access != EpisodeAccess.LOCKED }?.playlistUrl
        return ResolvedMedia.Series(
            platform = Platform.FREEREELS,
            sourceUrl = "https://m.mydramawave.com/free-app/share/episode/$id",
            title = drama.title,
            thumbnailUrl = drama.coverUrl,
            collectionId = id,
            episodes = drama.episodes.map { Episode(it.id, it.number, it.access, hasSubtitle = it.subtitleUrl != null) },
            hasDub = playlist?.let { api.hasIndonesianDub(it) },
        )
    }

    override suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File {
        val selector = EpisodeSelector.decode(spec.selector)
        // Free periods end without notice, so access is checked again right before downloading.
        val episode = drama(selector.dramaId, DRAMA_MAX_AGE).episodes.firstOrNull { it.id == selector.episodeId }
            ?: throw DownloadException(DownloadError.NOT_FOUND, "Episode ${selector.episodeId} is gone")
        val playlist = episode.playlistUrl
        if (episode.access == EpisodeAccess.LOCKED || playlist == null) {
            throw DownloadException(DownloadError.EPISODE_LOCKED, "Episode ${episode.number}")
        }
        val height = preferredHeight()
        return retryWhenRefused {
            dropStaleResults(workDir)
            requireRoom(workDir)
            fetch(playlist, episode.subtitleUrl, selector.wantsSubtitles, height, workDir, onProgress)
        }
    }

    private suspend fun fetch(
        playlist: String,
        subtitleUrl: String?,
        wantsSubtitles: Boolean,
        height: Int,
        workDir: File,
        onProgress: (Int?) -> Unit,
    ): File {
        val metadata = describeStreams(api.playlist(playlist)) ?: readMetadata(playlist)
        val isDubbed = hasDub(metadata)
        // The answer about subtitles was given for a dubbed drama, but a single episode may lack the dub.
        val srt = subtitleUrl?.takeIf { wantsSubtitles || !isDubbed }?.let { api.subtitle(it) }
        val infoFile = File(workDir, "info.json")
        infoFile.writeText((if (srt == null) metadata else withSubtitle(metadata, srt)).toString())

        val output = engine.run(playlist, StreamProgress(onProgress)::onLine) {
            addOption("--load-info-json", infoFile.absolutePath)
            addOption("--no-playlist")
            continueIn(workDir)
            addOption("-f", if (isDubbed) "bv*+ba[format_id$=$DUB]" else "bv*+ba/b")
            addOption("-S", "res:$height,vcodec:h264,acodec:aac")
            addOption("--merge-output-format", "mp4")
            if (srt != null) {
                addOption("--write-subs")
                addOption("--sub-langs", SUBTITLE_LANGUAGE)
                addOption("--embed-subs")
                // Embedding writes the file once more and puts its index in front, so the merged file does not need that.
                addOption("--ppa", "Merger+ffmpeg_o:-movflags 0")
            }
        }
        // When addresses from readMetadata fail, yt-dlp reads the link again and loses the subtitle without an error.
        if (srt != null && "[EmbedSubtitle] Embedding subtitles" !in output) {
            throw DownloadException(DownloadError.UNKNOWN, "The subtitle was not embedded")
        }
        return finishedFile(workDir)
    }

    /** Starting yt-dlp takes seconds on a phone, so this is only for playlists that [describeStreams] leaves to it. */
    private suspend fun readMetadata(playlist: String): JsonObject {
        val printed = engine.run(playlist) {
            addOption("--no-playlist")
            // Spares yt-dlp from comparing the address with every site it knows.
            addOption("--ies", "generic")
            addOption("--skip-download")
            addOption("-J")
        }
        return parseObject(printed) ?: throw DownloadException(DownloadError.UNKNOWN, "yt-dlp printed no metadata")
    }

    private suspend fun drama(id: String, maxAgeMillis: Long): FreeReelsDrama = dramaLock.withLock {
        val now = System.currentTimeMillis()
        cachedDrama?.takeIf { it.id == id && now - it.loadedAt < maxAgeMillis }?.drama
            ?: api.drama(id).also { cachedDrama = CachedDrama(id, now, it) }
    }

    private class CachedDrama(val id: String, val loadedAt: Long, val drama: FreeReelsDrama)

    private companion object {
        const val DRAMA_MAX_AGE = 5 * 60_000L
    }
}

private const val DUB = "id-ID"
private const val SUBTITLE_LANGUAGE = "id"

internal data class EpisodeSelector(val dramaId: String, val episodeId: String, val wantsSubtitles: Boolean) {
    companion object {
        fun decode(selector: String): EpisodeSelector {
            val (dramaId, episodeId) = selector.removeSuffix(NO_SUBTITLES).split(':', limit = 2)
            return EpisodeSelector(dramaId, episodeId, wantsSubtitles = !selector.endsWith(NO_SUBTITLES))
        }
    }
}

internal fun withSubtitle(metadata: JsonObject, srt: String): JsonObject {
    val subtitles = buildJsonObject {
        putJsonArray(SUBTITLE_LANGUAGE) {
            addJsonObject {
                put("ext", "srt")
                put("data", srt.removePrefix("\uFEFF"))
            }
        }
    }
    return JsonObject(metadata + ("subtitles" to subtitles))
}

internal fun hasDub(metadata: JsonObject): Boolean = metadata.array("formats").any {
    it.string("vcodec") == "none" && it.string("format_id").orEmpty().endsWith(DUB)
}
