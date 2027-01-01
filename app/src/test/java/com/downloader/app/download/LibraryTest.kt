package com.downloader.app.download

import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryTest {
    private val downloads = FakeDownloads()
    private val files = Files()
    private fun TestScope.library() = Library(this, downloads, files)
    private suspend fun Library.ids() = records.first().map { it.id }

    @Test
    fun `a finished download whose file is gone is hidden, and only that one`() = runTest {
        downloads.addDone(1, "a")
        downloads.addDone(2, "b")
        downloads.enqueue(listOf(spec()))
        files.gone += "a"
        val library = library()
        assertEquals(listOf(1L, 2L, 3L), library.ids())

        library.check()
        advanceUntilIdle()

        assertEquals(listOf(2L, 3L), library.ids())
        assertEquals("the record is kept", listOf("a", "b", null), downloads.uris())
    }

    @Test
    fun `a file that comes back is shown after the next check`() = runTest {
        downloads.addDone(1, "a")
        files.gone += "a"
        val library = library()
        library.check()
        advanceUntilIdle()
        assertEquals(emptyList<Long>(), library.ids())
        assertEquals(listOf<String?>(null), library.history.first().map { it.media?.uri })

        files.gone -= "a"
        library.check()
        advanceUntilIdle()
        assertEquals(listOf(1L), library.ids())
        assertEquals(listOf<String?>("a"), library.history.first().map { it.media?.uri })
    }

    @Test
    fun `a file that is out of reach stays`() = runTest {
        downloads.addDone(1, "a")
        files.unreachable += "a"
        val library = library()
        library.check()
        advanceUntilIdle()

        assertEquals(listOf(1L), library.ids())
        assertFalse(library.isGone(1))
        assertEquals(listOf(1L), library.ids())
    }

    @Test
    fun `looking for one file hides it right away`() = runTest {
        downloads.addDone(1, "a")
        downloads.addDone(2, "b")
        files.gone += "a"
        val library = library()

        assertTrue(library.isGone(1))
        assertEquals(listOf(2L), library.ids())
        assertFalse(library.isGone(2))
        assertEquals(listOf(2L), library.ids())
        assertTrue("there is no such download", library.isGone(99))
    }

    @Test
    fun `a new download at the address of a gone file is shown`() = runTest {
        downloads.addDone(1, "a")
        files.gone += "a"
        val library = library()
        library.check()
        advanceUntilIdle()

        files.gone -= "a"
        downloads.addDone(2, "a")
        assertEquals(listOf(2L), library.ids())
    }

    @Test
    fun `a new check replaces the one that is still running`() = runTest {
        downloads.addDone(1, "a")
        downloads.addDone(2, "b")
        files.gone += "a"
        val gate = CompletableDeferred<Unit>()
        files.gate = gate
        val library = library()
        library.check()
        runCurrent()

        files.gate = null
        files.gone -= "a"
        files.gone += "b"
        library.check()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(1L), library.ids())
    }

    @Test
    fun `looking for one file is not undone by a check that looked earlier`() = runTest {
        downloads.addDone(1, "a")
        downloads.addDone(2, "b")
        val gate = CompletableDeferred<Unit>()
        files.gate = gate
        val library = library()
        library.check()
        runCurrent()

        files.gate = null
        files.gone += "a"
        val isGone = async { library.isGone(1) }
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(isGone.await())
        assertEquals(listOf(2L), library.ids())
    }

    @Test
    fun `looking for one file shows it again when it came back`() = runTest {
        downloads.addDone(1, "a")
        files.gone += "a"
        val library = library()
        assertTrue(library.isGone(1))

        files.gone -= "a"
        assertFalse(library.isGone(1))
        assertEquals(listOf(1L), library.ids())
    }

    @Test
    fun `an Instagram post is the same at each of its addresses`() {
        fun same(a: String, b: String) = sameSource(Platform.INSTAGRAM, "https://www.instagram.com$a", "https://instagram.com$b")
        assertTrue(same("/reel/AbC/", "/p/AbC/"))
        assertTrue(same("/nama/reel/AbC/", "/reels/AbC?igsh=x"))
        assertTrue(same("/tv/reel/AbC/", "/tv/AbC/"))
        assertFalse("codes differ by case", same("/reel/AbC/", "/reel/abc/"))
        assertFalse(same("/share/reel/AbC/", "/reel/AbC/"))
        assertFalse(same("/stories/nama/123/", "/stories/lain/123/"))
        assertFalse(same("/stories/reel/123/", "/reel/123/"))
        assertFalse(same("/nama/", "/nama/"))
    }

    @Test
    fun `elsewhere only the same address is the same`() {
        assertTrue(sameSource(Platform.TIKTOK, "https://a/p/1", "https://a/p/1"))
        assertFalse(sameSource(Platform.TIKTOK, "https://a/reel/1", "https://a/p/1"))
    }

    private class Files : MediaStorage {
        val gone = mutableSetOf<String>()

        /** These do not exist as far as the app can tell, but may still be there. */
        val unreachable = mutableSetOf<String>()

        /** Holds back an answer that was already found. */
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean) = error("Unused")
        override suspend fun isInCurrentFolder(media: StoredMedia) = error("Unused")
        override suspend fun copy(media: StoredMedia, toGallery: Boolean) = error("Unused")
        override suspend fun delete(media: StoredMedia) = error("Unused")
        override suspend fun exists(media: StoredMedia) = media.uri !in gone && media.uri !in unreachable
        override suspend fun isGone(media: StoredMedia): Boolean {
            val isGone = media.uri in gone
            gate?.await()
            return isGone
        }
    }
}
