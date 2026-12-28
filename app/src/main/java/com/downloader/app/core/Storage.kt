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

    /** Whether [media] already sits where a file saved now would go. */
    suspend fun isInCurrentFolder(media: StoredMedia): Boolean

    /** Copies a file to the current folder, in or out of the gallery. The original stays. */
    suspend fun copy(media: StoredMedia, toGallery: Boolean): StoredMedia

    /**
     * Deleting a file that is already gone is not an error. Throws if the file is still there, or if it cannot be
     * reached to find out, such as after its folder was closed off.
     */
    suspend fun delete(media: StoredMedia)

    /** Also false for a file that is out of reach. */
    suspend fun exists(media: StoredMedia): Boolean

    /**
     * Whether the user deleted the file outside the app, or put it in the trash of the gallery. False while it is out
     * of reach, such as after its folder was closed off or its SD card was taken out: it may still be there.
     */
    suspend fun isGone(media: StoredMedia): Boolean
}
