package com.downloader.app.data

import androidx.room.Room
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SharedDownloadsTest {
    private val reads = AtomicInteger()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .setQueryCallback({ sql, _ -> if (sql.startsWith("SELECT * FROM downloads ORDER")) reads.incrementAndGet() }, Runnable::run)
        .build()
    private val repository = RoomDownloadRepository(database, scope)

    @After
    fun close() {
        scope.cancel()
        database.close()
    }

    private fun spec(url: String) = DownloadSpec(Platform.TIKTOK, url, "s", MediaKind.VIDEO, "t", null, "f", null, true)

    @Test
    fun `one change is read once for everyone who watches`() = runBlocking {
        val sizes = List(5) { MutableStateFlow(-1) }
        val watchers = sizes.map { size -> launch(Dispatchers.Default) { repository.observeAll().collect { size.value = it.size } } }
        suspend fun awaitAll(count: Int) = withTimeout(10_000) { sizes.forEach { size -> size.first { it == count } } }
        awaitAll(0)
        val before = reads.get()

        repository.enqueue(listOf(spec("a")))
        awaitAll(1)

        assertEquals(1, reads.get() - before)
        watchers.forEach { it.cancelAndJoin() }
    }

    @Test
    fun `asking directly never gives an older answer`() = runBlocking {
        val watcher = launch(Dispatchers.Default) { repository.observeAll().collect {} }
        repeat(30) { index ->
            repository.enqueue(listOf(spec("$index")))
            assertEquals(index + 1, repository.getAll().size)
        }
        val running = checkNotNull(repository.claimNext(setOf(Platform.TIKTOK)))
        repository.setProgress(running.id, 40)
        assertEquals(40, repository.getAll().single { it.status == DownloadStatus.RUNNING }.progress)
        watcher.cancelAndJoin()
    }
}
