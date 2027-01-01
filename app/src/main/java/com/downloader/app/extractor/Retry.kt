package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import kotlinx.coroutines.delay

/** YouTube, Instagram and PineDrama sometimes refuse a request that works seconds later. */
internal suspend fun <T> retryWhenRefused(delaysMillis: List<Long> = listOf(2_000, 5_000), block: suspend () -> T): T =
    retryOn(DownloadError.RATE_LIMITED, delaysMillis, block)

/**
 * Like [retryWhenRefused] for a download from an address that [prepare] looks up again for every attempt, counted from 0.
 * [prepare] waits out its own refusals, so those are not tried again here.
 */
internal suspend fun <S, T> retryDownloadWhenRefused(
    delaysMillis: List<Long> = listOf(2_000, 5_000),
    prepare: suspend (attempt: Int) -> S,
    download: suspend (S) -> T,
): T {
    var attempt = 0
    var first: DownloadException? = null
    while (true) {
        try {
            val source = prepare(attempt)
            try {
                return download(source)
            } catch (e: DownloadException) {
                if (e.error != DownloadError.RATE_LIMITED || attempt == delaysMillis.size) throw e
                if (first == null) first = e
            }
        } catch (e: DownloadException) {
            // A later attempt often fails for another reason, which would hide the one that matters.
            first?.takeIf { it !== e }?.let(e::addSuppressed)
            throw e
        }
        delay(delaysMillis[attempt++])
    }
}

/**
 * Waits long enough for WorkManager to notice that the network is gone. It then stops the work, which puts the
 * download back in the queue until there is a network again.
 */
internal suspend fun <T> retryWhenOffline(
    delaysMillis: List<Long> = listOf(5_000, 15_000, 30_000, 60_000),
    block: suspend () -> T,
): T = retryOn(DownloadError.NO_INTERNET, delaysMillis, block)

private suspend fun <T> retryOn(error: DownloadError, delaysMillis: List<Long>, block: suspend () -> T): T {
    for (wait in delaysMillis) {
        try {
            return block()
        } catch (e: DownloadException) {
            if (e.error != error) throw e
        }
        delay(wait)
    }
    return block()
}
