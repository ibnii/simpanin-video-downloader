package com.downloader.app.ui.downloads

import com.downloader.app.core.MediaStorage
import com.downloader.app.download.FakeDownloads
import com.downloader.app.download.stored
import com.downloader.app.finish
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
class MissingFilesTest {
    private val downloads = FakeDownloads()
    private var checks = 0

    private val main = StandardTestDispatcher()
    private var opened: DownloadsViewModel? = null

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() {
        opened?.finish(main.scheduler)
        Dispatchers.resetMain()
    }

    /** Only the file "here" exists. */
    private fun TestScope.viewModel(): DownloadsViewModel {
        val storage = Proxy.newProxyInstance(MediaStorage::class.java.classLoader, arrayOf(MediaStorage::class.java)) { _, method, args ->
            if (method.name == "exists") args[0] == stored("here") else error(method.name)
        } as MediaStorage
        return DownloadsViewModel(
            repository = downloads,
            present = downloads.observeAll().map { all -> all.filter { it.media?.uri == "here" } },
            history = downloads.observeAll().map { all -> all.map { if (it.media?.uri == "here") it else it.copy(media = null) } },
            storage = storage,
            appScope = backgroundScope,
            onCancel = {}, onRetry = {}, onDelete = {}, onMove = { _, _ -> }, onFileMissing = { checks++ },
        ).also { opened = it }
    }

    @Test
    fun `Koleksi leaves out missing files and Riwayat keeps them without a file`() = runTest {
        downloads.addDone(1, "here")
        downloads.addDone(2, "gone")
        val viewModel = viewModel()

        assertEquals(1, viewModel.collection.filterNotNull().first().single().entries.size)
        val listed = viewModel.uiState.first { !it.isLoading }.feed.items.filterIsInstance<DownloadListItem.Record>().map { it.record }
        assertEquals(mapOf(1L to false, 2L to true), listed.associate { it.id to it.isFileGone })
    }

    @Test
    fun `opening a missing file looks for all files again`() = runTest {
        val viewModel = viewModel()
        viewModel.openMedia(stored("gone"))

        assertEquals(DownloadsEvent.Message("File sudah tidak ada di HP ini"), viewModel.events.first())
        assertEquals(1, checks)
    }

    @Test
    fun `opening a file that is there needs no check`() = runTest {
        val viewModel = viewModel()
        viewModel.openMedia(stored("here"))

        assertEquals(DownloadsEvent.Open(stored("here")), viewModel.events.first())
        assertEquals(0, checks)
    }
}
