package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HttpFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val http = OkHttpClient()

    /** Answers one request with [response] and then, if [isStalled], keeps the connection open without a word. */
    private fun <T> serve(response: String, isStalled: Boolean = false, use: (url: String) -> T): T =
        ServerSocket(0).use { server ->
            thread(isDaemon = true) {
                val socket = server.accept()
                val request = socket.getInputStream().bufferedReader()
                generateSequence { request.readLine() }.first(String::isEmpty)
                socket.getOutputStream().apply { write(response.replace("\n", "\r\n").toByteArray()); flush() }
                if (!isStalled) socket.close()
            }
            use("http://127.0.0.1:${server.localPort}/")
        }

    private suspend fun download(url: String, onProgress: (Int?) -> Unit = {}) =
        http.downloadTo(url, "test", onProgress) { File(folder.root, "file") }

    private fun errorOf(response: String) = serve(response) { url ->
        runBlocking { try { download(url); null } catch (e: DownloadException) { e.error } }
    }

    @Test
    fun `a complete file is saved with its progress`() = serve("HTTP/1.1 200 OK\nContent-Length: 4\n\nhalo") { url ->
        val progress = mutableListOf<Int?>()
        assertEquals("halo", runBlocking { download(url, progress::add) }.readText())
        assertEquals(100, progress.last())
    }

    @Test
    fun `half a file is a lost connection`() =
        assertEquals(DownloadError.NO_INTERNET, errorOf("HTTP/1.1 200 OK\nContent-Length: 10\n\nhalo"))

    @Test
    fun `refusals keep their meaning`() =
        assertEquals(DownloadError.NOT_FOUND, errorOf("HTTP/1.1 404 Not Found\nContent-Length: 0\n\n"))

    @Test
    fun `cancelling does not wait for a stalled server`() =
        serve("HTTP/1.1 200 OK\nContent-Length: 10\n\nhalo", isStalled = true) { url ->
            runBlocking {
                val started = CompletableDeferred<Unit>()
                var failure: Throwable? = null
                val job = launch(Dispatchers.IO) {
                    try {
                        download(url) { started.complete(Unit) }
                    } catch (e: DownloadException) {
                        failure = e
                    }
                }
                started.await()
                val time = measureTime { job.cancelAndJoin() }
                assertTrue("took $time", time < 3.seconds)
                assertEquals("a cancellation is not a failure", null, failure)
            }
        }
}
