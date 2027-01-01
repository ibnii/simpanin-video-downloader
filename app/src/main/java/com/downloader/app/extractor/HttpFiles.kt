package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) {
                continuation.resumeWithException(DownloadException(DownloadError.NO_INTERNET, e.message.orEmpty(), e))
            }
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }
    })
}

/** The whole body. A connection can still be lost here, after [await] has returned. */
internal suspend fun Response.text(): String = try {
    body.string()
} catch (e: IOException) {
    // Once cancelled, a failed read says nothing about the connection.
    currentCoroutineContext().ensureActive()
    throw DownloadException(DownloadError.NO_INTERNET, e.message.orEmpty(), e)
}

/** Reading blocks and does not notice a cancelled coroutine by itself, so a stalled server is cut off here. */
private suspend fun <T> Call.readCancellable(read: suspend CoroutineScope.(Response) -> T): T = coroutineScope {
    val response = await()
    var isDone = false
    val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            if (!isDone) this@readCancellable.cancel()
        }
    }
    response.use { read(it) }.also {
        isDone = true
        watcher.cancel()
    }
}

/** Streams [url] to a file named by [nameFor], which receives the response's content type. */
internal suspend fun OkHttpClient.downloadTo(
    url: String,
    userAgent: String,
    onProgress: (Int?) -> Unit,
    nameFor: (contentType: String?) -> File,
): File = withContext(Dispatchers.IO) {
    newCall(Request.Builder().url(url).header("User-Agent", userAgent).build()).readCancellable { response ->
        response.requireSuccess()
        nameFor(response.header("Content-Type")).also { save(response, it, onProgress = onProgress) }
    }
}

/**
 * Streams [url] to [target]. What arrives before the connection is lost stays next to [target], and the next call
 * continues it, even from another address if the server proves that it has the same file there. [target] itself appears
 * only when it is complete.
 */
internal suspend fun OkHttpClient.continueDownloadTo(
    target: File,
    url: String,
    userAgent: String,
    onProgress: (Int?) -> Unit,
): File = withContext(Dispatchers.IO) {
    val part = File("${target.path}.part")
    val note = File("${target.path}.part.json")

    /** False if the server has something else than what is [left]. */
    suspend fun fetch(left: PartialFile?): Boolean {
        val request = Request.Builder().url(url).header("User-Agent", userAgent)
            // The size of a compressed answer says nothing about the file.
            .header("Accept-Encoding", "identity")
        if (left != null) request.header("Range", "bytes=${left.length}-").header("If-Range", left.validator)
        return newCall(request.build()).readCancellable { response ->
            val isRest = left != null && left.isContinuedBy(response)
            if (left != null && !isRest && response.code in setOf(206, 416)) return@readCancellable false
            response.requireSuccess()
            save(response, part, kept = if (isRest) left.length else 0, onProgress) {
                if (!isRest) {
                    note.delete()
                    describe(response, url)?.let(note::writeText)
                }
            }
            true
        }
    }

    // Left by an attempt that ended before its file was put away.
    target.delete()
    if (!fetch(PartialFile.read(part, note, url))) fetch(null)
    note.delete()
    if (!part.renameTo(target)) throw IOException("Cannot rename $part")
    target
}

/** The first [length] bytes of a file of [size] bytes, which the server calls [validator]. */
private class PartialFile(val length: Long, val size: Long, val validator: String) {
    /** True only for exactly the missing bytes of the same file. */
    fun isContinuedBy(response: Response) = response.code == 206 &&
        response.validator() == validator &&
        response.header("Content-Range") == "bytes $length-${size - 1}/$size" &&
        response.body.contentLength() == size - length &&
        response.header("Content-Encoding") == null

    companion object {
        fun read(part: File, note: File, url: String): PartialFile? {
            val json = note.takeIf(File::exists)?.readText()?.let(::parseObject)
            val size = json.long("size") ?: return null
            val validator = json.string("validator") ?: return null
            // Two files can have the same date, so unlike a tag it proves nothing about another address.
            if (!validator.startsWith('"') && json.string("address") != addressOf(url)) return null
            // At least one byte is asked for again, because a server has no answer to a request for nothing.
            val length = minOf(part.length(), size - 1)
            return if (length > 0 && part.length() <= size) PartialFile(length, size, validator) else null
        }
    }
}

/** What [PartialFile] has to know later, or null if this file cannot be continued safely. */
private fun describe(response: Response, url: String): String? {
    val size = response.body.contentLength()
    val validator = response.validator()
    if (response.code != 200 || size <= 0 || validator == null || response.header("Content-Encoding") != null) return null
    return buildJsonObject {
        put("address", addressOf(url))
        put("validator", validator)
        put("size", size)
    }.toString()
}

/** Without the query, where a signature would be new every time. */
private fun addressOf(url: String) = url.substringBefore('?')

private val STRONG_TAG = Regex(""""[^"]+"""")

/** What changes with every byte of the file: a strong tag, or else a date that was not too recent when it was sent. */
private fun Response.validator(): String? {
    header("ETag")?.takeIf(STRONG_TAG::matches)?.let { return it }
    val changedAt = headers.getDate("Last-Modified") ?: return null
    val sentAt = headers.getDate("Date") ?: return null
    return header("Last-Modified")?.takeIf { sentAt.time - changedAt.time >= 60_000 }
}

private fun Response.requireSuccess() {
    if (!isSuccessful) throw DownloadException(errorForStatus(code), "HTTP $code")
}

/** Writes the body of [response] behind the first [kept] bytes of [target]. [onCut] runs when nothing else is left in it. */
private fun CoroutineScope.save(
    response: Response,
    target: File,
    kept: Long = 0,
    onProgress: (Int?) -> Unit,
    onCut: () -> Unit = {},
) {
    val length = response.body.contentLength()
    val size = kept + length
    // The finished file is copied to its final place, so both copies exist for a moment.
    val needed = length + size
    if (length > 0 && checkNotNull(target.parentFile).usableSpace + (target.length() - kept) < needed) {
        throw DownloadException(DownloadError.STORAGE_FULL, "Need $needed bytes")
    }
    var copied = 0L
    try {
        response.body.byteStream().use { input ->
            RandomAccessFile(target, "rw").use { output ->
                output.setLength(kept)
                output.seek(kept)
                onCut()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    onProgress(if (length > 0) ((kept + copied) * 100 / size).toInt() else null)
                }
            }
        }
    } catch (e: IOException) {
        // A cancelled call fails like a lost connection.
        ensureActive()
        val error = if (e.message.orEmpty().contains("ENOSPC")) DownloadError.STORAGE_FULL else DownloadError.NO_INTERNET
        throw DownloadException(error, e.message.orEmpty(), e)
    }
    if (copied == 0L || (length > 0 && copied != length)) {
        throw DownloadException(DownloadError.NO_INTERNET, "Received $copied of $length bytes")
    }
}

internal fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal fun errorForStatus(code: Int): DownloadError = when (code) {
    401 -> DownloadError.LOGIN_REQUIRED
    404, 410 -> DownloadError.NOT_FOUND
    403, 429, in 500..599 -> DownloadError.RATE_LIMITED
    451 -> DownloadError.REGION_BLOCKED
    else -> DownloadError.UNKNOWN
}
