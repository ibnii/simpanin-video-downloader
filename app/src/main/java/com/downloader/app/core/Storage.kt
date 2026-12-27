package com.downloader.app.core

import java.io.File

data class MediaMeta(
    val platform: Platform,
    val kind: MediaKind,
    /** Sub-folder such as a drama title, or null. Not sanitized. */
    val folder: String?,
    /** File name without extension. Not sanitized. */
    val fileName: String,
    /** Lower case, without the dot. */
    val extension: String,
)

/** [uri] is a content:// URI: MediaStore, the picked folder, or the app's FileProvider. [inGallery] is false for files kept out of the gallery. */
data class StoredMedia(
    val uri: String,
    val inGallery: Boolean,
    val sizeBytes: Long,
    val mimeType: String,
    val meta: MediaMeta,
)

interface MediaStorage {
    /** Publishes a finished file and deletes [temp]. On failure nothing partial is left behind and [temp] stays. */
    suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean): StoredMedia

    /** Moves a file in or out of the gallery. Returns [media] unchanged if it is already there. */
    suspend fun move(media: StoredMedia, toGallery: Boolean): StoredMedia

    /** Whether [media] already sits where a file saved now would go. */
    suspend fun isInCurrentFolder(media: StoredMedia): Boolean

    /** Copies a file to the current folder, in or out of the gallery as before. The original stays. */
    suspend fun copyToCurrentFolder(media: StoredMedia): StoredMedia

    /** Deleting a file that is already gone is not an error. */
    suspend fun delete(media: StoredMedia)
    suspend fun exists(media: StoredMedia): Boolean
}
