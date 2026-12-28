package com.downloader.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomDownloadRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: RoomDownloadRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = RoomDownloadRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun enqueuePreservesOrderAndObserveAllIsNewestFirst() = runTest {
        val specs = listOf(spec("first"), spec("second"), spec("third"))
        val ids = repository.enqueue(specs)

        assertEquals(3, ids.size)
        val observed = repository.observeAll().first()
        assertEquals(ids.reversed(), observed.map { it.id })

        assertEquals(ids[0], repository.claimNext(Platform.entries.toSet())?.id)
        assertEquals(ids[1], repository.claimNext(Platform.entries.toSet())?.id)
        assertEquals(ids[2], repository.claimNext(Platform.entries.toSet())?.id)
        assertNull(repository.claimNext(Platform.entries.toSet()))
    }

    @Test
    fun claimNextParallelNeverReturnsSameRecord() = runTest {
        val count = 20
        val ids = repository.enqueue((1..count).map { spec("item-$it") })

        val claimed = coroutineScope {
            List(30) {
                async(Dispatchers.Default) {
                    repository.claimNext(Platform.entries.toSet())
                }
            }.awaitAll().filterNotNull()
        }

        assertEquals(count, claimed.size)
        assertEquals(ids.toSet(), claimed.map { it.id }.toSet())
        assertTrue(claimed.all { it.status == DownloadStatus.RUNNING })
    }

    @Test
    fun markDoneAfterCancelReturnsFalseAndKeepsCanceled() = runTest {
        val id = repository.enqueue(listOf(spec("video"))).single()
        val running = repository.claimNext(Platform.entries.toSet())
        assertEquals(id, running?.id)

        repository.cancel(listOf(id))
        val done = repository.markDone(id, storedMedia())
        val failed = repository.markFailed(id, DownloadError.NO_INTERNET)

        assertFalse(done)
        assertFalse(failed)
        val record = repository.get(id)
        assertEquals(DownloadStatus.CANCELED, record?.status)
        assertNull(record?.media)
    }

    @Test
    fun progressOfARunningRecordReachesObserveAllAndGet() = runTest {
        val id = repository.enqueue(listOf(spec("video"))).single()
        assertNull(repository.claimNext(Platform.entries.toSet())?.progress)

        repository.setProgress(id, 45)

        assertEquals(45, repository.get(id)?.progress)
        assertEquals(45, repository.observeAll().first().single().progress)

        assertTrue(repository.markDone(id, storedMedia()))
        assertEquals(100, repository.get(id)?.progress)
        assertEquals(100, repository.observeAll().first().single().progress)
    }

    @Test
    fun progressIsIgnoredWhileARecordIsNotRunning() = runTest {
        val id = repository.enqueue(listOf(spec("video"))).single()
        repository.setProgress(id, 10)
        assertNull(repository.get(id)?.progress)

        assertNull(repository.claimNext(Platform.entries.toSet())?.progress)
        assertNull(repository.get(id)?.progress)
        repository.setProgress(id, 45)

        repository.cancel(listOf(id))
        repository.setProgress(id, 80)
        assertNull(repository.get(id)?.progress)
        assertNull(repository.observeAll().first().single().progress)

        repository.retry(listOf(id))
        assertEquals(id, repository.claimNext(Platform.entries.toSet())?.id)
        assertNull(repository.get(id)?.progress)
        assertTrue(repository.markDone(id, storedMedia()))
        repository.setProgress(id, 20)
        assertEquals(100, repository.get(id)?.progress)
    }

    @Test
    fun progressDoesNotMakeTheTableEmitAgain() = runTest {
        val id = repository.enqueue(listOf(spec("video"))).single()
        repository.claimNext(Platform.entries.toSet())
        val emissions = Channel<List<DownloadEntity>>(Channel.UNLIMITED)
        val observer = launch(Dispatchers.Default) {
            database.downloadDao().observeAll().collect { emissions.send(it) }
        }
        // Real time, because Room works on its own threads.
        suspend fun nextWithin(millis: Long) =
            withContext(Dispatchers.Default) { withTimeoutOrNull(millis) { emissions.receive() } }

        assertNotNull(nextWithin(5_000))
        // The claim may still be announced to the new observer.
        while (nextWithin(500) != null) Unit

        listOf(10, 20, 30).forEach { repository.setProgress(id, it) }
        assertNull(nextWithin(1_000))

        assertTrue(repository.markFailed(id, DownloadError.UNKNOWN))
        assertEquals(DownloadStatus.FAILED.name, nextWithin(5_000)?.single()?.status)
        observer.cancel()
    }

    @Test
    fun retryMovesFailedAndCanceledToQueuedAndClearsProgressAndError() = runTest {
        val (failedId, canceledId, doneId) = repository.enqueue(
            listOf(spec("failed"), spec("canceled"), spec("done")),
        )

        repository.claimNext(Platform.entries.toSet())
        repository.setProgress(failedId, 35)
        assertTrue(repository.markFailed(failedId, DownloadError.RATE_LIMITED))

        repository.claimNext(Platform.entries.toSet())
        repository.setProgress(canceledId, 60)
        repository.cancel(listOf(canceledId))

        repository.claimNext(Platform.entries.toSet())
        val media = storedMedia()
        assertTrue(repository.markDone(doneId, media))

        repository.retry(listOf(failedId, canceledId, doneId))

        val failedAfter = repository.get(failedId)
        assertEquals(DownloadStatus.QUEUED, failedAfter?.status)
        assertNull(failedAfter?.progress)
        assertNull(failedAfter?.error)

        val canceledAfter = repository.get(canceledId)
        assertEquals(DownloadStatus.QUEUED, canceledAfter?.status)
        assertNull(canceledAfter?.progress)
        assertNull(canceledAfter?.error)

        val doneAfter = repository.get(doneId)
        assertEquals(DownloadStatus.DONE, doneAfter?.status)
        assertEquals(media, doneAfter?.media)
    }

    @Test
    fun requeueInterruptedResetsOnlyRunningRecords() = runTest {
        val (runningId, doneId, failedId, queuedId) = repository.enqueue(
            listOf(spec("running"), spec("done"), spec("failed"), spec("queued")),
        )

        repository.claimNext(Platform.entries.toSet())
        repository.setProgress(runningId, 42)
        repository.claimNext(Platform.entries.toSet())
        assertTrue(repository.markDone(doneId, storedMedia()))
        repository.claimNext(Platform.entries.toSet())
        assertTrue(repository.markFailed(failedId, DownloadError.UNKNOWN))

        repository.requeueInterrupted(Platform.entries.toSet() - spec("running").platform)
        assertEquals(DownloadStatus.RUNNING, repository.get(runningId)?.status)

        repository.requeueInterrupted()

        val runningAfter = repository.get(runningId)
        assertEquals(DownloadStatus.QUEUED, runningAfter?.status)
        assertNull(runningAfter?.progress)
        assertNull(runningAfter?.error)

        assertEquals(DownloadStatus.QUEUED, repository.get(queuedId)?.status)
        assertEquals(DownloadStatus.DONE, repository.get(doneId)?.status)
        assertEquals(DownloadStatus.FAILED, repository.get(failedId)?.status)
    }

    @Test
    fun storedMediaRoundTripsIntactAndUpdatesAfterMove() = runTest {
        val id = repository.enqueue(
            listOf(
                spec(
                    title = "Episode 1",
                    platform = Platform.PINEDRAMA,
                    folder = "Raw Folder",
                    fileName = "raw_name",
                ),
            ),
        ).single()

        repository.claimNext(Platform.entries.toSet())
        val initialMedia = StoredMedia(
            uri = "content://media/external/video/media/42",
            inGallery = true,
            sizeBytes = 1_234_567L,
            mimeType = "video/mp4",
            meta = MediaMeta(
                platform = Platform.PINEDRAMA,
                kind = MediaKind.VIDEO,
                folder = "Drama Title",
                fileName = "Drama Title - E001",
                extension = "mp4",
            ),
        )
        assertTrue(repository.markDone(id, initialMedia))

        val loaded = repository.get(id)
        assertNotNull(loaded)
        assertEquals(DownloadStatus.DONE, loaded?.status)
        assertEquals(initialMedia, loaded?.media)

        val movedMedia = initialMedia.copy(
            uri = "content://com.downloader.app.fileprovider/downloads/pinedrama/Drama%20Title%20-%20E001.mp4",
            inGallery = false,
            meta = initialMedia.meta.copy(folder = null, fileName = "Drama Title - E001 (1)"),
        )
        repository.updateMedia(id, movedMedia)

        assertEquals(movedMedia, repository.get(id)?.media)
    }

    @Test
    fun aRecordTakesTheAddressOfAnOlderOne() = runTest {
        val media = storedMedia()
        val otherMedia = media.copy(uri = "content://media/external/video/media/2")
        val (oldId, otherId, newId, canceledId) = repository.enqueue(
            listOf(spec("old"), spec("other"), spec("new"), spec("canceled")),
        )
        repeat(4) { repository.claimNext(Platform.entries.toSet()) }
        assertTrue(repository.markDone(oldId, media))
        assertTrue(repository.markDone(otherId, otherMedia))

        repository.cancel(listOf(canceledId))
        assertFalse(repository.markDone(canceledId, media))
        repository.updateMedia(canceledId, media)
        assertEquals(media, repository.get(oldId)?.media)

        assertTrue(repository.markDone(newId, media))
        assertNull(repository.get(oldId))
        assertEquals(media, repository.get(newId)?.media)
        assertEquals(listOf(canceledId, newId, otherId), repository.observeAll().first().map { it.id })

        repository.updateMedia(newId, otherMedia)
        assertNull(repository.get(otherId))
        repository.updateMedia(newId, media)
        assertEquals(media, repository.get(newId)?.media)
        assertEquals(listOf(canceledId, newId), repository.observeAll().first().map { it.id })
    }

    @Test
    fun onlyTheNewestRecordOfAFileStays() = runTest {
        val media = storedMedia()
        val other = media.copy(uri = "content://media/external/video/media/2")
        val ids = repository.enqueue(listOf(spec("a"), spec("b"), spec("c"), spec("d"), spec("waiting")))
        repeat(4) { repository.claimNext(Platform.entries.toSet()) }
        repository.markDone(ids[0], media)
        repository.markDone(ids[1], other)
        repository.markDone(ids[2], media.copy(uri = "content://media/external/video/media/3"))
        // As version 1.6.6 left it.
        database.openHelper.writableDatabase.execSQL("UPDATE downloads SET mediaUri = ? WHERE id = ?", arrayOf<Any>(media.uri, ids[2]))

        repository.deleteOlderOfSameFile()

        assertEquals(setOf(ids[1], ids[2], ids[3], ids[4]), repository.observeAll().first().map { it.id }.toSet())
        assertEquals(media.uri, repository.get(ids[2])?.media?.uri)
    }

    @Test
    fun cancelAndRetryChunkMoreThan900Ids() = runTest {
        val ids = repository.enqueue((1..950).map { spec("bulk-$it") })

        repository.cancel(ids)
        assertTrue(repository.observeAll().first().all { it.status == DownloadStatus.CANCELED })

        repository.retry(ids)
        assertTrue(repository.observeAll().first().all { it.status == DownloadStatus.QUEUED })
    }

    private fun spec(
        title: String,
        platform: Platform = Platform.YOUTUBE,
        folder: String? = null,
        fileName: String = title,
    ): DownloadSpec = DownloadSpec(
        platform = platform,
        sourceUrl = "https://example.com/$title",
        selector = "best",
        kind = MediaKind.VIDEO,
        title = title,
        folder = folder,
        fileName = fileName,
        thumbnailUrl = "https://example.com/$title.jpg",
        toGallery = true,
    )

    private fun storedMedia(): StoredMedia = StoredMedia(
        uri = "content://media/external/video/media/1",
        inGallery = true,
        sizeBytes = 512L,
        mimeType = "video/mp4",
        meta = MediaMeta(
            platform = Platform.YOUTUBE,
            kind = MediaKind.VIDEO,
            folder = null,
            fileName = "video",
            extension = "mp4",
        ),
    )
}
