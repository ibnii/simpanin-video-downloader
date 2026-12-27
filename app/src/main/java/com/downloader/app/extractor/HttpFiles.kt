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
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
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
        if (!response.isSuccessful) throw DownloadException(errorForStatus(response.code), "HTTP ${response.code}")
        val target = nameFor(response.header("Content-Type"))
        val length = response.body.contentLength()
        // The finished file is copied to its final place, so both copies exist for a moment.
        if (length > 0 && checkNotNull(target.parentFile).usableSpace < length * 2) {
            throw DownloadException(DownloadError.STORAGE_FULL, "Need ${length * 2} bytes")
        }
        var copied = 0L
        try {
            response.body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        onProgress(if (length > 0) (copied * 100 / length).toInt() else null)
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
        target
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
