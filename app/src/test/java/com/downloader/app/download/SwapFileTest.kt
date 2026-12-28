package com.downloader.app.download

import com.downloader.app.core.DownloadRepository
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
    private val present = mutableSetOf("original", "copy")
    private val undeletable = mutableSetOf<String>()

    /** The original is deleted, but the check afterwards fails. */
    private var isDeleteUnconfirmed = false
    private var isStorageReachable = true
    private val failingUpdates = mutableSetOf<String>()

    private val repository = object : DownloadRepository by downloads {
        override suspend fun updateMedia(id: Long, media: StoredMedia) {
            if (media.uri in failingUpdates) throw IOException("update to ${media.uri}")
            downloads.updateMedia(id, media)
        }
    }

    private val storage = object : MediaStorage {
        override suspend fun delete(media: StoredMedia) {
            if (media.uri == "original") recordAtDelete = downloads.uris().single()
            if (media.uri in undeletable) throw IOException("delete ${media.uri}")
            present -= media.uri
            deleted += media.uri
            if (media.uri == "original" && isDeleteUnconfirmed) throw IOException("delete original")
        }
        override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean) = error("Unused")
        override suspend fun copy(media: StoredMedia, toGallery: Boolean) = error("Unused")
        override suspend fun isInCurrentFolder(media: StoredMedia) = error("Unused")
        override suspend fun exists(media: StoredMedia) = isStorageReachable && media.uri in present
        override suspend fun isGone(media: StoredMedia) = error("Unused")
    }

    private suspend fun swap() = swapFile(repository, storage, 1, stored("original"), stored("copy", inGallery = false))

    private suspend fun swapError(): String? = try { swap(); null } catch (e: IOException) { e.message }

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
        undeletable += "original"

        assertEquals("delete original", swapError())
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

    @Test
    fun `an original that is gone although deleting it failed leaves the copy in its place`() = runTest {
        downloads.addDone(1, "original")
        isDeleteUnconfirmed = true

        assertTrue(swap())
        assertEquals(listOf<String?>("copy"), downloads.uris())
        assertEquals(setOf("copy"), present)
    }

    @Test
    fun `an original that can no longer be checked leaves the copy in its place`() = runTest {
        downloads.addDone(1, "original")
        undeletable += "original"
        isStorageReachable = false

        assertTrue(swap())
        assertEquals(listOf<String?>("copy"), downloads.uris())
        assertEquals(setOf("original", "copy"), present)
    }

    @Test
    fun `a record that cannot be changed keeps the original and leaves no copy`() = runTest {
        downloads.addDone(1, "original")
        failingUpdates += "copy"

        assertEquals("update to copy", swapError())
        assertEquals(listOf<String?>("original"), downloads.uris())
        assertEquals(setOf("original"), present)
    }

    @Test
    fun `a record that cannot be changed at all still leaves no copy`() = runTest {
        downloads.addDone(1, "original")
        failingUpdates += listOf("copy", "original")

        assertEquals("update to copy", swapError())
        assertEquals(listOf<String?>("original"), downloads.uris())
        assertEquals(setOf("original"), present)
    }

    @Test
    fun `a record that cannot be changed keeps the copy if the original cannot be checked`() = runTest {
        downloads.addDone(1, "original")
        failingUpdates += "copy"
        isStorageReachable = false

        assertEquals("update to copy", swapError())
        assertEquals(listOf<String?>("original"), downloads.uris())
        assertEquals(setOf("original", "copy"), present)
    }

    @Test
    fun `a record that cannot go back to the original keeps its copy`() = runTest {
        downloads.addDone(1, "original")
        undeletable += "original"
        failingUpdates += "original"

        assertEquals("delete original", swapError())
        assertEquals(listOf<String?>("copy"), downloads.uris())
        assertEquals(setOf("original", "copy"), present)
    }

    @Test
    fun `a copy that cannot be deleted does not hide the first error`() = runTest {
        downloads.addDone(1, "original")
        undeletable += listOf("original", "copy")

        assertEquals("delete original", swapError())
        assertEquals(listOf<String?>("original"), downloads.uris())
        assertEquals(setOf("original", "copy"), present)
    }
}
