package com.downloader.app.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.link.sanitizeFileName
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shared files in Download/Simpanin, which needs no permission. */
internal class MediaStoreGallery(context: Context) : MediaPlace {
    private val resolver: ContentResolver = context.contentResolver

    /** Android looks for a free name and takes it in two steps. */
    private val nameLock = Mutex()

    suspend fun write(
        meta: MediaMeta,
        mimeType: String,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        var created: Uri? = null
        try {
            // Two entries with one name share one path until the first file exists, and Android then merges them.
            val (uri, output) = nameLock.withLock {
                val entry = withFreeName(meta) { create(meta, mimeType, it) }
                created = entry
                entry to (resolver.openOutputStream(entry, "w") ?: throw IOException("Failed to open output stream for $entry"))
            }
            val sizeBytes = output.use { writer(it) }
            // Most versions of Android only look for a free name now.
            nameLock.withLock { withFreeName(meta) { publish(uri, it) } }
            return StoredMedia(
                uri = uri.toString(),
                inGallery = true,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                meta = meta,
            )
        } catch (e: Throwable) {
            created?.let { withContext(NonCancellable) { deleteQuietly(it) } }
            throw e
        }
    }

    private fun create(meta: MediaMeta, mimeType: String, freeName: String?): Uri {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, freeName ?: nameOf(meta))
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePathFor(meta))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return resolver.insert(collection, values)
            ?: throw IOException("Failed to create MediaStore entry for ${meta.platform.label}")
    }

    private fun publish(uri: Uri, freeName: String?) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
            freeName?.let { put(MediaStore.MediaColumns.DISPLAY_NAME, it) }
        }
        if (resolver.update(uri, values, null, null) == 0) throw IOException("Failed to publish MediaStore entry: $uri")
    }

    /**
     * Android numbers a taken name itself, but gives up after "(31)". Only then [save] gets a name with a higher
     * number, and null before that.
     */
    private inline fun <T> withFreeName(meta: MediaMeta, save: (String?) -> T): T {
        try {
            return save(null)
        } catch (e: IllegalStateException) {
            if (e.message?.contains("Failed to build unique file") != true) throw e
        }
        return save(freeNameFor(meta))
    }

    private fun freeNameFor(meta: MediaMeta): String {
        val baseName = sanitizeFileName(meta.fileName)
        val extension = MediaMimeTypes.normalizeExtension(meta.extension)
        @Suppress("DEPRECATION")
        val folder = File(Environment.getExternalStorageDirectory(), relativePathFor(meta))
        // The gallery does not list files from before the app was installed again, so the folder is asked as well.
        val number = freeNumber(baseName, extension, namesIn(relativePathFor(meta))) {
            File(folder, formatFileName(baseName, extension, it)).exists()
        }
        return formatFileName(baseName, extension, number)
    }

    /** Also the names of files that are still being written. */
    private fun namesIn(relativePath: String): List<String> {
        @Suppress("DEPRECATION")
        val collection = MediaStore.setIncludePending(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY))
        val columns = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        // LIKE ignores case, just like the phone's storage. Its wildcards can only add names, which does no harm.
        return resolver.query(collection, columns, "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("$relativePath/"), null)
            ?.use { cursor -> generateSequence { cursor.takeIf { it.moveToNext() } }.map { it.getString(0).orEmpty() }.toList() }
            .orEmpty()
    }

    override fun openInputStream(uriString: String): InputStream {
        val uri = parseContentUri(uriString)
            ?: throw FileNotFoundException("Invalid gallery URI: $uriString")
        return resolver.openInputStream(uri)
            ?: throw FileNotFoundException("Failed to open gallery URI: $uriString")
    }

    override fun delete(uriString: String) {
        val uri = parseContentUri(uriString) ?: throw IOException("Invalid gallery URI: $uriString")
        deleteQuietly(uri)
        // Android refuses to delete a missing file just like a foreign one, so only a look tells them apart.
        if (isListed(uri)) throw IOException("Failed to delete gallery entry: $uriString")
    }

    override fun exists(uriString: String): Boolean {
        val uri = parseContentUri(uriString) ?: return false
        return try {
            isListed(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    override fun isGone(uriString: String): Boolean {
        val uri = parseContentUri(uriString) ?: return false
        val hasTrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val column = if (hasTrash) MediaStore.MediaColumns.IS_TRASHED else MediaStore.MediaColumns._ID
        val isKept = resolver.query(uri, arrayOf(column), null, null, null)
            ?.use { it.moveToFirst() && !(hasTrash && it.getInt(0) == 1) }
            ?: return false
        return !isKept || isFileMissing(uri)
    }

    /** Android 10 keeps the entry of a file that a file manager deleted. */
    private fun isFileMissing(uri: Uri, isSecondLook: Boolean = false): Boolean = try {
        resolver.openFileDescriptor(uri, "r")?.close()
        false
    } catch (e: FileNotFoundException) {
        val message = e.message.orEmpty()
        when {
            // Also thrown for other reasons, such as too many open files. Android then names the error.
            "open failed: " in message -> "ENOENT" in message
            // Or because the gallery itself just stopped, which a second look starts again.
            else -> isSecondLook || isFileMissing(uri, isSecondLook = true)
        }
    }

    private fun isListed(uri: Uri): Boolean =
        resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.moveToFirst() }
            ?: throw IOException("The gallery does not answer")

    private fun deleteQuietly(uri: Uri) {
        try {
            resolver.delete(uri, null, null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: FileNotFoundException) {
            // Already removed.
        } catch (_: IllegalArgumentException) {
            // Unknown or already deleted MediaStore row.
        } catch (_: SecurityException) {
            // Already deleted, or no longer ours.
        }
    }

    private fun parseContentUri(uriString: String): Uri? {
        val uri = Uri.parse(uriString)
        return uri.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
    }

    private fun nameOf(meta: MediaMeta): String =
        formatFileName(sanitizeFileName(meta.fileName), MediaMimeTypes.normalizeExtension(meta.extension))

    private fun relativePathFor(meta: MediaMeta): String =
        (listOf(Environment.DIRECTORY_DOWNLOADS, "Simpanin") + subFolders(meta)).joinToString("/")

    companion object {
        /** Until version 1.3.0 files went to Movies, Pictures and Music instead. */
        fun isInDownloads(uriString: String) = Uri.parse(uriString).pathSegments.contains("downloads")
    }
}
