package com.downloader.app.storage

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.downloader.app.core.HOME_FOLDER
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.FileNotFoundException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [folder] gives [AppSettings.downloadFolder][com.downloader.app.core.AppSettings.downloadFolder]. */
class AndroidMediaStorage(
    context: Context,
    private val folder: suspend () -> String? = { null },
) : MediaStorage {
    private val appContext = context.applicationContext
    private val gallery = MediaStoreGallery(appContext)
    private val picked = PickedFolder(appContext)
    private val home = HomeFolder(appContext)
    private val privateFiles = PrivateMediaFiles(appContext)

    override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean): StoredMedia =
        ioOrDiscard(::deleteQuietly) {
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

    override suspend fun isInCurrentFolder(media: StoredMedia): Boolean = withContext(Dispatchers.IO) {
        // Without the home folder, files outside the gallery have no better place than where they are.
        if (!media.inGallery) return@withContext placeOf(media) == home || !HomeFolder.isInUse(folder())
        val folder = usableFolder()
        if (folder != null) {
            folderIdOf(media)?.equals(folderId(folder), ignoreCase = true) == true
        } else {
            placeOf(media) == gallery && MediaStoreGallery.isInDownloads(media.uri)
        }
    }

    override suspend fun copy(media: StoredMedia, toGallery: Boolean): StoredMedia = ioOrDiscard(::deleteQuietly) {
        try {
            val mimeType = media.mimeType.ifBlank { MediaMimeTypes.fromExtension(media.meta.extension) }
            writeToDestination(media.meta, mimeType, toGallery) { output ->
                placeOf(media).openInputStream(media.uri).use { copyCancellable(it, output) }
            }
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

    override suspend fun isGone(media: StoredMedia): Boolean = withContext(Dispatchers.IO) {
        try {
            placeOf(media).isGone(media.uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /** Deletes the unfinished files of a process that was killed while saving. Files being saved now are left alone. */
    suspend fun deleteLeftovers(): Unit = withContext(Dispatchers.IO) {
        cleanUpEach(listOf(home, privateFiles, picked)) { it.deleteLeftovers() }
    }

    private fun placeOf(media: StoredMedia): MediaPlace {
        val uri = Uri.parse(media.uri)
        return when {
            PickedFolder.isDocument(uri) -> picked
            uri.authority == MediaStore.AUTHORITY -> gallery
            HomeFolder.isHomeFile(uri) -> home
            else -> privateFiles
        }
    }

    /** The user can pick by hand the same Simpanin folder the app creates, so both compare by the same id. */
    private fun folderIdOf(media: StoredMedia): String? = when (placeOf(media)) {
        picked -> PickedFolder.folderId(media.uri)
        home -> HomeFolder.DOCUMENT_ID
        else -> null
    }

    private fun folderId(folder: String) = if (folder == HOME_FOLDER) HomeFolder.DOCUMENT_ID else PickedFolder.folderId(folder)

    /** A folder that was deleted or closed off in the meantime must not fail every download. */
    private suspend fun usableFolder(): String? =
        folder()?.takeIf { if (it == HOME_FOLDER) HomeFolder.hasAccess() else picked.isUsable(it) }

    private fun deleteQuietly(media: StoredMedia) {
        try {
            placeOf(media).delete(media.uri)
        } catch (e: Exception) {
            Log.w("AndroidMediaStorage", "Left behind: ${media.uri}", e)
        }
    }

    private suspend fun writeToDestination(
        meta: MediaMeta,
        mimeType: String,
        toGallery: Boolean,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        val folder = usableFolder()
        return when {
            folder == HOME_FOLDER -> home.write(meta, mimeType, toGallery, writer)
            !toGallery -> privateFiles.write(meta, mimeType, writer)
            folder == null -> gallery.write(meta, mimeType, writer)
            else -> picked.write(folder, meta, mimeType, writer)
        }
    }
}
