package com.downloader.app.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Ends the selector of an episode that should be saved without its subtitles. */
const val NO_SUBTITLES = ":nosub"

/** Turns what the user picked into downloads. File names are cleaned later by the storage layer. */
object DownloadSpecs {
    fun single(media: ResolvedMedia.Single, option: QualityOption, toGallery: Boolean, subtitle: SubtitleOption? = null) =
        spec(media, option.selector + subtitle?.takeIf { option.kind == MediaKind.VIDEO }?.let { ":${it.selector}" }.orEmpty(), option.kind, media.title, folder = null, media.title, media.thumbnailUrl, toGallery)

    fun playlist(
        media: ResolvedMedia.Playlist,
        videos: List<PlaylistVideo>,
        option: QualityOption,
        toGallery: Boolean,
    ): List<DownloadSpec> = videos.filter(PlaylistVideo::isAvailable).map { video ->
        DownloadSpec(
            media.platform, video.url, option.selector, option.kind, video.title,
            folder = null, fileName = video.title, video.thumbnailUrl, toGallery,
        )
    }

    fun gallery(media: ResolvedMedia.Gallery, items: List<GalleryItem>, toGallery: Boolean): List<DownloadSpec> =
        items.map { item ->
            val name = if (media.items.size == 1) media.title else numbered(media.title, media.items.indexOf(item) + 1, 2)
            spec(media, item.selector, item.kind, name, folder = null, name, item.thumbnailUrl, toGallery)
        }

    fun series(
        media: ResolvedMedia.Series,
        episodes: List<Episode>,
        toGallery: Boolean,
        withSubtitles: Boolean = true,
    ): List<DownloadSpec> =
        episodes.filter(Episode::isDownloadable).map { episode ->
            spec(
                media, "${media.collectionId}:${episode.videoId}${if (withSubtitles) "" else NO_SUBTITLES}", MediaKind.VIDEO,
                title = "${media.title} - Episode ${episode.number}",
                folder = media.title,
                fileName = "${media.title.take(MAX_TITLE)} - E${episode.number.toString().padStart(3, '0')}",
                media.thumbnailUrl, toGallery,
            )
        }

    /** All statuses of one kind would read the same without the time. */
    fun statusTitle(item: StatusItem, zone: ZoneId = ZoneId.systemDefault()): String {
        val kind = if (item.kind == MediaKind.VIDEO) "Status video" else "Status foto"
        if (item.modifiedAt <= 0) return kind
        return "$kind · ${Instant.ofEpochMilli(item.modifiedAt).atZone(zone).format(STATUS_TIME)}"
    }

    fun status(item: StatusItem, toGallery: Boolean) = DownloadSpec(
        platform = Platform.WHATSAPP,
        sourceUrl = item.uri,
        selector = item.name,
        kind = item.kind,
        title = statusTitle(item),
        folder = null,
        fileName = item.name.substringBeforeLast('.'),
        thumbnailUrl = null,
        toGallery = toGallery,
    )

    private fun spec(
        media: ResolvedMedia, selector: String, kind: MediaKind, title: String,
        folder: String?, fileName: String, thumbnailUrl: String?, toGallery: Boolean,
    ) = DownloadSpec(media.platform, media.sourceUrl, selector, kind, title, folder, fileName, thumbnailUrl, toGallery)

    // The number goes last, so the title is shortened here instead of losing the number to a length limit.
    private fun numbered(title: String, number: Int, digits: Int) =
        "${title.take(MAX_TITLE)} - ${number.toString().padStart(digits, '0')}"

    private const val MAX_TITLE = 60
    private val STATUS_TIME = DateTimeFormatter.ofPattern("d MMM HH.mm", Locale.forLanguageTag("id"))
}
