package com.downloader.app.extractor.ytdlp

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.MIN_FREE_BYTES
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.array
import com.downloader.app.extractor.downloadTo
import com.downloader.app.extractor.int
import com.downloader.app.extractor.long
import com.downloader.app.extractor.obj
import com.downloader.app.extractor.parseObject
import com.downloader.app.extractor.retryDownloadWhenRefused
import com.downloader.app.extractor.retryWhenRefused
import com.downloader.app.extractor.string
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import java.io.File
import java.io.RandomAccessFile

/** [preferredHeight] applies to videos in a post, which offer no choice of their own. */
class YtDlpExtractor(
    private val engine: YtDlpEngine,
    private val http: OkHttpClient,
    private val preferredHeight: suspend (Platform) -> Int,
) : MediaExtractor {
    override val platforms = setOf(Platform.YOUTUBE, Platform.TIKTOK, Platform.INSTAGRAM)

    private val cache = MetadataCache(load = ::readMetadata)

    override suspend fun resolve(link: ParsedLink): ResolvedMedia = read(link)
        ?: throw DownloadException(DownloadError.NOT_FOUND, "Nothing to download at ${link.url}")

    private suspend fun read(link: ParsedLink): ResolvedMedia? =
        if (isPlaylist(link.url)) parsePlaylist(readPlaylist(link.url), link) else parseMedia(metadata(link.url, maxAgeMillis = 0), link)

    /** Only the list. Reading every video in it would take minutes, and YouTube would refuse before the end. */
    private suspend fun readPlaylist(url: String): JsonObject = retryWhenRefused {
        parseMetadata(
            engine.run(url) {
                addOption("--flat-playlist")
                addOption("--playlist-items", "1:$MAX_PLAYLIST")
                addOption("-J")
            },
        )
    }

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
            is Selector.Video -> fetch(spec, workDir, onProgress, hasSubtitle = selector.subtitle != null) {
                addOption("--no-playlist")
                videoOptions(selector.height, isYouTube(spec.sourceUrl))
                selector.subtitle?.let { subtitleOptions(it) }
            }
            is Selector.EntryVideo -> {
                val height = preferredHeight(spec.platform)
                fetch(spec, workDir, onProgress) {
                    addOption("--playlist-items", selector.entry + 1)
                    videoOptions(height, isYouTube = false)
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

    private fun YoutubeDLRequest.subtitleOptions(subtitle: Subtitle) {
        addOption(if (subtitle.isAutomatic) "--write-auto-subs" else "--write-subs")
        addOption("--sub-langs", subtitle.language)
        // In the others, automatic lines roll: each one appears twice.
        addOption("--sub-format", "srt/vtt/best")
        addOption("--embed-subs")
    }

    private fun YoutubeDLRequest.videoOptions(height: Int?, isYouTube: Boolean) {
        addOption("-f", "bv*+ba/b")
        val limit = height?.let { "res:$it," }.orEmpty()
        // H.264 plays everywhere but stops at 1080p; above that an MP4 stream is the most compatible choice.
        val isCommon = height == null || height <= 1080
        val preference = if (isCommon) "vcodec:h264,acodec:aac" else "ext:mp4:m4a"
        val protocol = when {
            // yt-dlp would rather take HLS than a file in pieces, and above 1080p that means another codec.
            isYouTube -> ",proto:http_dash_segments"
            isCommon -> ""
            else -> ",proto:https"
        }
        addOption("-S", limit + preference + protocol)
        addOption("--merge-output-format", "mp4/mkv")
    }

    private suspend fun fetch(
        spec: DownloadSpec,
        workDir: File,
        onProgress: (Int?) -> Unit,
        convertsTo: String? = null,
        hasSubtitle: Boolean = false,
        options: YoutubeDLRequest.() -> Unit,
    ): File = retryDownloadWhenRefused(
        prepare = { attempt ->
            dropStaleResults(workDir, convertsTo)
            requireRoom(workDir)
            // Reading a YouTube page takes many seconds on a phone, so reuse what the preview already read once. yt-dlp
            // does not look up a refused address again by itself, so later attempts read the page.
            val maxAge = if (isYouTube(spec.sourceUrl)) YOUTUBE_MAX_AGE else METADATA_MAX_AGE
            val info = if (attempt == 0) cache.peek(spec.sourceUrl, maxAge) else null
            Source(info?.let { File(workDir, INFO_FILE).apply { writeText(it) } }, wasRefused = attempt > 0)
        },
    ) { (infoFile, wasRefused) ->
        val progress = StreamProgress(onProgress)
        val output = engine.run(spec.sourceUrl, progress::onLine, asksAllClients = wasRefused) {
            if (infoFile != null) addOption("--load-info-json", infoFile.absolutePath)
            continueIn(workDir)
            options()
        }
        // yt-dlp only mentions in passing that a language is not there.
        if (hasSubtitle && "[EmbedSubtitle] Embedding subtitles" !in output) {
            throw DownloadException(DownloadError.UNKNOWN, "The subtitle was not embedded")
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

    /** Without [infoFile], yt-dlp reads the link itself. */
    private data class Source(val infoFile: File?, val wasRefused: Boolean)

    private companion object {
        const val METADATA_MAX_AGE = 10 * 60_000L

        /** YouTube's addresses work for six hours. */
        const val YOUTUBE_MAX_AGE = 5 * 60 * 60_000L

        fun imageExtension(contentType: String?) = when (contentType?.substringBefore(';')?.trim()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heic", "image/heif" -> "heic"
            else -> "jpg"
        }
    }
}

/** yt-dlp would only notice a full disk halfway. */
internal fun requireRoom(workDir: File) {
    if (workDir.usableSpace < MIN_FREE_BYTES) throw DownloadException(DownloadError.STORAGE_FULL, "${workDir.usableSpace} bytes left")
}

private const val RESULT_FILE = "result.txt"
private const val INFO_FILE = "info.json"

/** The only form a YouTube link has here. Elsewhere "youtube.com" can be part of a user name. */
internal fun isYouTube(url: String) = url.startsWith("https://www.youtube.com/")

/** Makes yt-dlp continue what an interrupted attempt left in [workDir]. Afterwards [finishedFile] knows the result. */
internal fun YoutubeDLRequest.continueIn(workDir: File) {
    addOption("--concurrent-fragments", 4)
    // By default pieces that cannot be fetched are left out, and the next attempt takes the shorter stream for complete.
    addOption("--abort-on-unavailable-fragments")
    addOption("--no-mtime")
    // yt-dlp continues any unfinished file with the right name, so another format must never find it. Neither must the same
    // format in pieces, which yt-dlp would append to what it already has.
    addOption("-o", "${workDir.absolutePath}/%(format_id)s.%(protocol)s/media.%(ext)s")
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
    val formats by lazy {
        val info = File(workDir, INFO_FILE).takeIf(File::exists)?.readText()?.let(::parseObject)
        info.array("formats").associateBy { it.string("format_id") }
    }
    workDir.listFiles().orEmpty().forEach { folder ->
        val files = folder.listFiles().orEmpty()
        files.filter { it.nameWithoutExtension == "media.temp" }.forEach(File::delete)
        // yt-dlp may note a piece as saved before it is. After it was killed, only a new start is certain to have them all,
        // unless the pieces have a known size.
        val isInPieces = folder.name.substringAfterLast('.', "https").split('+').none { it == "https" || it == "http" }
        files.filter { it.extension == "part" && "-Frag" !in it.name }.forEach { part ->
            val stream = part.nameWithoutExtension
            val note = File(folder, "$stream.ytdl")
            if (!note.exists() && !isInPieces) return@forEach
            val format = formats[stream.removePrefix("media.f").takeIf { it != stream }?.substringBeforeLast('.') ?: folder.name.substringBeforeLast('.')]
            val pieces = keepWholePieces(part, note, format)
            if (pieces == null) {
                part.delete()
                note.delete()
            }
            files.filter { it.name.startsWith("$stream.part-Frag") && it !in pieces.orEmpty() }.forEach(File::delete)
        }
        val complete = files.filter { it.nameWithoutExtension == "media" }
        if (complete.size > 1) complete.filter { it.extension == convertsTo }.forEach(File::delete)
    }
}

private val RANGE = Regex("""[?&]range=(\d+)-(\d+)""")

/**
 * Cuts [part] off after its last whole piece and corrects the [note] about it. Returns the later pieces that are whole in
 * their own files, where they wait for a slower one before them. Null if [format] does not tell where its pieces end, or
 * if [part] and [note] disagree by more than the one piece that was being saved.
 */
private fun keepWholePieces(part: File, note: File, format: JsonElement?): Set<File>? {
    val noted = note.takeIf(File::exists)?.readText()?.let(::parseObject).obj("downloader").obj("current_fragment").int("index")
        ?: return null
    val pieces = format.array("fragments").map { piece ->
        val (first, last) = RANGE.find(piece.string("url").orEmpty())?.destructured ?: return null
        first.toLong()..last.toLong()
    }
    if (pieces.firstOrNull()?.first != 0L || pieces.zipWithNext().any { (one, next) -> next.first != one.last + 1 }) return null
    val joined = pieces.takeWhile { it.last < part.length() }
    if (joined.size - noted !in -1..1) return null
    RandomAccessFile(part, "rw").use { it.setLength(joined.lastOrNull()?.let { piece -> piece.last + 1 } ?: 0) }
    note.writeText("""{"downloader": {"current_fragment": {"index": ${joined.size}}}}""")
    // The range of the last piece ends behind the file.
    val size = format.long("filesize") ?: Long.MAX_VALUE
    return pieces.withIndex().drop(joined.size)
        .map { (index, piece) -> File("${part.path}-Frag${index + 1}") to minOf(piece.last + 1, size) - piece.first }
        .filter { (file, length) -> file.length() == length }
        .map { it.first }.toSet()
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
            // Subtitles come before the picture, and are too small to count.
            if (line.removeSuffix(" has already been downloaded").substringAfterLast('.') in SUBTITLE_FILES) return
            // The value that comes with this line still belongs to the previous stream.
            stream++
            return
        }
        if (progress < 0 || stream == 0) return
        val percent = if (stream == 1) progress * 0.9f else 90 + progress * 0.1f
        last = maxOf(last, percent.toInt().coerceAtMost(99))
        report(last)
    }

    private companion object {
        val SUBTITLE_FILES = setOf("srt", "vtt", "ttml", "ass", "json3", "srv1", "srv2", "srv3")
    }
}
