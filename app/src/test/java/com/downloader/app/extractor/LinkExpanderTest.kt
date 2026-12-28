package com.downloader.app.extractor

import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.link.parseLink
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class LinkExpanderTest {
    private val requests = CopyOnWriteArrayList<String>()

    /** Every request ends at [target], as if redirects had been followed. Without one there is no connection. */
    private suspend fun expand(link: String, target: String?): ParsedLink {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request().url.toString()
            val page = chain.request().newBuilder().url(target ?: throw IOException("offline")).build()
            Response.Builder().request(page).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("".toResponseBody()).build()
        }.build()
        return LinkExpander(http).expand(parseLink(link)!!)
    }

    private val shortLink = "https://vt.tiktok.com/ZSabc123/"

    @Test
    fun `a short tiktok link becomes its video`() = runTest {
        assertEquals(
            ParsedLink("https://www.tiktok.com/@nama/video/7500000000000000001", Platform.TIKTOK),
            expand(shortLink, "https://www.tiktok.com/@nama/video/7500000000000000001?_r=1"),
        )
        assertEquals(listOf(shortLink), requests)
    }

    @Test
    fun `a short tiktok link can lead to a drama`() = runTest {
        val drama = "https://www.tiktok.com/shortdrama/judul-7500000000000000001"
        assertEquals(ParsedLink(drama, Platform.PINEDRAMA), expand(shortLink, drama))
    }

    @Test
    fun `an instagram share link becomes its post`() = runTest {
        assertEquals(
            ParsedLink("https://www.instagram.com/reel/Cabc123/", Platform.INSTAGRAM),
            expand("https://www.instagram.com/share/reel/BAxyz/", "https://www.instagram.com/reel/Cabc123/?igsh=x"),
        )
        assertEquals(1, requests.size)
    }

    @Test
    fun `links that are already complete make no request`() = runTest {
        listOf(
            "https://www.tiktok.com/@nama/video/7500000000000000001",
            "https://www.tiktok.com/@nama/photo/7500000000000000001",
            "https://www.instagram.com/p/Cabc123/",
            "https://youtu.be/abc123",
            "https://shortdrama.tiktok.com/t/ZSabc123/",
        ).forEach { assertEquals(parseLink(it), expand(it, target = null)) }
        assertEquals(emptyList<String>(), requests)
    }

    @Test
    fun `a link that leads nowhere stays as it is`() = runTest {
        assertEquals(parseLink(shortLink), expand(shortLink, target = null))
        assertEquals(parseLink(shortLink), expand(shortLink, "https://www.tiktok.com/login"))
        assertEquals(parseLink(shortLink), expand(shortLink, "https://example.com/video/1"))
        assertEquals(3, requests.size)
    }
}
