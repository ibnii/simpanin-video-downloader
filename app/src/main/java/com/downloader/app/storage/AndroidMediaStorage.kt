package com.downloader.app.storage

import android.content.Context
import android.net.Uri
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.FileNotFoundException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** [pickedTree] gives the folder the user picked for shared files, or null for Download/Simpanin. */
class AndroidMediaStorage(
    context: Context,
    private val pickedTree: suspend () -> String? = { null },
) : MediaStorage {
    private val appContext = context.applicationContext
    private val gallery = MediaStoreGallery(appContext)
    private val picked = PickedFolder(appContext)
    private val privateFiles = PrivateMediaFiles(appContext)

    override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean): StoredMedia =
        withContext(Dispatchers.IO) {
            try {
                if (!temp.isFile) {
                    throw FileNotFoundException("Temporary file not found: ${temp.absolutePath}")
                }
                val mimeType = MediaMimeTypes.fromExtension(meta.extension)
                val stored = writeToDestination(meta, mimeType, toGallery) { output ->
                    temp.inputStream().use { input -> copyCancellable(input, output) }
                }
                temp.delete()
                stored
            } catch (e: Throwable) {
                throw mapStorageError(e)
            }
        }

    override suspend fun move(media: StoredMedia, toGallery: Boolean): StoredMedia =
        withContext(Dispatchers.IO) {
            if (media.inGallery == toGallery) return@withContext media

            try {
                val copied = copy(media, toGallery)
                try {
                    placeOf(media).deleteStrictly(media.uri)
                } catch (e: Throwable) {
                    withContext(NonCancellable) {
                        deleteQuietly(copied)
                    }
                    throw e
                }
                copied
            } catch (e: Throwable) {
                throw mapStorageError(e)
            }
        }

    override suspend fun isInCurrentFolder(media: StoredMedia): Boolean = withContext(Dispatchers.IO) {
        if (!media.inGallery) return@withContext true
        val tree = usableTree()
        if (tree != null) picked.contains(tree, media.uri) else MediaStoreGallery.isInDownloads(media.uri)
    }

    override suspend fun copyToCurrentFolder(media: StoredMedia): StoredMedia = withContext(Dispatchers.IO) {
        try {
            copy(media, toGallery = true)
        } catch (e: Throwable) {
            throw mapStorageError(e)
        }
    }

    override suspend fun delete(media: StoredMedia): Unit = withContext(Dispatchers.IO) {
        placeOf(media).delete(media.uri)
    }

    override suspend fun exists(media: StoredMedia): Boolean = withContext(Dispatchers.IO) {
        try {
            placeOf(media).exists(media.uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun placeOf(media: StoredMedia): MediaPlace = when {
        !media.inGallery -> privateFiles
        PickedFolder.isDocument(Uri.parse(media.uri)) -> picked
        else -> gallery
    }

    /** A folder that was deleted in the meantime must not fail every download. */
    private suspend fun usableTree(): String? = pickedTree()?.takeIf(picked::isUsable)

    private suspend fun copy(media: StoredMedia, toGallery: Boolean): StoredMedia {
        val mimeType = media.mimeType.ifBlank { MediaMimeTypes.fromExtension(media.meta.extension) }
        return writeToDestination(media.meta, mimeType, toGallery) { output ->
            placeOf(media).openInputStream(media.uri).use { copyCancellable(it, output) }
        }
    }

    private suspend fun writeToDestination(
        meta: MediaMeta,
        mimeType: String,
        toGallery: Boolean,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        if (!toGallery) return privateFiles.write(meta, mimeType, writer)
        val tree = usableTree() ?: return gallery.write(meta, mimeType, writer)
        return picked.write(tree, meta, mimeType, writer)
    }

    private fun deleteQuietly(media: StoredMedia) {
        try {
            placeOf(media).delete(media.uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort rollback so original error is preserved.
        }
    }
}
