package com.downloader.app.ui.audio

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind

data class AudioTrack(
    /** That of the download, as text. */
    val id: String,
    val uri: String,
    val mimeType: String,
    val title: String,
    val platform: String,
    val artworkUrl: String?,
)

/** Every finished audio download in [records], in the same order. */
internal fun audioQueue(records: List<DownloadRecord>): List<AudioTrack> = records.mapNotNull { record ->
    val media = record.media?.takeIf { record.status == DownloadStatus.DONE && it.meta.kind == MediaKind.AUDIO }
        ?: return@mapNotNull null
    val spec = record.spec
    AudioTrack(
        record.id.toString(), media.uri, media.mimeType, spec.title.ifBlank { spec.fileName }, spec.platform.label, spec.thumbnailUrl,
    )
}

/**
 * The first item after [from] that is not known to be unplayable, or null if there is none. [next] gives the item that
 * follows another one, or [C.INDEX_UNSET] at the end. It may come back to [from].
 */
internal fun nextPlayable(from: Int, count: Int, next: (Int) -> Int, isUnplayable: (Int) -> Boolean): Int? {
    var index = from
    repeat(count) {
        index = next(index)
        if (index == C.INDEX_UNSET) return null
        if (!isUnplayable(index)) return index
    }
    return null
}

/**
 * Whether an error at [positionMs] comes from the next item: the player prepares that one while the last seconds of
 * the current one still play.
 */
internal fun isFromNextItem(positionMs: Long, durationMs: Long): Boolean =
    positionMs > 0 && durationMs > 0 && positionMs >= maxOf(durationMs / 2, durationMs - AHEAD_MS)

private const val AHEAD_MS = 3_000L

/** The address is there twice, because a session does not hand the one of the player back to the screen. */
internal fun AudioTrack.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(uri)
    .setRequestMetadata(
        MediaItem.RequestMetadata.Builder()
            .setMediaUri(uri.toUri())
            .setExtras(Bundle().apply { putString(MIME_TYPE, mimeType) })
            .build(),
    )
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(platform)
            .setArtworkUri(artworkUrl?.toUri())
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build(),
    )
    .build()

/**
 * This item with the address its file has in [tracks], or null if it did not move. Moving a download to another folder
 * deletes the file at the old address.
 */
internal fun MediaItem.movedTo(tracks: Map<String, AudioTrack>): MediaItem? {
    val track = tracks[mediaId] ?: return null
    val old = toTrack()
    return if (old.uri == track.uri) null else old.copy(uri = track.uri, mimeType = track.mimeType).toMediaItem()
}

/** The open item stays as it is, because changing it would interrupt the sound. [AudioSkipper] follows it if needed. */
internal fun Player.followMoves(tracks: Map<String, AudioTrack>) {
    for (index in 0 until mediaItemCount) {
        if (index != currentMediaItemIndex) getMediaItemAt(index).movedTo(tracks)?.let { replaceMediaItem(index, it) }
    }
}

internal fun MediaItem.toTrack() = AudioTrack(
    id = mediaId,
    uri = requestMetadata.mediaUri?.toString().orEmpty(),
    mimeType = requestMetadata.extras?.getString(MIME_TYPE) ?: "audio/*",
    title = mediaMetadata.title?.toString().orEmpty(),
    platform = mediaMetadata.artist?.toString().orEmpty(),
    artworkUrl = mediaMetadata.artworkUri?.toString(),
)

private const val MIME_TYPE = "mimeType"
