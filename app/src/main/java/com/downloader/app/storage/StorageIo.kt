package com.downloader.app.storage

import com.downloader.app.core.MediaMeta
import com.downloader.app.core.link.sanitizeFileName
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val COPY_BUFFER_BYTES = 64 * 1024

internal fun sanitizeFolder(folder: String?): String? {
    val raw = folder?.takeIf { it.isNotBlank() } ?: return null
    return sanitizeFileName(raw).takeIf { it.isNotBlank() }
}

/** Folders below the root: the platform, then the drama if there is one. */
internal fun subFolders(meta: MediaMeta): List<String> =
    listOfNotNull(sanitizeFileName(meta.platform.label), sanitizeFolder(meta.folder))

internal fun formatFileName(baseName: String, extension: String, suffix: Int = 0): String {
    val indexedBase = if (suffix > 0) "$baseName ($suffix)" else baseName
    return if (extension.isNotEmpty()) "$indexedBase.$extension" else indexedBase
}

/** Runs [block] on the I/O threads. A cancellation right after it finished would lose the result, so [discard] gets it. */
internal suspend fun <T : Any> ioOrDiscard(discard: (T) -> Unit, block: suspend () -> T): T {
    var result: T? = null
    try {
        return withContext(Dispatchers.IO) { block().also { result = it } }
    } catch (e: CancellationException) {
        result?.let { withContext(NonCancellable + Dispatchers.IO) { discard(it) } }
        throw e
    }
}

internal suspend fun copyCancellable(input: InputStream, output: OutputStream): Long {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    var totalBytes = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val read = input.read(buffer)
        if (read < 0) break
        output.write(buffer, 0, read)
        totalBytes += read
    }
    output.flush()
    return totalBytes
}
