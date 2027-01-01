package com.downloader.app.ui.downloads

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.WaitReason
import com.downloader.app.download.FakeDownloads
import com.downloader.app.download.spec
import com.downloader.app.download.stored
import com.downloader.app.finish
import com.downloader.app.ui.common.message
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FileActionsTest {
    private val downloads = FakeDownloads()
    private val main = StandardTestDispatcher()
    private var opened: DownloadsViewModel? = null
    private var checks = 0

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() {
        opened?.finish(main.scheduler)
        Dispatchers.resetMain()
    }

    /** Every file exists, except "gone". */
    private fun TestScope.viewModel(onCancel: suspend (List<Long>) -> Unit = downloads::cancel): DownloadsViewModel {
        val storage = Proxy.newProxyInstance(MediaStorage::class.java.classLoader, arrayOf(MediaStorage::class.java)) { _, method, args ->
            if (method.name == "exists") (args[0] as StoredMedia).uri != "gone" else error(method.name)
        } as MediaStorage
        return DownloadsViewModel(
            repository = downloads,
            present = downloads.observeAll(),
            history = downloads.observeAll(),
            storage = storage,
            appScope = backgroundScope,
            onCancel = onCancel, onRetry = {}, onDelete = {}, onMove = { _, _ -> }, onFileMissing = { checks++ },
        ).also { opened = it }
    }

    @Test
    fun `canceling one download offers to start it again`() = runTest {
        val id = downloads.enqueue(listOf(spec())).single()
        val viewModel = viewModel()
        viewModel.cancel(listOf(id))

        assertEquals(DownloadsEvent.Canceled(id), viewModel.events.first())
    }

    @Test
    fun `a download that finished just before is not called canceled`() = runTest {
        downloads.addDone(1, "here")
        val viewModel = viewModel()
        viewModel.cancel(listOf(1))
        viewModel.cancel(downloads.enqueue(listOf(spec())))

        assertEquals(DownloadsEvent.Canceled(2), viewModel.events.first())
        assertEquals(listOf(DownloadStatus.DONE, DownloadStatus.CANCELED), downloads.statuses())
    }

    @Test
    fun `leaving the gallery is reported`() = runTest {
        val viewModel = viewModel()
        viewModel.move(1, toGallery = false)

        assertEquals(DownloadsEvent.Moved(listOf(1), toGallery = false), viewModel.events.first())
    }

    @Test
    fun `files that were moved together are reported together`() = runTest {
        val viewModel = viewModel()
        viewModel.moveAll(listOf(1, 2), toGallery = true)

        assertEquals(DownloadsEvent.Moved(listOf(1, 2), toGallery = true), viewModel.events.first())
    }

    @Test
    fun `what moved and what did not are told in one message`() {
        fun message(count: Int, toGallery: Boolean, failed: Int) = movedMessage(
            DownloadsEvent.Moved(List(count) { it + 1L }, toGallery, failed, DownloadError.STORAGE_FULL.takeIf { failed > 0 }),
            "Akibatnya",
        )
        val reason = DownloadError.STORAGE_FULL.message()

        assertEquals("Dikeluarkan dari galeri. Akibatnya", message(1, toGallery = false, failed = 0))
        assertEquals(
            "3 file dikeluarkan dari galeri. Akibatnya. 2 file gagal dipindahkan. $reason",
            message(3, toGallery = false, failed = 2),
        )
        assertEquals("1 file dipindahkan ke galeri. 2 file gagal dipindahkan. $reason", message(1, toGallery = true, failed = 2))
    }

    @Test
    fun `a second press while the first is checked opens nothing more`() = runTest {
        val viewModel = viewModel()
        viewModel.openMedia(stored("a"))
        viewModel.openMedia(stored("b"))
        assertEquals(DownloadsEvent.Open(stored("a")), viewModel.events.first())
        testScheduler.advanceUntilIdle()

        viewModel.openMedia(stored("c"))
        assertEquals(DownloadsEvent.Open(stored("c")), viewModel.events.first())
    }

    @Test
    fun `only one file is opened until the user is back or nothing came of it`() {
        var now = 0L
        val gate = OpenGate { now }
        assertFalse(gate.tryPass(isResumed = false))
        assertTrue(gate.tryPass(isResumed = true))
        now = 300
        assertFalse(gate.tryPass(isResumed = true))
        gate.reset()
        assertTrue(gate.tryPass(isResumed = true))
        now = 1_300
        assertTrue(gate.tryPass(isResumed = true))
    }

    @Test
    fun `missing files are left out of what is shared`() = runTest {
        val viewModel = viewModel()
        viewModel.shareAll(listOf(stored("a"), stored("gone"), stored("b")))

        assertEquals(DownloadsEvent.Message("1 file sudah tidak ada di HP ini, jadi tidak ikut dibagikan"), viewModel.events.first())
        assertEquals(DownloadsEvent.ShareAll(listOf(stored("a"), stored("b"))), viewModel.events.first())
        assertEquals(1, checks)
    }

    @Test
    fun `too many files are not shared at all`() = runTest {
        val viewModel = viewModel()
        viewModel.shareAll(List(MAX_SHARED + 1) { stored("$it") })

        assertEquals(DownloadsEvent.Message("Paling banyak 100 file sekali bagikan. Kurangi pilihannya."), viewModel.events.first())
    }

    @Test
    fun `files of different kinds are shared with a type that fits all`() {
        assertEquals("video/mp4", commonMimeType(listOf("video/mp4", "video/mp4")))
        assertEquals("video/*", commonMimeType(listOf("video/mp4", "video/webm")))
        assertEquals("*/*", commonMimeType(listOf("video/mp4", "image/jpeg")))
    }

    @Test
    fun `a queued download says what it waits for`() = runTest {
        downloads.enqueue(listOf(spec(), spec(Platform.WHATSAPP)))
        val waiting = downloads.observeAll().value.map { recordDetail(it, isMoving = false, WaitReason.WIFI) }

        assertEquals(listOf("Menunggu Wi-Fi", "Menunggu giliran"), waiting)
    }
}
