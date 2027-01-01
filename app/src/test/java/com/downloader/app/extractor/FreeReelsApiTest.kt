package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.extractor.freereels.FreeReelsApi
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeReelsApiTest {
    private fun json(text: String) = parseObject(text)!!

    private fun episodes(vararg items: String) =
        FreeReelsApi.parseDrama(json("""{"data":{"info":{"id":"d1","name":"Judul","cover":"https://c","episode_list":[${items.joinToString()}]}}}"""))!!.episodes

    @Test
    fun `an episode needs both a clear unlock and an address`() {
        fun access(fields: String) = episodes("""{"id":"e","index":1,$fields}""").single().access
        val url = """"m3u8_url":"https://v""""
        assertEquals(EpisodeAccess.FREE, access(""""unlock":true,"episode_price":60,$url"""))
        assertEquals(EpisodeAccess.LOCKED, access(""""unlock":false,$url"""))
        assertEquals(EpisodeAccess.LOCKED, access(url))
        assertEquals(EpisodeAccess.LOCKED, access(""""unlock":true,"m3u8_url":"""""))
        assertEquals(EpisodeAccess.LOCKED, access(""""unlock":true,"m3u8_url":"http://v""""))
    }

    @Test
    fun `playlists with separate h264 sound come first`() {
        fun playlist(vararg fields: Pair<String, String>) =
            episodes("""{"id":"e","index":1,${fields.joinToString { (key, value) -> """"$key":"$value"""" }}}""").single().playlistUrl
        val h265 = "external_audio_h265_m3u8" to "https://h265"
        val plain = "m3u8_url" to "https://plain"
        assertEquals("https://h264", playlist(h265, plain, "external_audio_h264_m3u8" to "https://h264"))
        assertEquals("https://plain", playlist(h265, plain, "external_audio_h264_m3u8" to "http://h264"))
        assertEquals("https://h265", playlist(h265))
        assertNull(playlist("m3u8_url" to "file:///x"))
    }

    @Test
    fun `only indonesian subtitles count`() {
        fun subtitle(language: String) = episodes(
            """{"id":"e","index":1,"subtitle_list":[{"language":"en-US","subtitle":"https://en"},{"language":"$language","subtitle":"https://x"}]}""",
        ).single().subtitleUrl
        assertEquals("https://x", subtitle("id-ID"))
        assertNull(subtitle("ms-MY"))
    }

    @Test
    fun `episodes are ordered and an unknown drama is empty`() {
        assertEquals(listOf("a", "b"), episodes("""{"id":"b","index":2}""", """{"id":"a","index":1}""").map { it.id })
        assertNull(FreeReelsApi.parseDrama(json("""{"code":200,"data":{}}""")))
    }

    @Test
    fun `an indonesian dub is a sound track with that name`() {
        fun media(type: String, name: String) =
            FreeReelsApi.namesIndonesianDub("#EXTM3U\n#EXT-X-MEDIA:TYPE=$type,GROUP-ID=\"a\",NAME=\"$name\",URI=\"x.m3u8\"\n")
        assertTrue(media("AUDIO", "id-ID"))
        assertFalse(media("AUDIO", "en-US"))
        assertFalse(media("AUDIO", "stream_1"))
        assertFalse(media("SUBTITLES", "id-ID"))
        assertFalse(FreeReelsApi.namesIndonesianDub(""))
    }

    private class Request(val line: String, val headers: String, val body: String)

    /** Answers each request with what [answer] returns for its first line, and keeps the requests. */
    private suspend fun serve(answer: (line: String, count: Int) -> String, use: suspend (url: String, requests: List<Request>) -> Unit) {
        val requests = CopyOnWriteArrayList<Request>()
        ServerSocket(0).use { server ->
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val socket = try { server.accept() } catch (_: java.io.IOException) { break }
                    socket.use {
                        val input = it.getInputStream().bufferedReader()
                        val head = generateSequence(input::readLine).takeWhile(String::isNotEmpty).toList()
                        val length = head.firstOrNull { line -> line.startsWith("Content-Length:", true) }?.substringAfter(':')?.trim()?.toInt() ?: 0
                        val body = String(CharArray(length) { input.read().toChar() })
                        requests += Request(head.first(), head.drop(1).joinToString("\n"), body)
                        it.getOutputStream().apply { write(answer(head.first(), requests.size).toByteArray()); flush() }
                    }
                }
            }
            use("http://127.0.0.1:${server.localPort}", requests)
        }
    }

    private fun ok(body: String) = "HTTP/1.1 200 OK\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"

    private val session = ok("""{"code":200,"data":{"auth_key":"k","auth_secret":"s"}}""")
    private val drama = ok("""{"code":200,"data":{"info":{"id":"d1","name":"Judul","episode_list":[{"id":"e","index":1}]}}}""")

    private suspend fun errorOf(block: suspend () -> Unit): DownloadError? =
        try { block(); null } catch (e: DownloadException) { e.error }

    @Test
    fun `an expired session is renewed once`() = runTest {
        var infos = 0
        serve({ line, _ -> if ("login" in line) session else if (++infos == 1) ok("""{"code":401}""") else drama }) { url, requests ->
            assertEquals("Judul", FreeReelsApi(OkHttpClient(), "rahasia", url).drama("d1").title)
            assertEquals(2, requests.count { "login" in it.line })
        }
    }

    @Test
    fun `a session that keeps being refused is a temporary refusal`() = runTest {
        serve({ line, _ -> if ("login" in line) session else ok("""{"code":401}""") }) { url, _ ->
            assertEquals(DownloadError.RATE_LIMITED, errorOf { FreeReelsApi(OkHttpClient(), "rahasia", url).drama("d1") })
        }
    }

    @Test
    fun `the session is reused`() = runTest {
        serve({ line, _ -> if ("login" in line) session else drama }) { url, requests ->
            val api = FreeReelsApi(OkHttpClient(), "rahasia", url)
            repeat(3) { api.drama("d1") }
            assertEquals(1, requests.count { "login" in it.line })
            assertFalse("the key itself is never sent", requests.any { "rahasia" in it.line + it.headers + it.body })
        }
    }

    @Test
    fun `an unknown drama is not found`() = runTest {
        serve({ line, _ -> if ("login" in line) session else ok("""{"code":200,"data":{}}""") }) { url, _ ->
            assertEquals(DownloadError.NOT_FOUND, errorOf { FreeReelsApi(OkHttpClient(), "rahasia", url).drama("d1") })
        }
    }

    @Test
    fun `without a key nothing is requested`() = runTest {
        serve({ _, _ -> drama }) { url, requests ->
            val api = FreeReelsApi(OkHttpClient(), "", url)
            assertEquals(DownloadError.UNSUPPORTED_LINK, errorOf { api.drama("d1") })
            assertEquals(DownloadError.UNSUPPORTED_LINK, errorOf { api.seriesId("$url/l/abc") })
            assertEquals(0, requests.size)
        }
    }

    @Test
    fun `a short link is read without opening the page behind it`() = runTest {
        val target = "https://m.mydramawave.com/free-app/share/episode/fJ5eFWdxcR?share_user_id=1"
        serve({ _, _ -> "HTTP/1.1 302 Found\r\nLocation: $target\r\nContent-Length: 0\r\nConnection: close\r\n\r\n" }) { url, requests ->
            assertEquals("fJ5eFWdxcR", FreeReelsApi(OkHttpClient(), "rahasia", url).seriesId("$url/l/abc"))
            assertEquals(1, requests.size)
        }
    }

    @Test
    fun `a long link needs no request`() = runTest {
        val api = FreeReelsApi(OkHttpClient(), "key", "http://127.0.0.1:1")
        assertEquals("fJ5eFWdxcR", api.seriesId("https://m.mydramawave.com/free-app/share/episode/fJ5eFWdxcR"))
    }

    @Test
    fun `a playlist is fetched once and knows where it came from`() = runTest {
        val moved = "HTTP/1.1 302 Found\r\nLocation: /new/m\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        serve({ line, _ -> if ("/old" in line) moved else ok("#EXTM3U") }) { url, requests ->
            val playlist = FreeReelsApi(OkHttpClient(), "key").playlist("$url/old")
            assertEquals("#EXTM3U", playlist.text)
            assertEquals("$url/new/m", playlist.address.toString())
            assertEquals(2, requests.size)
        }
    }

    @Test
    fun `a playlist that is refused or unreachable keeps its meaning`() = runTest {
        serve({ _, _ -> "HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n" }) { url, requests ->
            assertEquals(DownloadError.RATE_LIMITED, errorOf { FreeReelsApi(OkHttpClient(), "key").playlist(url) })
            assertEquals(1, requests.size)
        }
        assertEquals(DownloadError.NO_INTERNET, errorOf { FreeReelsApi(OkHttpClient(), "key").playlist("http://127.0.0.1:1") })
    }
}
