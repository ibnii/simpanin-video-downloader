package com.downloader.app.extractor

import com.downloader.app.core.DownloadException
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.link.parseLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Follows short links, because a TikTok share link may lead to a drama and yt-dlp cannot read Instagram's. */
internal class LinkExpander(private val http: OkHttpClient) {
    suspend fun expand(link: ParsedLink): ParsedLink {
        if (!isShort(link)) return link
        return try {
            withContext(Dispatchers.IO) {
                val request = Request.Builder().url(link.url).header("User-Agent", BROWSER_USER_AGENT).build()
                http.newCall(request).await().use { parseLink(it.request.url.toString()) } ?: link
            }
        } catch (_: DownloadException) {
            link
        }
    }

    private fun isShort(link: ParsedLink): Boolean = when (link.platform) {
        Platform.TIKTOK -> "/video/" !in link.url && "/photo/" !in link.url
        Platform.INSTAGRAM -> "/share/" in link.url
        else -> false
    }
}

internal const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36"
