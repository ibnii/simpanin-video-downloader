package com.downloader.app.download

import android.app.Notification
import android.app.NotificationManager
import android.net.Uri
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.downloader.app.DownloaderApp
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.forgetFileRoots
import java.io.InputStream
import java.util.function.Supplier
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = DownloaderApp::class)
class DownloadWorkerTest {
    private val app = RuntimeEnvironment.getApplication() as DownloaderApp
    private val container = app.container
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))

    /** The app looks for waiting downloads when it starts, and must not find the ones of a test. */
    @Before
    fun finishStarting() = runBlocking {
        forgetFileRoots()
        container.scope.coroutineContext.job.children.toList().joinAll()
    }

    @After
    fun tearDown() = runBlocking {
        container.scope.coroutineContext.job.cancelAndJoin()
        container.watchers.coroutineContext.job.cancelAndJoin()
    }

    /** Queues a WhatsApp status whose file is opened by [open]. */
    private fun queueStatus(name: String, open: () -> InputStream): Long {
        val uri = "content://statuses/$name"
        shadowOf(app.contentResolver).registerInputStreamSupplier(Uri.parse(uri), Supplier { open() })
        val status = spec(Platform.WHATSAPP, uri, inGallery = false)
            .copy(selector = "$name.jpg", kind = MediaKind.IMAGE, title = "Status foto", fileName = name)
        return runBlocking { container.downloads.enqueue(listOf(status)).single() }
    }

    private fun runWorker(isLocal: Boolean): ListenableWorker.Result {
        val worker = TestListenableWorkerBuilder.from(app, DownloadWorker::class.java)
            .setInputData(workDataOf("local" to isLocal))
            .build()
        return runBlocking { worker.doWork() }
    }

    private fun record(id: Long) = runBlocking { container.downloads.get(id) }!!

    /** 2 is the notification of the local worker. */
    private fun awaitNotification(): Notification? {
        repeat(1_000) {
            notifications.getNotification(2)?.let { return it }
            Thread.sleep(5)
        }
        return null
    }

    /** 4 is the result of the local worker, which shows because no screen is open here. */
    private fun assertOnlyResult(title: String, text: String?) {
        val extras = notifications.getNotification(4).extras
        assertEquals(title, extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(text, extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(1, notifications.size())
    }

    @Test
    fun `a status is copied and saved, with the progress only meanwhile`() {
        var shown: Notification? = null
        val id = queueStatus("satu") {
            shown = awaitNotification()
            "isi".byteInputStream()
        }

        assertEquals(ListenableWorker.Result.success(), runWorker(isLocal = true))

        val saved = record(id)
        assertEquals(DownloadStatus.DONE, saved.status)
        val content = app.contentResolver.openInputStream(Uri.parse(saved.media!!.uri))!!.use { it.readBytes() }
        assertEquals("isi", content.decodeToString())
        assertEquals("Mengunduh", shown?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(listOf("Batalkan"), shown?.actions?.map { it.title.toString() })
        assertOnlyResult("Tersimpan", "Status foto")
    }

    @Test
    fun `a broken download does not stop the next one`() {
        val broken = queueStatus("rusak") { throw SecurityException("The folder was closed off") }
        val next = queueStatus("berikutnya") { "isi".byteInputStream() }

        assertEquals(ListenableWorker.Result.success(), runWorker(isLocal = true))

        assertEquals(DownloadStatus.FAILED, record(broken).status)
        assertEquals(DownloadError.NOT_FOUND, record(broken).error)
        assertEquals(DownloadStatus.DONE, record(next).status)
        assertTrue(runBlocking { container.storage.exists(record(next).media!!) })
        assertOnlyResult("1 tersimpan, 1 gagal", null)
    }

    @Test
    fun `a worker without work succeeds`() {
        assertEquals(ListenableWorker.Result.success(), runWorker(isLocal = true))
        assertEquals(0, notifications.size())
    }

    @Test
    fun `the network worker leaves statuses alone`() {
        val id = queueStatus("satu") { "isi".byteInputStream() }

        assertEquals(ListenableWorker.Result.success(), runWorker(isLocal = false))

        assertEquals(DownloadStatus.QUEUED, record(id).status)
    }
}
