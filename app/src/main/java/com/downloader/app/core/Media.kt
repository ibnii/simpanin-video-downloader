package com.downloader.app.core

enum class Platform(val label: String) {
    YOUTUBE("YouTube"),
    TIKTOK("TikTok"),
    PINEDRAMA("PineDrama"),
    FREEREELS("FreeReels"),
    INSTAGRAM("Instagram"),
    WHATSAPP("WhatsApp"),
}

/** Whether its links lead to dramas that are kept together by title. */
val Platform.hasEpisodes: Boolean get() = this == Platform.PINEDRAMA || this == Platform.FREEREELS

/** Whether its videos come in more than one quality. A WhatsApp status is copied as it is. */
val Platform.hasQuality: Boolean get() = this != Platform.WHATSAPP

enum class MediaKind { VIDEO, IMAGE, AUDIO }

/** What a pasted link turned out to contain. */
sealed interface ResolvedMedia {
    val platform: Platform
    val sourceUrl: String
    val title: String
    val thumbnailUrl: String?

    /** One video (or its audio) with a choice of qualities. */
    data class Single(
        override val platform: Platform,
        override val sourceUrl: String,
        override val title: String,
        override val thumbnailUrl: String?,
        val author: String?,
        val durationSeconds: Int?,
        val options: List<QualityOption>,
        /** What can be put into the video file. Empty where the site has none. */
        val subtitles: List<SubtitleOption> = emptyList(),
    ) : ResolvedMedia

    /** A post with one or more photos and videos. */
    data class Gallery(
        override val platform: Platform,
        override val sourceUrl: String,
        override val title: String,
        override val thumbnailUrl: String?,
        val items: List<GalleryItem>,
    ) : ResolvedMedia

    /** A drama with many episodes. */
    data class Series(
        override val platform: Platform,
        override val sourceUrl: String,
        override val title: String,
        override val thumbnailUrl: String?,
        val collectionId: String,
        val episodes: List<Episode>,
        /** Null when the platform does not say whether there is an Indonesian dub. */
        val hasDub: Boolean? = null,
    ) : ResolvedMedia

    /** Many videos that each download on their own, all in one of the same [options]. */
    data class Playlist(
        override val platform: Platform,
        override val sourceUrl: String,
        override val title: String,
        override val thumbnailUrl: String?,
        val author: String?,
        val videos: List<PlaylistVideo>,
        /** Offered without looking at the videos. One without the chosen height downloads in the closest one. */
        val options: List<QualityOption>,
        /** Whether the list goes on after [videos]. */
        val isCut: Boolean = false,
    ) : ResolvedMedia
}

/** [selector] is opaque to the UI: the extractor that produced it knows how to read it. */
data class QualityOption(
    val selector: String,
    val label: String,
    val kind: MediaKind,
    val height: Int?,
    /** Estimate, or null when the site does not say. */
    val sizeBytes: Long? = null,
)

/** [selector] goes behind the one of a [QualityOption] and is just as opaque. */
data class SubtitleOption(
    val selector: String,
    /** The language, in Indonesian. */
    val label: String,
    /** Written or translated by a machine. */
    val isAutomatic: Boolean,
)

/** Whether a download with this [selector] uses the option, with or without subtitles. */
fun QualityOption.isIn(selector: String): Boolean = selector == this.selector || selector.startsWith("${this.selector}:")

/** [url] is the address of the video itself, as a pasted link to it would be kept. */
data class PlaylistVideo(
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int?,
    /** False for private, deleted and unfinished live videos. */
    val isAvailable: Boolean = true,
)

data class GalleryItem(val selector: String, val kind: MediaKind, val thumbnailUrl: String?)

data class Episode(
    val videoId: String,
    val number: Int,
    val access: EpisodeAccess,
    /** Whether there are Indonesian subtitles. */
    val hasSubtitle: Boolean = false,
) {
    val isDownloadable: Boolean get() = access != EpisodeAccess.LOCKED
}

enum class EpisodeAccess { FREE, LIMITED_FREE, PURCHASED, LOCKED }

/** The best quality that does not exceed [height], or the smallest one if all of them do. */
fun List<QualityOption>.preferred(height: Int): QualityOption? {
    val videos = filter { it.kind == MediaKind.VIDEO }
    return videos.filter { (it.height ?: 0) <= height }.maxByOrNull { it.height ?: 0 }
        ?: videos.minByOrNull { it.height ?: 0 }
        ?: firstOrNull()
}
