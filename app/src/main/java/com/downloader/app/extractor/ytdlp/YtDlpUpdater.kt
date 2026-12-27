package com.downloader.app.extractor.ytdlp

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.extractor.array
import com.downloader.app.extractor.await
import com.downloader.app.extractor.downloadTo
import com.downloader.app.extractor.errorForStatus
import com.downloader.app.extractor.parseObject
import com.downloader.app.extractor.sha256
import com.downloader.app.extractor.string
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** [sha256] is lower-case hex. */
internal data class YtDlpRelease(val version: String, val name: String, val url: String, val sha256: String)

/**
 * Fetches yt-dlp from its GitHub Releases. The updater of youtubedl-android has no time limit and runs whatever it
 * receives, so this one replaces it.
 */
internal class YtDlpUpdater(http: OkHttpClient, private val folder: File) {
    private val http = http.newBuilder().callTimeout(2, TimeUnit.MINUTES).build()

    suspend fun latest(): YtDlpRelease = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(LATEST_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        http.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw DownloadException(errorForStatus(response.code), "HTTP ${response.code}")
            val body = try {
                response.body.string()
            } catch (e: IOException) {
                throw DownloadException(DownloadError.NO_INTERNET, e.message.orEmpty(), e)
            }
            parseYtDlpRelease(body) ?: throw DownloadException(DownloadError.UNKNOWN, "No verifiable yt-dlp release")
        }
    }

    /** Returns the program only if it is exactly what the release describes. */
    suspend fun download(release: YtDlpRelease): File = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val file = http.downloadTo(release.url, USER_AGENT, {}) { File(folder, "yt-dlp.new") }
        if (file.sha256() != release.sha256) {
            file.delete()
            throw DownloadException(DownloadError.UNKNOWN, "Checksum mismatch")
        }
        file
    }

    private companion object {
        const val LATEST_URL = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"
        const val USER_AGENT = "Simpanin-Android"
    }
}

/** Null without a checksum: a program that cannot be checked is not worth running. */
internal fun parseYtDlpRelease(text: String): YtDlpRelease? {
    val json = parseObject(text) ?: return null
    val version = json.string("tag_name") ?: return null
    val asset = json.array("assets").firstOrNull { it.string("name") == "yt-dlp" } ?: return null
    val url = asset.string("browser_download_url")?.takeIf { it.startsWith("https://github.com/yt-dlp/yt-dlp/") } ?: return null
    val digest = asset.string("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:") ?: return null
    return YtDlpRelease(version, json.string("name") ?: version, url, digest.lowercase())
}
