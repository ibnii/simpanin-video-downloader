package com.downloader.app.ui.settings

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.WatchHistory
import com.downloader.app.core.dramaKey
import com.downloader.app.finish
import com.downloader.app.ui.common.deleteFailedMessage
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StorageViewModelTest {
    private val main = StandardTestDispatcher()
    private var opened: StorageViewModel? = null
    private val history = MutableStateFlow(watched(1, 2))

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() {
        opened?.finish(main.scheduler)
        Dispatchers.resetMain()
    }

    private fun watched(vararg numbers: Int) =
        WatchHistory(mapOf(dramaKey(Platform.PINEDRAMA, "Drama") to DramaWatch(watched = numbers.toSet())))

    private fun TestScope.viewModel(freeBytes: suspend () -> Long = { 100 }, onDelete: suspend (Long) -> Unit) = StorageViewModel(
        records = MutableStateFlow((1L..3L).map(::episode)),
        history = history,
        appScope = backgroundScope,
        onDelete = onDelete,
        freeBytes = freeBytes,
    ).also { opened = it }

    private suspend fun TestScope.waitForDeleting() = backgroundScope.coroutineContext.job.children.toList().joinAll()

    private fun deletion(vararg ids: Long) = StorageDeletion(StorageScope.DRAMA, "Drama", StorageBatch(ids.toList(), 1))

    @Test
    fun `only what was asked about is deleted`() = runTest {
        val deleted = mutableListOf<Long>()
        val viewModel = viewModel { deleted += it }
        viewModel.ask(checkNotNull(viewModel.uiState.first { it.overview != null }.overview).deleteWatched())
        history.value = watched(1, 2, 3)
        viewModel.uiState.first { it.overview?.watched?.count == 3 }
        viewModel.confirm()
        waitForDeleting()

        assertEquals(listOf(1L, 2L), deleted)
    }

    @Test
    fun `nothing is deleted without a yes`() = runTest {
        val deleted = mutableListOf<Long>()
        val viewModel = viewModel { deleted += it }
        viewModel.ask(deletion(1))
        assertEquals(deletion(1), viewModel.uiState.first { it.overview != null }.confirmation)
        viewModel.dismiss()
        viewModel.confirm()
        waitForDeleting()

        assertEquals(emptyList<Long>(), deleted)
        assertEquals(null, viewModel.uiState.first { it.confirmation == null }.deleting)
    }

    @Test
    fun `files are deleted one at a time`() = runTest {
        val running = AtomicInteger()
        var most = 0
        val viewModel = viewModel {
            most = maxOf(most, running.incrementAndGet())
            delay(5)
            running.decrementAndGet()
        }
        viewModel.ask(deletion(1, 2, 3))
        viewModel.confirm()
        waitForDeleting()

        assertEquals(1, most)
    }

    @Test
    fun `one failure does not stop the rest and is reported once`() = runTest {
        val deleted = mutableListOf<Long>()
        val viewModel = viewModel { if (it < 3) throw IOException() else deleted += it }
        viewModel.ask(deletion(1, 2, 3))
        viewModel.confirm()

        assertEquals(deleteFailedMessage(2), viewModel.messages.first())
        assertEquals(listOf(3L), deleted)
    }

    @Test
    fun `a canceled deletion stops and is not a failure`() = runTest {
        val tried = mutableListOf<Long>()
        val viewModel = viewModel {
            tried += it
            throw CancellationException()
        }
        viewModel.ask(deletion(1, 2))
        viewModel.confirm()
        waitForDeleting()

        assertEquals(listOf(1L), tried)
        assertEquals(null, viewModel.uiState.first { it.overview != null }.deleting)
    }

    @Test
    fun `progress is shown and nothing else can be asked meanwhile`() = runTest {
        val finish = CompletableDeferred<Unit>()
        val viewModel = viewModel { if (it == 2L) finish.await() }
        viewModel.ask(deletion(1, 2))
        viewModel.confirm()
        viewModel.uiState.first { it.deleting == DeleteProgress(1, 2) }
        viewModel.ask(deletion(3))
        finish.complete(Unit)

        assertEquals(null, viewModel.uiState.first { it.overview != null && it.deleting == null }.confirmation)
    }

    @Test
    fun `free space is read again after deleting`() = runTest {
        var free = 100L
        val viewModel = viewModel(freeBytes = { free }) { free += 50 }
        viewModel.refreshFreeSpace()
        viewModel.uiState.first { it.freeBytes == 100L }
        viewModel.ask(deletion(1, 2))
        viewModel.confirm()

        assertEquals(200L, viewModel.uiState.first { it.freeBytes != 100L }.freeBytes)
    }

    @Test
    fun `unreadable free space is left out`() = runTest {
        val viewModel = viewModel(freeBytes = { throw IOException() }) {}
        viewModel.refreshFreeSpace()
        testScheduler.advanceUntilIdle()

        assertEquals(null, viewModel.uiState.first { it.overview != null }.freeBytes)
    }

    private fun episode(number: Long) = DownloadRecord(
        id = number,
        spec = DownloadSpec(
            Platform.PINEDRAMA, "https://x/$number", "s", MediaKind.VIDEO, "Drama - Episode $number", "Drama", "Drama - E00$number", null, true,
        ),
        status = DownloadStatus.DONE,
        progress = null,
        error = null,
        media = StoredMedia(
            "content://$number", true, 1_000_000, "video/mp4", MediaMeta(Platform.PINEDRAMA, MediaKind.VIDEO, "Drama", "E$number", "mp4"),
        ),
        createdAt = number,
    )
}
