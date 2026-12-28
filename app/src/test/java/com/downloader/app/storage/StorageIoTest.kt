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

    @Test
    fun `numbers go on after those of Android and skip every taken one`() {
        val names = listOf("a.mp4", "a (31).mp4", "A (32).mp4", "a (33).jpg", "a (34) (1).mp4", "b (33).mp4", "a (x).mp4")

        assertEquals(33, freeNumber("a", "mp4", names))
        assertEquals(35, freeNumber("a", "mp4", names) { it == 33 })
        assertEquals(32, freeNumber("a", "mp4", emptyList()))
        assertEquals(33, freeNumber("a", "", listOf("a (32)")))
    }
}
