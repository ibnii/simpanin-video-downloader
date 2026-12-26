package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import kotlinx.coroutines.delay

/** YouTube, Instagram and PineDrama sometimes refuse a request that works seconds later. */
internal suspend fun <T> retryWhenRefused(delaysMillis: List<Long> = listOf(2_000, 5_000), block: suspend () -> T): T {
    for (wait in delaysMillis) {
        try {
            return block()
        } catch (e: DownloadException) {
            if (e.error != DownloadError.RATE_LIMITED) throw e
        }
        delay(wait)
    }
    return block()
}
