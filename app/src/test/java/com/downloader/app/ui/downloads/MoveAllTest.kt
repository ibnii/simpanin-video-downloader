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

        val message = viewModel.events.first() as DownloadsEvent.Message
        assertEquals(true, message.text.startsWith("2 file gagal dipindahkan."))
        assertEquals(listOf(3L), moved)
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
}
