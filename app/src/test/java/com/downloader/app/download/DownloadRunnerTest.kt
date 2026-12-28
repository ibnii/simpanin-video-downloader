package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadRunnerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val nothing = emptyList<String>()
    private val downloads = FakeDownloads()
    private val attempts = mutableListOf<String>()

    /** What each attempt found in its folder. */
    private val leftovers = mutableListOf<List<String>>()

    /** Links that were downloaded by two attempts at the same time. */
    private val overlaps = mutableListOf<String>()
    private val current = mutableSetOf<String>()
    private val durations = mutableMapOf<String, Long>()
    private var cleanupDuration = 0L
    private var error: DownloadError? = null
    private var errorWhenStopped: DownloadError? = null

    private val extractor = object : MediaExtractor {
        override val platforms = setOf(Platform.TIKTOK, Platform.WHATSAPP)
        override suspend fun resolve(link: ParsedLink) = error("Unused")
        override suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File {
            val url = spec.sourceUrl
            attempts += url
            leftovers.add(workDir.list().orEmpty().toList())
            if (!current.add(url)) overlaps += url
            try {
                val file = File(workDir, "media.mp4").apply { writeText("x") }
                delay(durations[url] ?: 0L)
                error?.let { throw DownloadException(it, "test") }
                return file
            } catch (e: CancellationException) {
                withContext(NonCancellable) { delay(cleanupDuration) }
                errorWhenStopped?.let { throw DownloadException(it, "test") }
                throw e
            } finally {
                current -= url
            }
        }
    }
    private val deleted = mutableListOf<String>()
    private var saves = 0
    private val storage = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(MediaStorage::class.java)) { _, method, arguments ->
        when (method.name) {
            "save" -> stored("saved ${++saves}")
            "delete" -> deleted.add((arguments[0] as StoredMedia).uri).let { }
            else -> error(method.name)
        }
    } as MediaStorage

    private fun runner(repository: DownloadRepository = downloads) =
        DownloadRunner(repository, storage, listOf(extractor), folder.root)
    private fun TestScope.runQueue(
        runner: DownloadRunner = runner(),
        parallelism: Int = 1,
        platform: Platform = Platform.TIKTOK,
    ) = launch { runner.runQueue(setOf(platform), parallelism) }
    private fun folders() = folder.root.list().orEmpty().toList()

    @Test
    fun `a lost connection is tried again until it works`() = runTest {
        downloads.enqueue(listOf(spec(url = "a"), spec(url = "b")))
        error = DownloadError.NO_INTERNET
        val job = runQueue()
        runCurrent()
        assertEquals(listOf(DownloadStatus.RUNNING, DownloadStatus.QUEUED), downloads.statuses())

        error = null
        job.join()
        assertEquals(listOf("a", "a", "b"), attempts)
        assertEquals("the second attempt continues the first", listOf(nothing, listOf("media.mp4"), nothing), leftovers)
        assertEquals(listOf(DownloadStatus.DONE, DownloadStatus.DONE), downloads.statuses())
        assertEquals(nothing, folders())
    }

    @Test
    fun `a connection that never works fails in the end`() = runTest {
        downloads.enqueue(listOf(spec()))
        error = DownloadError.NO_INTERNET
        runQueue().join()

        assertEquals(DownloadError.NO_INTERNET, downloads.get(1)?.error)
        assertEquals(5, attempts.size)
        assertEquals("trying again continues it", listOf("1"), folders())
    }

    @Test
    fun `other errors are not tried again`() = runTest {
        downloads.enqueue(listOf(spec()))
        error = DownloadError.PRIVATE
        runQueue().join()

        assertEquals(DownloadError.PRIVATE, downloads.get(1)?.error)
        assertEquals(1, attempts.size)
        assertEquals(nothing, folders())
    }

    @Test
    fun `work stopped by the system while waiting goes back to the queue`() = runTest {
        downloads.enqueue(listOf(spec()))
        error = DownloadError.NO_INTERNET
        val job = runQueue()
        advanceTimeBy(1_000)
        job.cancelAndJoin()

        assertEquals(listOf(DownloadStatus.QUEUED), downloads.statuses())

        error = null
        runQueue().join()
        assertEquals(listOf(nothing, listOf("media.mp4")), leftovers)
        assertEquals(listOf(DownloadStatus.DONE), downloads.statuses())
    }

    @Test
    fun `the user can cancel while it waits`() = runTest {
        downloads.enqueue(listOf(spec(url = "a"), spec(url = "b")))
        error = DownloadError.NO_INTERNET
        val runner = runner()
        val job = runQueue(runner)
        advanceTimeBy(1_000)
        error = null
        downloads.cancel(listOf(1))
        runner.stop(listOf(1))
        job.join()

        assertEquals(listOf(DownloadStatus.CANCELED, DownloadStatus.DONE), downloads.statuses())
        assertEquals(listOf("a", "b"), attempts)
        assertEquals(nothing, folders())
    }

    @Test
    fun `a link added during a long download starts at once`() = runTest {
        durations += mapOf("a" to 10_000L, "b" to 1_000L, "c" to 1_000L)
        downloads.enqueue(listOf(spec(url = "a")))
        val job = runQueue(parallelism = 2)
        runCurrent()

        downloads.enqueue(listOf(spec(url = "b"), spec(url = "c")))
        runCurrent()
        assertEquals(listOf(DownloadStatus.RUNNING, DownloadStatus.RUNNING, DownloadStatus.QUEUED), downloads.statuses())

        advanceTimeBy(1_001)
        assertEquals(listOf(DownloadStatus.RUNNING, DownloadStatus.DONE, DownloadStatus.RUNNING), downloads.statuses())

        advanceUntilIdle()
        assertEquals(List(3) { DownloadStatus.DONE }, downloads.statuses())
        assertTrue(job.isCompleted)
    }

    @Test
    fun `a new queue waits until the stopped one has put its download back`() = runTest {
        durations["a"] = 10_000
        cleanupDuration = 1_000
        downloads.enqueue(listOf(spec(url = "a")))
        val runner = runner()
        val stopped = runQueue(runner)
        runCurrent()

        stopped.cancel()
        val next = runQueue(runner)
        advanceTimeBy(1_001)
        assertEquals(listOf(DownloadStatus.RUNNING), downloads.statuses())

        advanceUntilIdle()
        assertEquals(listOf(DownloadStatus.DONE), downloads.statuses())
        assertEquals(listOf("a", "a"), attempts)
        assertEquals(nothing, overlaps)
        assertTrue(next.isCompleted)
    }

    @Test
    fun `queues of different platforms do not wait for each other`() = runTest {
        durations["a"] = 10_000
        downloads.enqueue(listOf(spec(url = "a"), spec(Platform.WHATSAPP, "b")))
        val runner = runner()
        runQueue(runner)
        runQueue(runner, platform = Platform.WHATSAPP)
        runCurrent()

        assertEquals(listOf(DownloadStatus.RUNNING, DownloadStatus.DONE), downloads.statuses())
    }

    @Test
    fun `a quick retry waits for the canceled attempt and runs once`() = runTest {
        durations += mapOf("a" to 10_000L, "b" to 500L)
        cleanupDuration = 1_000
        downloads.enqueue(listOf(spec(url = "a"), spec(url = "b")))
        val runner = runner()
        runQueue(runner, parallelism = 2)
        runCurrent()

        downloads.cancel(listOf(1))
        runner.stop(listOf(1))
        downloads.retry(listOf(1))
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "a"), attempts)
        assertEquals(nothing, overlaps)
        assertEquals("canceling starts over", List(3) { nothing }, leftovers)
        assertEquals(listOf(DownloadStatus.DONE, DownloadStatus.DONE), downloads.statuses())
        assertEquals(nothing, folders())
    }

    @Test
    fun `a retry that still waits goes back to the queue when the system stops the work`() = runTest {
        durations["a"] = 10_000
        cleanupDuration = 1_000
        downloads.enqueue(listOf(spec(url = "a")))
        val runner = runner()
        val job = runQueue(runner, parallelism = 2)
        runCurrent()
        downloads.cancel(listOf(1))
        runner.stop(listOf(1))
        downloads.retry(listOf(1))
        runCurrent()
        job.cancelAndJoin()

        assertEquals(listOf(DownloadStatus.QUEUED), downloads.statuses())
        assertEquals(listOf("a"), attempts)
    }

    @Test
    fun `a download that answers a stop with an error did not fail`() = runTest {
        durations["a"] = 10_000
        errorWhenStopped = DownloadError.UNKNOWN
        downloads.enqueue(listOf(spec(url = "a")))
        val job = runQueue()
        runCurrent()
        job.cancelAndJoin()

        assertEquals(listOf(DownloadStatus.QUEUED), downloads.statuses())
        assertNull(downloads.get(1)?.error)
        assertEquals(listOf("1"), folders())
    }

    @Test
    fun `a download deleted while it runs leaves nothing behind`() = runTest {
        durations["a"] = 10_000
        cleanupDuration = 1_000
        downloads.enqueue(listOf(spec(url = "a")))
        val runner = runner()
        val job = runQueue(runner)
        runCurrent()
        downloads.cancel(listOf(1))
        runner.stop(listOf(1))
        downloads.delete(1)
        job.join()

        assertEquals(emptyList<DownloadStatus>(), downloads.statuses())
        assertEquals(nothing, folders())
    }

    @Test
    fun `a download canceled just before it starts leaves nothing behind`() = runTest {
        downloads.enqueue(listOf(spec(url = "a")))
        folder.newFolder("1")
        val canceling = object : DownloadRepository by downloads {
            override suspend fun claimNext(platforms: Set<Platform>) =
                downloads.claimNext(platforms)?.also { downloads.cancel(listOf(it.id)) }
        }
        runQueue(runner(canceling)).join()

        assertEquals(listOf(DownloadStatus.CANCELED), downloads.statuses())
        assertEquals(nothing, attempts)
        assertEquals(nothing, folders())
    }

    @Test
    fun `a full disk is reported after the unfinished file made room for it`() = runTest {
        downloads.enqueue(listOf(spec()))
        error = DownloadError.STORAGE_FULL
        val full = object : DownloadRepository by downloads {
            override suspend fun markFailed(id: Long, error: DownloadError): Boolean {
                if (folders().isNotEmpty()) throw IOException("disk is full")
                return downloads.markFailed(id, error)
            }
        }
        runQueue(runner(full)).join()

        assertEquals(DownloadError.STORAGE_FULL, downloads.get(1)?.error)
    }

    @Test
    fun `a download that lost its worker runs again`() = runTest {
        downloads.enqueue(listOf(spec(url = "a"), spec(Platform.WHATSAPP, "b")))
        downloads.claimNext(setOf(Platform.TIKTOK))
        downloads.claimNext(setOf(Platform.WHATSAPP))
        runQueue().join()

        assertEquals(listOf(DownloadStatus.DONE, DownloadStatus.RUNNING), downloads.statuses())
    }

    @Test
    fun `a saved file that cannot be recorded is deleted again`() = runTest {
        downloads.enqueue(listOf(spec()))
        val broken = object : DownloadRepository by downloads {
            override suspend fun markDone(id: Long, media: StoredMedia): Boolean = throw DownloadException(DownloadError.STORAGE_FULL, "test")
        }
        runQueue(runner(broken)).join()

        assertEquals(listOf("saved 1"), deleted)
        assertEquals(DownloadError.STORAGE_FULL, downloads.get(1)?.error)
    }
}
