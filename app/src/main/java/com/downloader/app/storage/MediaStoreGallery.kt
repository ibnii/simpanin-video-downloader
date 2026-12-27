package com.downloader.app.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.link.sanitizeFileName
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Shared files in Download/Simpanin, which needs no permission. */
internal class MediaStoreGallery(context: Context) : MediaPlace {
    private val resolver: ContentResolver = context.contentResolver

    suspend fun write(
        meta: MediaMeta,
        mimeType: String,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val cleanBase = sanitizeFileName(meta.fileName)
        val cleanExt = MediaMimeTypes.normalizeExtension(meta.extension)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, formatFileName(cleanBase, cleanExt))
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePathFor(meta))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values)
            ?: throw IOException("Failed to create MediaStore entry for ${meta.platform.label}")

        var published = false
        try {
            val sizeBytes = resolver.openOutputStream(uri, "w")?.use { output ->
                writer(output)
            } ?: throw IOException("Failed to open output stream for $uri")

            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            val updated = resolver.update(uri, publishValues, null, null)
            if (updated == 0) {
                throw IOException("Failed to publish MediaStore entry: $uri")
            }
            published = true

            return StoredMedia(
                uri = uri.toString(),
                inGallery = true,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                meta = meta,
            )
        } catch (e: Throwable) {
            if (!published) {
                withContext(NonCancellable) {
                    deleteQuietly(uri)
                }
            }
            throw e
        }
    }

    override fun openInputStream(uriString: String): InputStream {
        val uri = parseContentUri(uriString)
            ?: throw FileNotFoundException("Invalid gallery URI: $uriString")
        return resolver.openInputStream(uri)
            ?: throw FileNotFoundException("Failed to open gallery URI: $uriString")
    }

    override fun delete(uriString: String) {
        val uri = parseContentUri(uriString) ?: return
        deleteQuietly(uri)
    }

    override fun deleteStrictly(uriString: String) {
        val uri = parseContentUri(uriString)
            ?: throw IOException("Invalid gallery URI: $uriString")
        val deleted = resolver.delete(uri, null, null)
        if (deleted == 0 && exists(uriString)) {
            throw IOException("Failed to delete gallery entry: $uriString")
        }
    }

    override fun exists(uriString: String): Boolean {
        val uri = parseContentUri(uriString) ?: return false
        return try {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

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
            // Saved before a reinstall: Android no longer treats the file as ours.
        }
    }

    private fun parseContentUri(uriString: String): Uri? {
        val uri = Uri.parse(uriString)
        return uri.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
    }

    private fun relativePathFor(meta: MediaMeta): String =
        (listOf(Environment.DIRECTORY_DOWNLOADS, "Simpanin") + subFolders(meta)).joinToString("/")

    companion object {
        /** Until version 1.3.0 files went to Movies, Pictures and Music instead. */
        fun isInDownloads(uriString: String) = Uri.parse(uriString).pathSegments.contains("downloads")
    }
}
