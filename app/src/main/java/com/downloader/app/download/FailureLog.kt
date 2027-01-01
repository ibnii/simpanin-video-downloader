package com.downloader.app.download

import com.downloader.app.core.DownloadException
import java.io.File
import java.io.IOException

/**
 * Keeps what really went wrong with a failed download, for the report the user can copy. In files, because the database
 * only has room for the kind of error.
 */
class FailureLog(private val folder: File) {

    fun write(id: Long, error: Throwable) {
        try {
            folder.mkdirs()
            fileOf(id).writeText(describeFailure(error))
        } catch (_: IOException) {
            // Most likely a full disk, which is then also why the download failed.
        }
    }

    /** Null when nothing was kept, as for downloads that failed in an older version. */
    fun read(id: Long): String? = try {
        fileOf(id).takeIf(File::exists)?.readText()
    } catch (_: IOException) {
        null
    }

    fun keepOnly(ids: Set<Long>) {
        folder.listFiles().orEmpty().filter { it.nameWithoutExtension.toLongOrNull() !in ids }.forEach(File::delete)
    }

    private fun fileOf(id: Long) = File(folder, "$id.txt")
}

/** The stack only for errors nobody expected: the others already say what happened. */
internal fun describeFailure(error: Throwable): String {
    if (error !is DownloadException) return error.stackTraceToString().trim().take(MAX_LENGTH)
    // yt-dlp puts the error itself last, behind its warnings.
    val text = error.message.orEmpty().trim().takeLast(MAX_LENGTH)
    val earlier = error.suppressedExceptions.firstOrNull()?.message?.trim()?.takeLast(MAX_LENGTH) ?: return text
    return "$text\n\nPercobaan pertama:\n$earlier"
}

private const val MAX_LENGTH = 3_000
