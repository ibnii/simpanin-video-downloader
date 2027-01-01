package com.downloader.app.download

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.MediaStorage
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** What is really on the phone. A gallery or file manager deletes files without the app hearing of it. */
class Library(
    private val scope: CoroutineScope,
    private val repository: DownloadRepository,
    private val storage: MediaStorage,
) {
    /** Download id to the address where its file is missing. */
    private val gone = MutableStateFlow<Map<Long, String>>(emptyMap())
    private var checking: Job? = null

    /**
     * Newest first, without the finished downloads whose file is gone: those count as not downloaded. Their records
     * stay in the repository, because the file comes back when the user takes it out of the trash.
     */
    val records: Flow<List<DownloadRecord>> = combine(repository.observeAll(), gone) { all, gone ->
        if (gone.isEmpty()) all else all.filterNot { it.isIn(gone) }
    }

    /** Newest first, with every download. Finished ones whose file is gone have no media. */
    val history: Flow<List<DownloadRecord>> = combine(repository.observeAll(), gone) { all, gone ->
        if (gone.isEmpty()) all else all.map { if (it.isIn(gone)) it.copy(media = null) else it }
    }

    private fun DownloadRecord.isIn(gone: Map<Long, String>) = media != null && gone[id] == media.uri

    /** Looking for a file and noting the answer happen as one step, so an older answer never replaces a newer one. */
    private val looking = ConcurrentHashMap<Long, Mutex>()

    /** As in [records], but as it is right now. */
    suspend fun current(): List<DownloadRecord> {
        val all = repository.getAll()
        val gone = gone.value
        return if (gone.isEmpty()) all else all.filterNot { it.isIn(gone) }
    }

    /** Looks for every file again. Called from the main thread whenever a screen comes back to the front. */
    fun check() {
        checking?.cancel()
        checking = scope.launch { check(repository.getAll()) }
    }

    /** Looks for the files of [records]. Each look waits for Android's gallery, so a few go at once. */
    suspend fun check(records: List<DownloadRecord>) = coroutineScope {
        val slots = Semaphore(PARALLEL_LOOKS)
        records.filter { it.media != null }.forEach { record -> launch { slots.withPermit { isGone(record) } } }
    }

    /** Looks for the file of [id] right now. Also true without a finished download. */
    suspend fun isGone(id: Long): Boolean = repository.get(id)?.let { isGone(it) } ?: true

    /** As above, for a [record] that was just read. */
    suspend fun isGone(record: DownloadRecord): Boolean {
        val media = record.media ?: return true
        return looking.getOrPut(record.id) { Mutex() }.withLock {
            storage.isGone(media).also { isGone -> gone.update { if (isGone) it + (record.id to media.uri) else it - record.id } }
        }
    }

    private companion object {
        const val PARALLEL_LOOKS = 4
    }
}
