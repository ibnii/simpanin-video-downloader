package com.downloader.app.storage

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.link.sanitizeFileName
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException

internal class PrivateMediaFiles(private val context: Context) {
    private val authority = "${context.packageName}.files"

    suspend fun write(
        meta: MediaMeta,
        mimeType: String,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        val mediaRoot = activeMediaRoot()
        ensureDirectory(mediaRoot)
        ensureNoMedia(mediaRoot)

        val targetDir = targetDirectory(mediaRoot, meta)
        ensureDirectory(targetDir)

        val cleanBase = sanitizeFileName(meta.fileName)
        val cleanExt = MediaMimeTypes.normalizeExtension(meta.extension)
        // Reserve the final name atomically so concurrent saves never overwrite each other.
        val destination = reserveUniqueFile(targetDir, cleanBase, cleanExt)
        val tempPart = File(targetDir, ".${destination.name}.${UUID.randomUUID()}.part")

        try {
            val sizeBytes = tempPart.outputStream().use { output ->
                writer(output)
            }
            if (!tempPart.renameTo(destination)) {
                throw IOException("Failed to move temporary file into ${destination.name}")
            }
            val uri = FileProvider.getUriForFile(context, authority, destination)
            return StoredMedia(
                uri = uri.toString(),
                inGallery = false,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                meta = meta,
            )
        } catch (e: Throwable) {
            tempPart.delete()
            destination.delete()
            throw e
        }
    }

    fun openInputStream(uriString: String): InputStream {
        val file = resolveFile(uriString)
            ?: throw FileNotFoundException("Invalid private media URI: $uriString")
        return FileInputStream(file)
    }

    fun delete(uriString: String) {
        val file = try {
            resolveFile(uriString)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return

        if (file.exists()) {
            file.delete()
        }
    }

    fun deleteStrictly(uriString: String) {
        val file = resolveFile(uriString)
            ?: throw IOException("Invalid private media URI: $uriString")
        if (file.exists() && !file.delete()) {
            throw IOException("Failed to delete private media: ${file.name}")
        }
    }

    fun exists(uriString: String): Boolean = try {
        resolveFile(uriString)?.isFile == true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private fun activeMediaRoot(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, MEDIA_DIR_NAME)
    }

    private fun targetDirectory(mediaRoot: File, meta: MediaMeta): File {
        val platformDir = File(mediaRoot, sanitizeFileName(meta.platform.label))
        val cleanFolder = sanitizeFolder(meta.folder)
        return if (cleanFolder != null) File(platformDir, cleanFolder) else platformDir
    }

    private fun ensureDirectory(dir: File) {
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("Failed to create directory: ${dir.absolutePath}")
        }
    }

    private fun ensureNoMedia(mediaRoot: File) {
        val marker = File(mediaRoot, NO_MEDIA_FILE_NAME)
        if (!marker.exists()) {
            try {
                marker.createNewFile()
            } catch (e: IOException) {
                if (!marker.exists()) throw e
            }
        }
    }

    private fun reserveUniqueFile(dir: File, baseName: String, extension: String): File {
        var suffix = 0
        while (true) {
            val candidate = File(dir, formatFileName(baseName, extension, suffix))
            if (candidate.createNewFile()) {
                return candidate
            }
            suffix++
        }
    }

    private fun resolveFile(uriString: String): File? {
        val uri = Uri.parse(uriString)
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != authority) {
            return null
        }
        val segments = uri.pathSegments
        if (segments.size < 2) return null

        val rootBase = when (segments[0]) {
            EXTERNAL_PATH_NAME -> context.getExternalFilesDir(null)
            INTERNAL_PATH_NAME -> context.filesDir
            else -> null
        } ?: return null

        val mediaRoot = File(rootBase, MEDIA_DIR_NAME).canonicalFile
        var target = mediaRoot
        for (index in 1 until segments.size) {
            target = File(target, segments[index])
        }
        val canonicalTarget = target.canonicalFile
        val rootPrefix = mediaRoot.path + File.separator
        return canonicalTarget.takeIf { it.path.startsWith(rootPrefix) }
    }

    private companion object {
        const val MEDIA_DIR_NAME = "media"
        const val NO_MEDIA_FILE_NAME = ".nomedia"
        const val EXTERNAL_PATH_NAME = "external_media"
        const val INTERNAL_PATH_NAME = "internal_media"
    }
}
