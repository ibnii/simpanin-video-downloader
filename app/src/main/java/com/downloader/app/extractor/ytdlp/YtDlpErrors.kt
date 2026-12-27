package com.downloader.app.extractor.ytdlp

import com.downloader.app.core.DownloadError

/** yt-dlp only reports problems as text. The order matters: specific phrases come before general ones. */
internal fun classifyYtDlpError(message: String): DownloadError {
    // yt-dlp may warn about signing in before it reports an unrelated error, and only the error counts.
    val text = message.substringAfter("ERROR:", message).lowercase()
    fun has(vararg phrases: String) = phrases.any(text::contains)
    return when {
        has("no space left", "enospc") -> DownloadError.STORAGE_FULL
        has("not a bot", "empty media response", "rate-limit", "rate limit", "http error 429", "http error 403",
            "captcha", "ip is likely being blocked") -> DownloadError.RATE_LIMITED
        has("failed to resolve", "nodename nor servname", "no address associated", "name resolution",
            "network is unreachable", "no route to host", "timed out", "connection refused", "connection reset",
            "connection abort", "remote end closed", "incompleteread") -> DownloadError.NO_INTERNET
        has("live event will begin", "premieres in", "premiere will begin") -> DownloadError.LIVE_STREAM
        // Says "not available", but means that this yt-dlp found nothing it can use.
        has("requested format is not available") -> DownloadError.UNKNOWN
        // Goes on about rules "in your country".
        has("removed for violating") -> DownloadError.NOT_FOUND
        has("in your country", "in your region", "ip address is blocked", "geo restrict", "geo-restrict") ->
            DownloadError.REGION_BLOCKED
        has("private", "do not have permission", "who follow this account") -> DownloadError.PRIVATE
        has("log in", "login", "sign in", "--cookies", "registered users", "members-only") ->
            DownloadError.LOGIN_REQUIRED
        has("unsupported url", "is not a valid url") -> DownloadError.UNSUPPORTED_LINK
        has("http error 404", "unavailable", "not available", "no longer available", "removed", "does not exist",
            "deleted") -> DownloadError.NOT_FOUND
        else -> DownloadError.UNKNOWN
    }
}
