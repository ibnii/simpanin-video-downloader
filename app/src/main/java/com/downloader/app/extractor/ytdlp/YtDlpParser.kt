package com.downloader.app.extractor.ytdlp

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.GalleryItem
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SubtitleOption
import com.downloader.app.extractor.array
import com.downloader.app.extractor.bool
import com.downloader.app.extractor.int
import com.downloader.app.extractor.long
import com.downloader.app.extractor.obj
import com.downloader.app.extractor.string
import java.util.Locale
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Selectors written by [parseMedia] and read by [YtDlpExtractor.download]. */
internal sealed interface Selector {
    data class Video(val height: Int?, val subtitle: Subtitle? = null) : Selector
    data class Audio(val format: String) : Selector

    /** Zero-based entry of a post, and zero-based picture inside that entry (null: its best picture). */
    data class Image(val entry: Int, val picture: Int?) : Selector
    data class EntryVideo(val entry: Int) : Selector

    fun encode(): String = when (this) {
        is Video -> "video:${height ?: "best"}${subtitle?.let { ":${it.encode()}" }.orEmpty()}"
        is Audio -> "audio:$format"
        is Image -> "image:$entry:${picture ?: "best"}"
        is EntryVideo -> "entry:$entry"
    }

    companion object {
        fun decode(text: String): Selector {
            val parts = text.split(':')
            return when (parts[0]) {
                "video" -> Video(parts[1].toIntOrNull(), parts.getOrNull(3)?.let { Subtitle(it, isAutomatic = parts[2] == Subtitle.AUTOMATIC) })
                "audio" -> Audio(parts[1])
                "image" -> Image(parts[1].toInt(), parts[2].toIntOrNull())
                "entry" -> EntryVideo(parts[1].toInt())
                else -> error("Unknown selector $text")
            }
        }
    }
}

/** [language] is the name yt-dlp has for it, such as "id" or "en-orig". */
internal data class Subtitle(val language: String, val isAutomatic: Boolean) {
    fun encode() = "${if (isAutomatic) AUTOMATIC else WRITTEN}:$language"

    companion object {
        const val AUTOMATIC = "auto"
        const val WRITTEN = "sub"
    }
}

/** Null when there is nothing to download. Throws [DownloadException] for a YouTube link that is not a finished video. */
internal fun parseMedia(json: JsonObject, link: ParsedLink): ResolvedMedia? {
    if (link.platform == Platform.YOUTUBE) requireFinishedVideo(json)
    val isPost = json.string("_type") == "playlist"
    val entries = if (isPost) json.array("entries") else listOf(json)
    val title = listOfNotNull(json.string("description"), json.string("title"))
        .let { if (link.platform == Platform.INSTAGRAM) it else it.reversed() }
        .firstNotNullOfOrNull { text -> text.lineSequence().map(String::trim).firstOrNull(String::isNotEmpty) }
        ?.take(120) ?: link.platform.label

    if (!isPost && json.hasVideo()) {
        return ResolvedMedia.Single(
            platform = link.platform,
            sourceUrl = link.url,
            title = title,
            thumbnailUrl = json.thumbnails().lastOrNull(),
            author = json.string("uploader") ?: json.string("channel"),
            durationSeconds = json.int("duration"),
            options = qualityOptions(json),
            subtitles = if (link.platform == Platform.YOUTUBE) subtitleOptions(json) else emptyList(),
        )
    }

    val items = entries.flatMapIndexed { index, entry ->
        val pictures = entry.photoPictures()
        when {
            entry.hasVideo() -> listOf(
                GalleryItem(Selector.EntryVideo(index).encode(), MediaKind.VIDEO, entry.thumbnails().lastOrNull()),
            )
            pictures.isNotEmpty() -> pictures.mapIndexed { picture, url ->
                GalleryItem(Selector.Image(index, picture).encode(), MediaKind.IMAGE, url)
            }
            else -> entry.thumbnails().takeLast(1).map { url ->
                GalleryItem(Selector.Image(index, null).encode(), MediaKind.IMAGE, url)
            }
        }
    }
    if (items.isEmpty()) return null
    return ResolvedMedia.Gallery(link.platform, link.url, title, items.first().thumbnailUrl, items)
}

/** YouTube has no photo posts, so without a video its thumbnails are only the cover of something that failed. */
private fun requireFinishedVideo(json: JsonObject) {
    if (json.bool("is_live") == true || json.string("live_status") in setOf("is_live", "is_upcoming")) {
        throw DownloadException(DownloadError.LIVE_STREAM, "The broadcast is not over")
    }
    if (!json.hasVideo()) throw DownloadException(DownloadError.UNKNOWN, "YouTube offered no video format")
}

internal fun imageUrl(json: JsonObject, selector: Selector.Image): String? {
    val entry = if (json.string("_type") == "playlist") json.array("entries").getOrNull(selector.entry) else json
    return if (selector.picture == null) entry.thumbnails().lastOrNull() else entry.photoPictures().getOrNull(selector.picture)
}

private fun qualityOptions(json: JsonObject): List<QualityOption> {
    // The short side is what people call 1080p, also for vertical videos.
    val heights = json.array("formats").filter(JsonElement::isVideoFormat)
        .mapNotNull { format -> listOfNotNull(format.int("width"), format.int("height")).minOrNull() }
        .filter { it >= 144 }.distinct().sortedDescending()
    val videos = if (heights.isEmpty()) {
        listOf(QualityOption(Selector.Video(null).encode(), "Terbaik", MediaKind.VIDEO, null))
    } else {
        heights.map { QualityOption(Selector.Video(it).encode(), "${it}p", MediaKind.VIDEO, it, estimatedSize(json, it)) }
    }
    val hasAudio = json.array("formats").any { it.string("acodec") != "none" }
    return videos + if (!hasAudio) emptyList() else listOf(
        QualityOption(Selector.Audio("m4a").encode(), "Audio M4A", MediaKind.AUDIO, null, json.m4aSize()),
        QualityOption(Selector.Audio("mp3").encode(), "Audio MP3", MediaKind.AUDIO, null),
    )
}

/** Mirrors the format preference in YtDlpExtractor closely enough for an estimate. */
private fun estimatedSize(json: JsonObject, height: Int): Long? {
    val candidates = json.array("formats").filter { format ->
        format.isVideoFormat() && listOfNotNull(format.int("width"), format.int("height")).minOrNull() == height
    }
    val h264 = candidates.filter { height <= 1080 && it.string("vcodec").orEmpty().startsWith("avc") }
    val sized = h264.ifEmpty { candidates }.filter { it.size() != null }
    // Separate streams beat a ready-made file, which YouTube keeps at a lower quality.
    val video = sized.filter { it.string("acodec") == "none" }.ifEmpty { sized }.maxByOrNull { it.size()!! } ?: return null
    if (video.string("acodec") != "none") return video.size()
    return video.size()!! + (json.m4aSize() ?: 0L)
}

private fun JsonObject.m4aSize(): Long? = array("formats")
    .filter { !it.isVideoFormat() && it.string("ext") == "m4a" }
    .mapNotNull { it.size() }.maxOrNull()

private fun JsonElement.size(): Long? = (long("filesize") ?: long("filesize_approx"))?.takeIf { it > 0 }

private fun JsonElement.isVideoFormat(): Boolean = string("vcodec") != "none" && string("ext") != "mhtml"

private fun JsonElement.hasVideo(): Boolean = array("formats").any(JsonElement::isVideoFormat)

private fun JsonElement?.thumbnails(): List<String> = array("thumbnails").mapNotNull { it.string("url") }

/** Pictures of a TikTok photo post, marked by our tiktokphoto.py plugin. yt-dlp reorders thumbnails, so sort by id. */
private fun JsonElement?.photoPictures(): List<String> = array("thumbnails")
    .mapNotNull { item ->
        val number = item.string("id")?.removePrefix("photo-")?.takeIf { item.string("id")!!.startsWith("photo-") }?.toIntOrNull()
        val url = item.string("url")
        if (number == null || url == null) null else number to url
    }
    .sortedBy { it.first }.map { it.second }

/**
 * Every language somebody wrote, and the automatic subtitles in the language that is spoken. YouTube also lists its own
 * translations into more than a hundred languages, but answers every request for one with error 429. Indonesian comes
 * first, then what is spoken.
 */
private fun subtitleOptions(json: JsonObject): List<SubtitleOption> {
    fun languages(key: String) = json.obj(key)?.keys.orEmpty().filter { ':' !in it && it != "live_chat" }
    val written = languages("subtitles")
    val writtenNames = written.map(::languageName)
    val automatic = languages("automatic_captions").let { all ->
        all.filter { it.endsWith(ORIGINAL) }.ifEmpty { all.filter { it == json.string("language") } }
    }.filter { languageName(it) !in writtenNames }
    val (own, others) = written.sortedBy(::languageName).partition { languageName(it) == languageName(INDONESIAN) }
    return own.map { it to false }.plus(automatic.map { it to true }).plus(others.map { it to false })
        .map { (language, isAutomatic) -> SubtitleOption(Subtitle(language, isAutomatic).encode(), languageName(language), isAutomatic) }
}

private const val INDONESIAN = "id"
private const val ORIGINAL = "-orig"

private fun languageName(code: String): String {
    val indonesian = Locale.forLanguageTag(INDONESIAN)
    val name = Locale.forLanguageTag(code.removeSuffix(ORIGINAL)).getDisplayName(indonesian)
    return name.ifEmpty { code }.replaceFirstChar { it.titlecase(indonesian) }
}
