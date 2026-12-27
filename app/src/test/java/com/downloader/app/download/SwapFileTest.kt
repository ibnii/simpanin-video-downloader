package com.downloader.app.download

import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwapFileTest {
    private val downloads = FakeDownloads()
    private val deleted = mutableListOf<String>()

    /** What the record points to when the original goes. */
    private var recordAtDelete: String? = null
    private var isOriginalStuck = false

    private val storage = object : MediaStorage {
        override suspend fun delete(media: StoredMedia) {
            if (media.uri == "original") {
                recordAtDelete = downloads.uris().single()
                if (isOriginalStuck) throw IOException()
            }
            deleted += media.uri
        }
        override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean) = error("Unused")
        override suspend fun copy(media: StoredMedia, toGallery: Boolean) = error("Unused")
        override suspend fun isInCurrentFolder(media: StoredMedia) = error("Unused")
        override suspend fun exists(media: StoredMedia) = error("Unused")
    }

    private suspend fun swap() = swapFile(downloads, storage, 1, stored("original"), stored("copy", inGallery = false))

    @Test
    fun `the record points to the copy before the original goes`() = runTest {
        downloads.addDone(1, "original")

        assertTrue(swap())
        assertEquals("copy", recordAtDelete)
        assertEquals(listOf("original"), deleted)
        assertEquals(false, downloads.get(1)?.media?.inGallery)
    }

    @Test
    fun `an original that cannot be deleted keeps its record and leaves no copy`() = runTest {
        downloads.addDone(1, "original")
        isOriginalStuck = true

        val error = try { swap(); null } catch (e: IOException) { e }
        assertTrue(error != null)
        assertEquals(listOf<String?>("original"), downloads.uris())
        assertEquals(listOf("copy"), deleted)
    }

    @Test
    fun `a file that was moved meanwhile keeps its new place`() = runTest {
        downloads.addDone(1, "elsewhere")

        assertFalse(swap())
        assertEquals(listOf<String?>("elsewhere"), downloads.uris())
        assertEquals(listOf("copy"), deleted)
    }
}
