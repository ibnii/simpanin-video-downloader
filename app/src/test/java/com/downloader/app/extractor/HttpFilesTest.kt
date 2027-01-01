package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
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
import org.junit.Assert.assertFalse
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

    private val target get() = File(folder.root, "episode.mp4")

    /** Calls [continueDownloadTo] as often as [attempts] says, with the next of [paths] each time. Returns requests and errors. */
    private fun continuing(vararg answers: String, paths: List<String> = listOf("a"), attempts: Int = 2): Pair<List<String>, List<DownloadError?>> {
        val requests = CopyOnWriteArrayList<String>()
        ServerSocket(0).use { server ->
            thread(isDaemon = true) {
                for (answer in answers) server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader()
                    requests += generateSequence(input::readLine).takeWhile(String::isNotEmpty).joinToString("\n")
                    socket.getOutputStream().apply { write(answer.replace("\n", "\r\n").toByteArray()); flush() }
                }
            }
            val errors = List(attempts) { attempt ->
                val url = "http://127.0.0.1:${server.localPort}/${paths[attempt % paths.size]}"
                runBlocking { try { http.continueDownloadTo(target, url, "test", progress::add); null } catch (e: DownloadException) { e.error } }
            }
            return requests to errors
        }
    }

    private val progress = mutableListOf<Int?>()
    private val tag = "ETag: \"v1\""

    private fun half(vararg headers: String) =
        "HTTP/1.1 200 OK\nContent-Length: 10\nConnection: close\n${headers.joinToString("") { "$it\n" }}\nhalo"

    private fun rest(range: String = "4-9/10", tag: String = this.tag, body: String = " dunia") =
        "HTTP/1.1 206 Partial Content\nContent-Length: ${body.length}\nConnection: close\nContent-Range: bytes $range\n$tag\n\n$body"

    private val whole = "HTTP/1.1 200 OK\nContent-Length: 10\nConnection: close\nETag: \"v2\"\n\nberkas dua"

    @Test
    fun `a lost connection is continued`() {
        val (requests, errors) = continuing(half(tag), rest())
        assertEquals(listOf(DownloadError.NO_INTERNET, null), errors)
        assertFalse("Range:" in requests[0])
        assertTrue("Range: bytes=4-\nIf-Range: \"v1\"" in requests[1])
        assertEquals("halo dunia", target.readText())
        assertEquals(listOf<Int?>(40, 100), progress)
        assertEquals(listOf(target), folder.root.listFiles()!!.toList())
    }

    @Test
    fun `half a file never has the final name`() {
        assertEquals(listOf(DownloadError.NO_INTERNET), continuing(half(tag), attempts = 1).second)
        assertFalse(target.exists())
    }

    @Test
    fun `another address continues only with the same tag`() {
        assertTrue("Range:" in continuing(half(tag), rest(), paths = listOf("a", "b")).first[1])
        assertEquals("halo dunia", target.readText())
    }

    @Test
    fun `a date continues only the same address`() {
        val dates = arrayOf("Last-Modified: Fri, 01 Jan 2027 10:00:00 GMT", "Date: Fri, 01 Jan 2027 11:00:00 GMT")
        val (requests, _) = continuing(half(*dates), rest(tag = dates.joinToString("\n")), paths = listOf("a?sig=1", "a?sig=2"))
        assertTrue("If-Range: Fri, 01 Jan 2027 10:00:00 GMT" in requests[1])
        assertEquals("halo dunia", target.readText())
        assertFalse("Range:" in continuing(half(*dates), whole, paths = listOf("a", "b")).first[1])
        assertEquals("berkas dua", target.readText())
    }

    @Test
    fun `a file that changed starts over`() {
        val (requests, errors) = continuing(half(tag), whole)
        assertTrue("Range:" in requests[1])
        assertEquals(null, errors[1])
        assertEquals("berkas dua", target.readText())
    }

    @Test
    fun `an answer that does not fit is never joined`() {
        val refused = "HTTP/1.1 416 Range Not Satisfiable\nContent-Length: 0\nConnection: close\n\n"
        val unfit = listOf(
            rest(tag = "ETag: \"v2\""), rest(tag = "ETag: W/\"v1\""), rest(tag = "X: y"), rest("4-9/11"), rest("3-8/10"),
            rest("4-9/*"), rest("4-8/10", body = "duni"), refused,
        )
        for (answer in unfit) {
            val (requests, errors) = continuing(half(tag), answer, whole)
            assertEquals(answer, listOf(DownloadError.NO_INTERNET, null), errors)
            assertFalse(answer, "Range:" in requests[2])
            assertEquals(answer, "berkas dua", target.readText())
        }
    }

    @Test
    fun `without proof nothing is continued`() {
        val recent = arrayOf("Last-Modified: Fri, 01 Jan 2027 10:00:00 GMT", "Date: Fri, 01 Jan 2027 10:00:05 GMT")
        for (headers in listOf(arrayOf(), arrayOf("ETag: W/\"v1\""), recent)) {
            assertFalse("Range:" in continuing(half(*headers), whole).first[1])
            assertEquals("berkas dua", target.readText())
        }
    }

    @Test
    fun `a file without a name of its own yet is checked with its last byte`() {
        continuing(half(tag), attempts = 1)
        File("${target.path}.part").appendText(" dunia")
        val (requests, errors) = continuing(rest("9-9/10", body = "a"), attempts = 1)
        assertTrue("Range: bytes=9-" in requests[0])
        assertEquals(listOf<DownloadError?>(null), errors)
        assertEquals("halo dunia", target.readText())
    }

    @Test
    fun `a refusal keeps what is there`() {
        val refusal = "HTTP/1.1 403 Forbidden\nContent-Length: 0\nConnection: close\n\n"
        val (_, errors) = continuing(half(tag), refusal, rest(), attempts = 3)
        assertEquals(listOf(DownloadError.NO_INTERNET, DownloadError.RATE_LIMITED, null), errors)
        assertEquals("halo dunia", target.readText())
    }
}
