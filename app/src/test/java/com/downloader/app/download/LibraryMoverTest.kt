package com.downloader.app.download

import com.downloader.app.FakeSettings
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryMoverTest {
    private val records = Records()
    private val files = Files()
    private fun TestScope.mover() = LibraryMover(this, records, files, FakeSettings())

    @Test
    fun `brings only files that are elsewhere and still exist`() = runTest {
        records.add(1, "old/a")
        records.add(2, "new/b")
        records.add(3, "app/c", inGallery = false)
        records.add(4, "old/gone")
        files.present += listOf("old/a", "new/b", "app/c")
        val mover = mover()

        assertEquals(1, mover.waiting.first())
        mover.start()
        advanceUntilIdle()

        assertEquals(MoveState.Finished(moved = 1, failed = 0), mover.state.value)
        assertEquals(listOf("new/a", "new/b", "app/c", "old/gone"), records.uris())
        assertEquals(setOf("new/a", "new/b", "app/c"), files.present)
        assertEquals(0, mover.waiting.first())
    }

    @Test
    fun `brings files outside the gallery as well, and they stay outside it`() = runTest {
        records.add(1, "old/a", inGallery = false)
        files.present += "old/a"
        val mover = mover()

        assertEquals(1, mover.waiting.first())
        mover.start()
        advanceUntilIdle()

        assertEquals(MoveState.Finished(moved = 1, failed = 0), mover.state.value)
        assertEquals(listOf("new/a"), records.uris())
        assertEquals(false, records.get(1)?.media?.inGallery)
    }

    @Test
    fun `a file that cannot be copied or deleted stays and the rest still move`() = runTest {
        listOf("old/a", "old/b", "old/c").forEachIndexed { i, uri -> records.add(i + 1L, uri); files.present += uri }
        files.copyErrors["old/a"] = IOException()
        files.undeletable += "old/b"
        val mover = mover()
        mover.start()
        advanceUntilIdle()

        assertEquals(MoveState.Finished(moved = 1, failed = 2), mover.state.value)
        assertEquals(listOf("old/a", "old/b", "new/c"), records.uris())
        assertEquals(setOf("old/a", "old/b", "new/c"), files.present)
    }

    @Test
    fun `stops at the first file when the storage is full`() = runTest {
        listOf("old/a", "old/b").forEachIndexed { i, uri -> records.add(i + 1L, uri); files.present += uri }
        files.copyErrors["old/a"] = DownloadException(DownloadError.STORAGE_FULL, "full")
        val mover = mover()
        mover.start()
        advanceUntilIdle()

        assertEquals(MoveState.Finished(moved = 0, failed = 1, isStorageFull = true), mover.state.value)
        assertEquals(setOf("old/a", "old/b"), files.present)
    }

    @Test
    fun `stop finishes the current file, and a file deleted meanwhile leaves no copy`() = runTest {
        listOf("old/a", "old/b").forEachIndexed { i, uri -> records.add(i + 1L, uri); files.present += uri }
        files.gate = CompletableDeferred()
        val mover = mover()
        mover.start()
        runCurrent()
        mover.stop()
        records.delete(1)
        files.present -= "old/a"
        files.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(MoveState.Finished(moved = 0, failed = 1), mover.state.value)
        assertEquals(setOf("old/b"), files.present)
    }

    private class Files : MediaStorage {
        val present = mutableSetOf<String>()
        val copyErrors = mutableMapOf<String, Exception>()
        val undeletable = mutableSetOf<String>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean) = error("Unused")
        override suspend fun move(media: StoredMedia, toGallery: Boolean) = error("Unused")
        override suspend fun isInCurrentFolder(media: StoredMedia) = !media.uri.startsWith("old/")
        override suspend fun copyToCurrentFolder(media: StoredMedia): StoredMedia {
            gate?.await()
            copyErrors[media.uri]?.let { throw it }
            return media.copy(uri = media.uri.replace("old/", "new/")).also { present += it.uri }
        }
        override suspend fun delete(media: StoredMedia) { if (media.uri !in undeletable) present -= media.uri }
        override suspend fun exists(media: StoredMedia) = media.uri in present
    }

    private class Records : DownloadRepository {
        private val all = MutableStateFlow(emptyList<DownloadRecord>())
        fun uris() = all.value.map { it.media?.uri }
        fun add(id: Long, uri: String, inGallery: Boolean = true) = all.update {
            val spec = DownloadSpec(Platform.TIKTOK, "u", "s", MediaKind.VIDEO, "t", null, "f", null, inGallery)
            val media = StoredMedia(uri, inGallery, 1, "video/mp4", MediaMeta(Platform.TIKTOK, MediaKind.VIDEO, null, "f", "mp4"))
            it + DownloadRecord(id, spec, DownloadStatus.DONE, null, null, media, id)
        }

        override fun observeAll() = all
        override suspend fun get(id: Long) = all.value.firstOrNull { it.id == id }
        override suspend fun updateMedia(id: Long, media: StoredMedia) =
            all.update { list -> list.map { if (it.id == id) it.copy(media = media) else it } }
        override suspend fun delete(id: Long) = all.update { list -> list.filter { it.id != id } }
        override suspend fun enqueue(specs: List<DownloadSpec>) = error("Unused")
        override suspend fun claimNext(platforms: Set<Platform>) = error("Unused")
        override suspend fun setProgress(id: Long, progress: Int?) = error("Unused")
        override suspend fun markDone(id: Long, media: StoredMedia) = error("Unused")
        override suspend fun markFailed(id: Long, error: DownloadError) = error("Unused")
        override suspend fun cancel(ids: List<Long>) = error("Unused")
        override suspend fun retry(ids: List<Long>) = error("Unused")
        override suspend fun requeueInterrupted() = error("Unused")
    }
}
