package com.downloader.app.storage

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.link.sanitizeFileName
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException

/** Files the app reaches by path and hands out through its FileProvider. */
internal abstract class FileFolder(private val context: Context) : MediaPlace {
    private val authority = "${context.packageName}.files"

    /** The folder behind a name in file_paths.xml, or null if that name is not one of this place. */
    protected abstract fun rootNamed(pathName: String): File?

    protected fun uriOf(file: File): Uri = FileProvider.getUriForFile(context, authority, file)

    override fun openInputStream(uriString: String): InputStream {
        val file = resolveFile(uriString) ?: throw FileNotFoundException("Invalid file URI: $uriString")
        return FileInputStream(file)
    }

    /** False while Android hides the files of this place from the app, so that they look deleted. */
    protected open fun isReachable(): Boolean = true

    override fun delete(uriString: String) =
        deleteFile(resolveFile(uriString) ?: throw IOException("Cannot reach $uriString"), ::isReachable)

    override fun exists(uriString: String): Boolean = try {
        resolveFile(uriString)?.isFile == true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override fun isGone(uriString: String): Boolean {
        val file = resolveFile(uriString) ?: return false
        return !file.exists() && isReachable()
    }

    private fun resolveFile(uriString: String): File? {
        val uri = Uri.parse(uriString)
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != authority) return null
        val segments = uri.pathSegments
        if (segments.size < 2) return null
        val root = rootNamed(segments[0])?.canonicalFile ?: return null
        val target = segments.drop(1).fold(root, ::File).canonicalFile
        return target.takeIf { it.path.startsWith(root.path + File.separator) }
    }
}

internal fun deleteFile(file: File, isReachable: () -> Boolean) {
    if (file.delete()) return
    if (file.exists() || !isReachable()) throw IOException("Failed to delete ${file.name}")
}

internal class SavedFile(val file: File, val sizeBytes: Long)

/** Writes under a hidden name first, so neither the gallery nor another download ever sees half a file. */
internal suspend fun saveFile(root: File, meta: MediaMeta, writer: suspend (OutputStream) -> Long): SavedFile {
    val dir = subFolders(meta).fold(root, ::File)
    ensureDirectory(dir)
    val part = File(dir, PartNames.next())
    try {
        val sizeBytes = part.outputStream().use { writer(it) }
        val destination = reserveUniqueFile(dir, sanitizeFileName(meta.fileName), MediaMimeTypes.normalizeExtension(meta.extension))
        if (!part.renameTo(destination)) {
            destination.delete()
            throw IOException("Failed to move temporary file into ${destination.name}")
        }
        return SavedFile(destination, sizeBytes)
    } catch (e: Throwable) {
        part.delete()
        throw e
    }
}

internal fun ensureDirectory(dir: File) {
    if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
        throw IOException("Failed to create directory: ${dir.absolutePath}")
    }
}

/** Creates [dir] with the marker that keeps gallery apps out of it and everything below it. */
internal fun hideFromGallery(dir: File) {
    ensureDirectory(dir)
    val marker = File(dir, ".nomedia")
    if (marker.exists()) return
    try {
        marker.createNewFile()
    } catch (e: IOException) {
        if (!marker.exists()) throw e
    }
}

/** Creating the file claims its name in one step, so downloads that finish together never overwrite each other. */
private fun reserveUniqueFile(dir: File, baseName: String, extension: String): File =
    generateSequence(0) { it + 1 }
        .map { File(dir, formatFileName(baseName, extension, it)) }
        .first { it.createNewFile() }
