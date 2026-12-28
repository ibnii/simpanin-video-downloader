package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RetryTest {
    private val prepared = mutableListOf<Int>()
    private var downloads = 0

    private suspend fun retry(prepare: (Int) -> Unit = {}, download: (Int) -> String): String =
        retryDownloadWhenRefused(
            prepare = { attempt ->
                prepared += attempt
                prepare(attempt)
                attempt
            },
        ) { attempt ->
            downloads++
            download(attempt)
        }

    private suspend fun errorOf(block: suspend () -> Unit) =
        try { block(); null } catch (e: DownloadException) { e.error }

    private fun fail(error: DownloadError): Nothing = throw DownloadException(error, "test")

    @Test
    fun `every refused download is prepared again`() = runTest {
        assertEquals("ok", retry { if (it < 2) fail(DownloadError.RATE_LIMITED) else "ok" })
        assertEquals(listOf(0, 1, 2), prepared)
    }

    @Test
    fun `it gives up after the last wait`() = runTest {
        assertEquals(DownloadError.RATE_LIMITED, errorOf { retry { fail(DownloadError.RATE_LIMITED) } })
        assertEquals(3, downloads)
    }

    @Test
    fun `other failures and refused preparations are not repeated`() = runTest {
        assertEquals(DownloadError.NO_INTERNET, errorOf { retry { fail(DownloadError.NO_INTERNET) } })
        assertEquals(1, downloads)
        assertEquals(DownloadError.RATE_LIMITED, errorOf { retry(prepare = { fail(DownloadError.RATE_LIMITED) }) { "ok" } })
        assertEquals(listOf(0, 0), prepared)
        assertEquals(1, downloads)
    }
}
