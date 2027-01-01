package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.pinedrama.PineDramaExtractor
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val DRAMA = "7400000000000000001"
private const val EPISODE = "7500000000000000001"
private const val TEASER = "7600000000000000001"

class PineDramaExtractorTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** What was asked for: "link", "panel", "video", or the address of a video file. */
    private val requests = CopyOnWriteArrayList<String>()

    /** The "Range" of every request for a video file. */
    private val ranges = CopyOnWriteArrayList<String>()

    private var sharedId = EPISODE
    private var panel = """{"episode_list":[
        {"video_id":"7500000000000000002","num":2,"is_paid":true},{"video_id":"$EPISODE","num":1,"is_paid":false}]}"""

    /** Receives how often the video was asked for, counted from 1. */
    private var video: (count: Int) -> String = { videoAt("https://cdn/a", "https://cdn/b") }
    private var videoStatus = 200
    private var file: (url: String) -> Response.Builder = { status(200, "isi".toResponseBody()) }

    private fun status(code: Int, body: ResponseBody = "".toResponseBody()): Response.Builder =
        Response.Builder().code(code).body(body)

    private fun videoAt(vararg urls: String) = """{"video_list":[{"collection_id":"$DRAMA","video":{"aweme":{
        "paid_content_info":{"collection_name":"Judul"},
        "video":{"cover":{"url_list":["https://cdn/cover"]},"play_addr":{"url_list":[${urls.joinToString { "\"$it\"" }}]}}}}}]}"""

    private fun answer(request: Request): Response {
        val url = request.url.toString()
        val name = when {
            request.url.host == "shortdrama.tiktok.com" -> "link"
            "episode_panel" in url -> "panel"
            "video_by_ids" in url -> "video"
            else -> url
        }
        requests += name
        val response = when (name) {
            "link" -> status(200).request(request.newBuilder().url("https://www.tiktok.com/@drama/video/$sharedId").build())
            "panel" -> status(200, panel.toResponseBody()).request(request)
            "video" -> status(videoStatus, video(requests.count { it == "video" }).toResponseBody()).request(request)
            else -> {
                ranges += request.header("Range").orEmpty()
                file(url).request(request)
            }
        }
        return response.protocol(Protocol.HTTP_1_1).message("test").build()
    }

    private val extractor = PineDramaExtractor(
        OkHttpClient.Builder().addInterceptor { chain -> answer(chain.request()) }.build(),
    ) { 1080 }

    private suspend fun resolve() =
        extractor.resolve(ParsedLink("https://shortdrama.tiktok.com/t/ZSabc/", Platform.PINEDRAMA)) as ResolvedMedia.Series

    private suspend fun download(videoId: String = EPISODE): File = extractor.download(
        DownloadSpec(
            platform = Platform.PINEDRAMA,
            sourceUrl = "https://shortdrama.tiktok.com/t/ZSabc/",
            selector = "$DRAMA:$videoId",
            kind = MediaKind.VIDEO,
            title = "Judul",
            folder = null,
            fileName = "Episode 1",
            thumbnailUrl = null,
            toGallery = false,
        ),
        folder.root,
    ) {}

    private suspend fun errorOf(block: suspend () -> Unit): DownloadError? =
        try { block(); null } catch (e: DownloadException) { e.error }

    @Test
    fun `a shared episode leads to its drama`() = runTest {
        val series = resolve()
        assertEquals(DRAMA, series.collectionId)
        assertEquals("Judul", series.title)
        assertEquals("https://cdn/cover", series.thumbnailUrl)
        assertEquals(listOf(1, 2), series.episodes.map { it.number })
        assertEquals(listOf(EpisodeAccess.FREE, EpisodeAccess.LOCKED), series.episodes.map { it.access })
        assertEquals(listOf("link", "video", "panel"), requests)
    }

    @Test
    fun `a teaser outside the episode list leads to its drama too`() = runTest {
        sharedId = TEASER
        val series = resolve()
        assertEquals(DRAMA, series.collectionId)
        assertEquals(listOf(EPISODE, "7500000000000000002"), series.episodes.map { it.videoId })
    }

    @Test
    fun `an id that is no video is the drama itself`() = runTest {
        sharedId = DRAMA
        video = { count -> if (count == 1) """{"video_list":[]}""" else videoAt("https://cdn/a") }
        val series = resolve()
        assertEquals(DRAMA, series.collectionId)
        assertEquals("Judul", series.title)
    }

    @Test
    fun `a locked episode is refused before its video is asked for`() = runTest {
        assertEquals(DownloadError.EPISODE_LOCKED, errorOf { download("7500000000000000002") })
        assertEquals(listOf("panel"), requests)
    }

    @Test
    fun `the second address is used when the first fails`() = runTest {
        file = { url -> if (url == "https://cdn/a") status(404) else status(200, "isi".toResponseBody()) }
        assertEquals("isi", download().readText())
        assertEquals(listOf("panel", "video", "https://cdn/a", "https://cdn/b"), requests)
    }

    @Test
    fun `refused addresses are replaced by new ones`() = runTest {
        video = { count -> videoAt("https://cdn/a$count", "https://cdn/b$count") }
        file = { url ->
            when (url) {
                "https://cdn/a1" -> status(403)
                // Fails for another reason, but the first address was refused.
                "https://cdn/b1" -> status(404)
                else -> status(200, "isi".toResponseBody())
            }
        }
        assertEquals("isi", download().readText())
        assertEquals(listOf("panel", "video", "https://cdn/a1", "https://cdn/b1", "video", "https://cdn/a2"), requests)
    }

    @Test
    fun `addresses that stay refused end the download`() = runTest {
        file = { status(503) }
        assertEquals(DownloadError.RATE_LIMITED, errorOf { download() })
        assertEquals(3, requests.count { it == "video" })
        assertEquals(6, requests.count { it.startsWith("https://cdn/") })
    }

    @Test
    fun `a refused description is not retried twice over`() = runTest {
        videoStatus = 429
        assertEquals(DownloadError.RATE_LIMITED, errorOf { download() })
        assertEquals(4, requests.count { it == "video" })
    }

    @Test
    fun `a full storage stops at once`() = runTest {
        file = { status(200, Buffer().asResponseBody(null, 1L shl 60)) }
        assertEquals(DownloadError.STORAGE_FULL, errorOf { download() })
        assertEquals(listOf("panel", "video", "https://cdn/a"), requests)
    }

    @Test
    fun `a lost connection is reported as one`() = runTest {
        file = { throw IOException("offline") }
        assertEquals(DownloadError.NO_INTERNET, errorOf { download() })
        assertEquals(1, requests.count { it == "video" })
    }

    @Test
    fun `an interrupted episode is continued from its new address`() = runTest {
        video = { count -> videoAt("https://cdn/a$count") }
        file = { url ->
            if (url == "https://cdn/a1") status(200, Buffer().writeUtf8("ha").asResponseBody(null, 4)).header("ETag", "\"v\"")
            else status(206, "lo".toResponseBody()).header("ETag", "\"v\"").header("Content-Range", "bytes 2-3/4")
        }
        assertEquals(DownloadError.NO_INTERNET, errorOf { download() })
        assertEquals("halo", download().readText())
        assertEquals(listOf("", "bytes=2-"), ranges)
    }

    @Test
    fun `an episode in another quality starts over`() = runTest {
        video = { count -> videoAt("https://cdn/a$count") }
        file = { url ->
            if (url == "https://cdn/a1") status(200, Buffer().writeUtf8("ha").asResponseBody(null, 4)).header("ETag", "\"v\"")
            else status(200, "besar".toResponseBody()).header("ETag", "\"w\"")
        }
        assertEquals(DownloadError.NO_INTERNET, errorOf { download() })
        assertEquals("besar", download().readText())
    }
}
