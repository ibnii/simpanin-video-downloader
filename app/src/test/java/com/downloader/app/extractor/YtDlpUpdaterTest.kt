package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.extractor.ytdlp.YtDlpUpdater
import com.downloader.app.extractor.ytdlp.parseYtDlpRelease
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class YtDlpUpdaterTest {
    @get:Rule
    val folder = TemporaryFolder()

    // SHA-256 of "program".
    private val hash = "1310ca2c8932dbd118668bd97442558a3e1f546b5e15c69699dfbd6024f548d8"

    private fun release(digest: String = "\"sha256:$hash\"", host: String = "github.com") = """{"tag_name":"2026.12.12","name":"yt-dlp 2026.12.12",
        "assets":[{"name":"yt-dlp.exe","digest":"sha256:0","browser_download_url":"https://github.com/yt-dlp/yt-dlp/x.exe"},
        {"name":"yt-dlp","digest":$digest,"browser_download_url":"https://$host/yt-dlp/yt-dlp/releases/download/2026.12.12/yt-dlp"}]}"""

    private fun updater(json: String, program: String) = YtDlpUpdater(
        OkHttpClient.Builder().addInterceptor { chain ->
            val body = if (chain.request().url.host == "api.github.com") json else program
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build(),
        folder.root,
    )

    @Test
    fun `a program that matches its checksum is accepted`() = runBlocking {
        val updater = updater(release(), "program")
        val latest = updater.latest()
        assertEquals("2026.12.12", latest.version)
        assertEquals("program", updater.download(latest).readText())
    }

    @Test
    fun `a program that was changed is refused and removed`() = runBlocking {
        val updater = updater(release(), "something else")
        val error = try { updater.download(updater.latest()); null } catch (e: DownloadException) { e.error }
        assertEquals(DownloadError.UNKNOWN, error)
        assertEquals(0, folder.root.list()?.size)
    }

    @Test
    fun `a release without a checksum or from elsewhere is ignored`() {
        assertNull(parseYtDlpRelease(release(digest = "null")))
        assertNull(parseYtDlpRelease(release(digest = "\"md5:1\"")))
        assertNull(parseYtDlpRelease(release(host = "example.com")))
        assertNull(parseYtDlpRelease("bukan json"))
    }
}
