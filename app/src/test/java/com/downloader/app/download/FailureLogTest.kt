package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FailureLogTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val log by lazy { FailureLog(folder.root.resolve("failures")) }

    @Test
    fun `what went wrong is kept until the record is gone`() {
        assertNull(log.read(1))
        log.keepOnly(emptySet())
        log.write(1, DownloadException(DownloadError.PRIVATE, "first"))
        log.write(1, DownloadException(DownloadError.PRIVATE, "ERROR: private"))
        log.write(2, DownloadException(DownloadError.UNKNOWN, "other"))
        log.keepOnly(setOf(1))
        assertEquals("ERROR: private", log.read(1))
        assertNull(log.read(2))
    }

    @Test
    fun `long messages keep their end, and unexpected errors their start`() {
        val long = describeFailure(DownloadException(DownloadError.UNKNOWN, "WARNING ".repeat(1_000) + "ERROR: last"))
        assertTrue(long.length <= 3_000 && long.endsWith("ERROR: last"))
        assertTrue(describeFailure(IllegalStateException("odd")).startsWith("java.lang.IllegalStateException: odd"))
    }

    @Test
    fun `the first attempt is told as well`() {
        val last = DownloadException(DownloadError.RATE_LIMITED, "not a bot").apply {
            addSuppressed(DownloadException(DownloadError.RATE_LIMITED, "HTTP Error 429"))
        }
        assertEquals("not a bot\n\nPercobaan pertama:\nHTTP Error 429", describeFailure(last))
    }
}
