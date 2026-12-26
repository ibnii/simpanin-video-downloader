package com.downloader.app.extractor.ytdlp

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.downloadTo
import com.downloader.app.extractor.parseObject
import com.downloader.app.extractor.retryWhenRefused
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import java.io.File

class YtDlpExtractor(private val engine: YtDlpEngine, private val http: OkHttpClient) : MediaExtractor {
    override val platforms = setOf(Platform.YOUTUBE, Platform.TIKTOK, Platform.INSTAGRAM)

    private val metadataLock = Mutex()
    private var cached: CachedMetadata? = null

    override suspend fun resolve(link: ParsedLink): ResolvedMedia = parseMedia(metadata(link.url, maxAgeMillis = 0), link)
        ?: throw DownloadException(DownloadError.NOT_FOUND, "Nothing to download at ${link.url}")

    override suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File =
        when (val selector = Selector.decode(spec.selector)) {
            is Selector.Image -> {
                val url = imageUrl(metadata(spec.sourceUrl, METADATA_MAX_AGE), selector)
                    ?: throw DownloadException(DownloadError.NOT_FOUND, "Picture is gone")
                http.downloadTo(url, "Mozilla/5.0", onProgress) { type -> File(workDir, "image.${imageExtension(type)}") }
            }
            is Selector.Video -> fetch(spec, workDir, onProgress) {
                addOption("--no-playlist")
                videoOptions(selector.height)
            }
            is Selector.EntryVideo -> fetch(spec, workDir, onProgress) {
                addOption("--playlist-items", selector.entry + 1)
                videoOptions(null)
            }
            is Selector.Audio -> fetch(spec, workDir, onProgress) {
                addOption("--no-playlist")
                addOption("-f", "ba[ext=m4a]/ba/b")
                addOption("-x")
                addOption("--audio-format", selector.format)
                addOption("--audio-quality", 0)
            }
        }

    private fun YoutubeDLRequest.videoOptions(height: Int?) {
        addOption("-f", "bv*+ba/b")
        val limit = height?.let { "res:$it," }.orEmpty()
        // H.264 plays everywhere but stops at 1080p; above that an MP4 stream is the most compatible choice.
        val preference = if (height == null || height <= 1080) "vcodec:h264,acodec:aac" else "ext:mp4:m4a,proto:https"
        addOption("-S", limit + preference)
        addOption("--merge-output-format", "mp4/mkv")
    }

    private suspend fun fetch(
        spec: DownloadSpec,
        workDir: File,
        onProgress: (Int?) -> Unit,
        options: YoutubeDLRequest.() -> Unit,
    ): File = retryWhenRefused {
        workDir.listFiles()?.forEach(File::deleteRecursively)
        val progress = StreamProgress(onProgress)
        // Reading a YouTube page takes many seconds on a phone, so reuse what the preview already read once.
        // yt-dlp reads the page again by itself when the saved addresses no longer work.
        val saved = metadataLock.withLock { cached?.takeIf { it.url == spec.sourceUrl && it.isFresh(METADATA_MAX_AGE) } }
        val infoFile = saved?.let { File(workDir, "info.json").apply { writeText(it.json.toString()) } }
        engine.run(spec.sourceUrl, progress::onLine) {
            if (infoFile != null) addOption("--load-info-json", infoFile.absolutePath)
            addOption("--concurrent-fragments", 4)
            addOption("--no-mtime")
            addOption("-o", "${workDir.absolutePath}/media.%(ext)s")
            options()
        }
        workDir.listFiles()?.singleOrNull { it.nameWithoutExtension == "media" && it.length() > 0 }
            ?: throw DownloadException(DownloadError.UNKNOWN, "yt-dlp left ${workDir.list()?.toList()}")
    }

    private suspend fun metadata(url: String, maxAgeMillis: Long): JsonObject = metadataLock.withLock {
        cached?.takeIf { it.url == url && it.isFresh(maxAgeMillis) }?.json ?: retryWhenRefused {
            val output = engine.run(url) {
                addOption("--no-playlist")
                // Photo posts have no formats; their pictures arrive as thumbnails.
                addOption("--ignore-no-formats-error")
                addOption("--skip-download")
                addOption("-J")
            }
            parseObject(output) ?: throw DownloadException(DownloadError.UNKNOWN, "yt-dlp printed no metadata")
        }.also { cached = CachedMetadata(url, System.currentTimeMillis(), it) }
    }

    private class CachedMetadata(val url: String, val loadedAt: Long, val json: JsonObject) {
        fun isFresh(maxAgeMillis: Long) = System.currentTimeMillis() - loadedAt < maxAgeMillis
    }

    private companion object {
        const val METADATA_MAX_AGE = 10 * 60_000L

        fun imageExtension(contentType: String?) = when (contentType?.substringBefore(';')?.trim()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heic", "image/heif" -> "heic"
            else -> "jpg"
        }
    }
}

/** yt-dlp counts to 100 once per stream; picture and sound together should count only once. */
internal class StreamProgress(private val report: (Int?) -> Unit) {
    private var stream = 0
    private var last = 0

    fun onLine(progress: Float, line: String) {
        if (line.startsWith("[download] Destination:")) {
            // The value that comes with this line still belongs to the previous stream.
            stream++
            return
        }
        if (progress < 0 || stream == 0) return
        val percent = if (stream == 1) progress * 0.9f else 90 + progress * 0.1f
        last = maxOf(last, percent.toInt().coerceAtMost(99))
        report(last)
    }
}
