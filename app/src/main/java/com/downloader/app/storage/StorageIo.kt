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

/** Android numbers a taken name itself, but some versions give up after this many names. */
private const val FIRST_OWN_NUMBER = 32

/** The number for a name that Android refused to number. [names] are those already in the folder, [isTaken] finds others. */
internal fun freeNumber(
    baseName: String,
    extension: String,
    names: Iterable<String>,
    isTaken: (Int) -> Boolean = { false },
): Int {
    val start = "$baseName ("
    val end = formatFileName(")", extension)
    val taken = names
        .filter { it.startsWith(start, ignoreCase = true) && it.indexOf(end, start.length, ignoreCase = true) >= 0 }
        .mapNotNull { it.substring(start.length).substringBefore(')').toIntOrNull() }
        .toSet()
    return generateSequence(FIRST_OWN_NUMBER) { it + 1 }.first { it !in taken && !isTaken(it) }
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
