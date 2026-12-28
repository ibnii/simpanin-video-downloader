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
import com.downloader.app.extractor.retryDownloadWhenRefused
import com.downloader.app.extractor.retryWhenRefused
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import java.io.File

/** [preferredHeight] applies to videos in a post, which offer no choice of their own. */
class YtDlpExtractor(
    private val engine: YtDlpEngine,
    private val http: OkHttpClient,
    private val preferredHeight: suspend (Platform) -> Int,
) : MediaExtractor {
    override val platforms = setOf(Platform.YOUTUBE, Platform.TIKTOK, Platform.INSTAGRAM)

    private val cache = MetadataCache(load = ::readMetadata)

    override suspend fun resolve(link: ParsedLink): ResolvedMedia = parseMedia(metadata(link.url, maxAgeMillis = 0), link)
        ?: throw DownloadException(DownloadError.NOT_FOUND, "Nothing to download at ${link.url}")

    override suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File =
        when (val selector = Selector.decode(spec.selector)) {
            is Selector.Image -> retryDownloadWhenRefused(
                prepare = { attempt ->
                    // A refused address may have expired, so later attempts read the post again.
                    imageUrl(metadata(spec.sourceUrl, if (attempt == 0) METADATA_MAX_AGE else 0), selector)
                        ?: throw DownloadException(DownloadError.NOT_FOUND, "Picture is gone")
                },
            ) { url ->
                http.downloadTo(url, "Mozilla/5.0", onProgress) { type -> File(workDir, "image.${imageExtension(type)}") }
            }
            is Selector.Video -> fetch(spec, workDir, onProgress) {
                addOption("--no-playlist")
                videoOptions(selector.height)
            }
            is Selector.EntryVideo -> {
                val height = preferredHeight(spec.platform)
                fetch(spec, workDir, onProgress) {
                    addOption("--playlist-items", selector.entry + 1)
                    videoOptions(height)
                }
            }
            is Selector.Audio -> fetch(spec, workDir, onProgress, convertsTo = selector.format) {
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
        convertsTo: String? = null,
        options: YoutubeDLRequest.() -> Unit,
    ): File = retryWhenRefused {
        dropStaleResults(workDir, convertsTo)
        val progress = StreamProgress(onProgress)
        // Reading a YouTube page takes many seconds on a phone, so reuse what the preview already read once.
        // yt-dlp reads the page again by itself when the saved addresses no longer work.
        val infoFile = cache.peek(spec.sourceUrl, METADATA_MAX_AGE)?.let { File(workDir, "info.json").apply { writeText(it) } }
        engine.run(spec.sourceUrl, progress::onLine) {
            if (infoFile != null) addOption("--load-info-json", infoFile.absolutePath)
            continueIn(workDir)
            options()
        }
        finishedFile(workDir)
    }

    private suspend fun metadata(url: String, maxAgeMillis: Long): JsonObject = parseMetadata(cache.get(url, maxAgeMillis))

    private suspend fun readMetadata(url: String): String = retryWhenRefused {
        val output = engine.run(url) {
            addOption("--no-playlist")
            // Photo posts have no formats; their pictures arrive as thumbnails. YouTube has none, and there the option
            // would hide why a video cannot be downloaded.
            if (!isYouTube(url)) addOption("--ignore-no-formats-error")
            addOption("--skip-download")
            addOption("-J")
        }
        // Checked before it is kept, so an unusable answer is not handed out again.
        parseMetadata(output).toString()
    }

    private fun parseMetadata(text: String): JsonObject =
        parseObject(text) ?: throw DownloadException(DownloadError.UNKNOWN, "yt-dlp printed no metadata")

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

private const val RESULT_FILE = "result.txt"

/** The only form a YouTube link has here. Elsewhere "youtube.com" can be part of a user name. */
internal fun isYouTube(url: String) = url.startsWith("https://www.youtube.com/")

/** Makes yt-dlp continue what an interrupted attempt left in [workDir]. Afterwards [finishedFile] knows the result. */
internal fun YoutubeDLRequest.continueIn(workDir: File) {
    addOption("--concurrent-fragments", 4)
    // By default pieces that cannot be fetched are left out, and the next attempt takes the shorter stream for complete.
    addOption("--abort-on-unavailable-fragments")
    addOption("--no-mtime")
    // yt-dlp continues any unfinished file with the right name, so another format must never find it.
    addOption("-o", "${workDir.absolutePath}/%(format_id)s/media.%(ext)s")
    // Otherwise a stream that was complete before the interruption is never repaired.
    addOption("--fixup", "force")
    addCommands(listOf("--print-to-file", "after_move:filepath", File(workDir, RESULT_FILE).absolutePath))
}

/**
 * Removes what an interrupted attempt left and yt-dlp cannot continue. A conversion to [convertsTo] writes straight to
 * its final name and deletes its source last, so it was cut off when both are there.
 */
internal fun dropStaleResults(workDir: File, convertsTo: String? = null) {
    File(workDir, RESULT_FILE).delete()
    workDir.listFiles().orEmpty().forEach { folder ->
        val files = folder.listFiles().orEmpty()
        files.filter { it.nameWithoutExtension == "media.temp" }.forEach(File::delete)
        // yt-dlp may note a piece as saved before it is. After it was killed, only a new start is certain to have them all.
        files.filter { it.extension == "ytdl" }.forEach { note ->
            files.filter { it == note || it.name.startsWith("${note.nameWithoutExtension}.part") }.forEach(File::delete)
        }
        val complete = files.filter { it.nameWithoutExtension == "media" }
        if (complete.size > 1) complete.filter { it.extension == convertsTo }.forEach(File::delete)
    }
}

/** The file yt-dlp reported as finished. The folder may also hold parts and files of earlier attempts. */
internal fun finishedFile(workDir: File): File {
    val path = File(workDir, RESULT_FILE).takeIf { it.exists() }?.readLines()?.lastOrNull { it.isNotBlank() }
    return path?.let { File(it) }?.takeIf { it.length() > 0 } ?: throw DownloadException(
        DownloadError.UNKNOWN,
        "yt-dlp left ${workDir.walk().filter { it.isFile }.map { it.name }.toList()}",
    )
}

/** yt-dlp counts to 100 once per stream; picture and sound together should count only once. */
internal class StreamProgress(private val report: (Int?) -> Unit) {
    private var stream = 0
    private var last = 0

    fun onLine(progress: Float, line: String) {
        // A stream that an earlier attempt completed is only mentioned.
        if (line.startsWith("[download] Destination:") || line.endsWith(" has already been downloaded")) {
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
