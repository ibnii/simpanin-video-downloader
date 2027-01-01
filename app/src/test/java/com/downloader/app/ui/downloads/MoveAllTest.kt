package com.downloader.app.ui.downloads

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.MediaStorage
import com.downloader.app.finish
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
class MoveAllTest {
    private val main = StandardTestDispatcher()
    private var opened: DownloadsViewModel? = null

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() {
        opened?.finish(main.scheduler)
        Dispatchers.resetMain()
    }

    private inline fun <reified T> stub(crossinline answer: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> answer(method.name) } as T

    private fun TestScope.viewModel(onDelete: suspend (Long) -> Unit = {}, onMove: suspend (Long, Boolean) -> Unit) = DownloadsViewModel(
        repository = stub<DownloadRepository> { if (it == "observeAll") flowOf(emptyList<DownloadRecord>()) else error(it) },
        present = flowOf(emptyList()),
        history = flowOf(emptyList()),
        storage = stub<MediaStorage> { error(it) },
        appScope = backgroundScope,
        onCancel = {}, onRetry = {}, onDelete = onDelete, onMove = onMove, onFileMissing = {},
    ).also { opened = it }

    @Test
    fun `files are moved one at a time`() = runTest {
        val running = AtomicInteger()
        var most = 0
        val moved = mutableListOf<Long>()
        viewModel { id, _ ->
            most = maxOf(most, running.incrementAndGet())
            delay(5)
            moved += id
            running.decrementAndGet()
        }.moveAll(listOf(1, 2, 3), toGallery = true)
        testScheduler.runCurrent()
        backgroundScope.coroutineContext.job.children.toList().joinAll()

        assertEquals(listOf(1L, 2L, 3L), moved)
        assertEquals(1, most)
    }

    @Test
    fun `one failure does not stop the rest and is reported once`() = runTest {
        val moved = mutableListOf<Long>()
        val viewModel = viewModel { id, _ ->
            if (id < 3) throw DownloadException(DownloadError.STORAGE_FULL, "full")
            moved += id
        }
        viewModel.moveAll(listOf(1, 2, 3), toGallery = true)

        assertEquals(
            DownloadsEvent.Moved(listOf(3), toGallery = true, failed = 2, error = DownloadError.STORAGE_FULL),
            viewModel.events.first(),
        )
        assertEquals(listOf(3L), moved)
    }

    @Test
    fun `when nothing could be moved only the failure is reported`() = runTest {
        val viewModel = viewModel { _, _ -> throw DownloadException(DownloadError.STORAGE_FULL, "full") }
        viewModel.moveAll(listOf(1, 2), toGallery = false)

        val message = viewModel.events.first() as DownloadsEvent.Message
        assertEquals(true, message.text.startsWith("2 file gagal dipindahkan."))
    }

    @Test
    fun `files that could not be deleted are reported once`() = runTest {
        val deleted = mutableListOf<Long>()
        val viewModel = viewModel(onDelete = { if (it < 3) throw IOException() else deleted += it }) { _, _ -> }
        viewModel.requestClearSection(DownloadSection.ATTENTION, listOf(1, 2, 3))
        viewModel.confirmDelete()

        val message = viewModel.events.first() as DownloadsEvent.Message
        assertEquals(true, message.text.startsWith("2 file belum terhapus."))
        assertEquals(listOf(3L), deleted)
    }

    @Test
    fun `Koleksi hears of moving files and questions without Riwayat`() = runTest {
        val finish = CompletableDeferred<Unit>()
        val viewModel = viewModel { _, _ -> finish.await() }
        viewModel.move(1, toGallery = true)
        viewModel.requestClearSection(DownloadSection.CANCELED, listOf(2))

        assertEquals(setOf(1L), viewModel.movingIds.value)
        assertEquals(DeleteConfirmation.Section(DownloadSection.CANCELED, listOf(2)), viewModel.deleteConfirmation.value)

        viewModel.dismissDeleteDialog()
        finish.complete(Unit)
        assertEquals(null, viewModel.deleteConfirmation.value)
        assertEquals(emptySet<Long>(), viewModel.movingIds.first { it.isEmpty() })
    }

    @Test
    fun `a file that is moved back stays marked when the others are done`() = runTest {
        val second = CompletableDeferred<Unit>()
        val back = CompletableDeferred<Unit>()
        val viewModel = viewModel { id, toGallery -> if (!toGallery) back.await() else if (id == 2L) second.await() }
        viewModel.moveAll(listOf(1, 2), toGallery = true)
        viewModel.movingIds.first { it == setOf(2L) }
        viewModel.move(1, toGallery = false)
        second.complete(Unit)

        assertEquals(setOf(1L), viewModel.movingIds.first { 2L !in it })
        testScheduler.runCurrent()
        assertEquals(setOf(1L), viewModel.movingIds.value)
        back.complete(Unit)
    }
}
