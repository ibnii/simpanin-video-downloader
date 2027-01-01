package com.downloader.app.extractor.ytdlp

import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.PlaylistVideo
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.array
import com.downloader.app.extractor.int
import com.downloader.app.extractor.string
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The most videos read from one list. */
internal const val MAX_PLAYLIST = 200

private const val PLAYLIST_ADDRESS = "https://www.youtube.com/playlist?list="
private val HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360)
private val UNFINISHED = setOf("is_live", "is_upcoming")
private val RESTRICTED = setOf("private", "premium_only", "subscriber_only", "needs_auth")

/** Whether [url], as written by the link parser, leads to a list instead of one video. */
internal fun isPlaylist(url: String): Boolean = url.startsWith(PLAYLIST_ADDRESS)

/** Reads the flat list, which names the videos without opening them. Null when it has none. */
internal fun parsePlaylist(json: JsonObject, link: ParsedLink): ResolvedMedia.Playlist? {
    val entries = json.array("entries")
    val videos = entries.mapNotNull(::playlistVideo).distinctBy(PlaylistVideo::url)
    if (videos.isEmpty()) return null
    return ResolvedMedia.Playlist(
        platform = link.platform,
        sourceUrl = link.url,
        title = json.string("title")?.trim() ?: "Playlist ${link.platform.label}",
        thumbnailUrl = json.largestThumbnail() ?: videos.firstNotNullOfOrNull(PlaylistVideo::thumbnailUrl),
        author = json.string("uploader") ?: json.string("channel"),
        videos = videos,
        options = playlistOptions(),
        isCut = json.int("playlist_count")?.let { it > MAX_PLAYLIST } ?: (entries.size >= MAX_PLAYLIST),
    )
}

private fun playlistVideo(entry: JsonElement): PlaylistVideo? {
    val id = entry.string("id") ?: return null
    val title = entry.string("title")?.trim()
    val missingTitle = when (title) {
        null -> "Video tidak tersedia"
        "[Private video]" -> "Video privat"
        "[Deleted video]" -> "Video dihapus"
        else -> null
    }
    return PlaylistVideo(
        // Not the address of the entry: Shorts have another one there, and finished downloads are found by this one.
        url = "https://www.youtube.com/watch?v=$id",
        title = missingTitle ?: title.orEmpty(),
        thumbnailUrl = entry.largestThumbnail(),
        durationSeconds = entry.int("duration"),
        isAvailable = missingTitle == null &&
            entry.string("live_status") !in UNFINISHED &&
            entry.string("availability") !in RESTRICTED,
    )
}

private fun playlistOptions(): List<QualityOption> =
    HEIGHTS.map { QualityOption(Selector.Video(it).encode(), "${it}p", MediaKind.VIDEO, it) } + listOf(
        QualityOption(Selector.Audio("m4a").encode(), "Audio M4A", MediaKind.AUDIO, null),
        QualityOption(Selector.Audio("mp3").encode(), "Audio MP3", MediaKind.AUDIO, null),
    )

/** yt-dlp sorts them from small to large. */
private fun JsonElement.largestThumbnail(): String? = array("thumbnails").mapNotNull { it.string("url") }.lastOrNull()
