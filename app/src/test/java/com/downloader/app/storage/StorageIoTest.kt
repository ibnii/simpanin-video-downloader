package com.downloader.app.storage

import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class StorageIoTest {
    private val discarded = mutableListOf<String>()

    @Test
    fun `a file finished just as the download is cancelled is removed again`() = runBlocking {
        lateinit var job: Job
        var kept: String? = null
        job = launch {
            kept = ioOrDiscard(discarded::add) {
                job.cancel()
                "file"
            }
        }
        job.join()
        assertEquals(null, kept)
        assertEquals(listOf("file"), discarded)
    }

    @Test
    fun `a file that arrives is kept`() = runBlocking {
        assertEquals("file", ioOrDiscard(discarded::add) { "file" })
        assertEquals(emptyList<String>(), discarded)
    }
}
