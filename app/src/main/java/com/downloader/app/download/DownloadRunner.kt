package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.extractor.retryWhenOffline
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Downloads queued records until none are left. */
class DownloadRunner(
    private val repository: DownloadRepository,
    private val storage: MediaStorage,
    private val extractors: List<MediaExtractor>,
    private val workRoot: File,
    /** Hears of every failure the user gets to see, before the record says so. */
    private val onFailure: (Long, Throwable) -> Unit = { _, _ -> },
) {
    /** The current attempt of each record, until it has ended completely. */
    private val active = ConcurrentHashMap<Long, Job>()
    private val queues = ConcurrentHashMap<Set<Platform>, Mutex>()

    /**
     * Stops running downloads, and deletes what the others left behind; their records must already be marked as
     * canceled, and must not be queued again before this returns.
     */
    fun stop(ids: List<Long>) = ids.forEach { id ->
        val job = active[id]
        // A running download deletes its own folder once nothing writes to it anymore.
        if (job != null) job.cancel() else folderOf(id).deleteRecursively()
    }

    /** Deletes what a previous process left behind, except for downloads that continue by themselves. */
    suspend fun deleteLeftovers() {
        val continuing = repository.getAll()
            .filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }
            .map { folderOf(it.id) }
            .toSet()
        workRoot.listFiles()?.filter { it !in continuing }?.forEach(File::deleteRecursively)
    }

    /**
     * Runs until no record of [platforms] is queued or running. Waits first until an earlier call for the same
     * [platforms] has ended, including the cleanup of its downloads.
     */
    suspend fun runQueue(platforms: Set<Platform>, parallelism: Int = 2) {
        queues.getOrPut(platforms) { Mutex() }.withLock {
            // Nothing of these platforms runs before and after this, so whatever is still RUNNING was stopped by the system.
            repository.requeueInterrupted(platforms)
            try {
                coroutineScope { downloadAll(platforms, parallelism) }
            } finally {
                withContext(NonCancellable) { repository.requeueInterrupted(platforms) }
            }
        }
    }

    private suspend fun CoroutineScope.downloadAll(platforms: Set<Platform>, parallelism: Int) {
        fun List<DownloadRecord>.haveQueued() = any { it.status == DownloadStatus.QUEUED && it.spec.platform in platforms }
        val running = MutableStateFlow(0)
        while (true) {
            running.first { it < parallelism }
            val record = repository.claimNext(platforms)
            if (record != null) {
                running.update { it + 1 }
                start(record).invokeOnCompletion { running.update { it - 1 } }
            } else if (running.value == 0) {
                break
            } else {
                // The list may still show the download that was just claimed, so a waiting one is looked up again.
                combine(repository.observeAll(), running) { all, count -> all.haveQueued() to count }
                    .first { (isQueued, count) -> count == 0 || isQueued && repository.getAll().haveQueued() }
            }
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private suspend fun CoroutineScope.start(record: DownloadRecord): Job {
        // The user canceled this record and tries it again while the first attempt still cleans up.
        active[record.id]?.join()
        val queue = this
        // Atomic, because an attempt that is canceled before it starts still has to delete its folder.
        val job = launch(start = CoroutineStart.ATOMIC) { runOne(record, queue) }
        active[record.id] = job
        job.invokeOnCompletion { active.remove(record.id, job) }
        // Covers a cancellation that arrived between claiming and registering the job.
        if (repository.get(record.id)?.status != DownloadStatus.RUNNING) job.cancel()
        return job
    }

    private fun folderOf(id: Long) = File(workRoot, id.toString())

    private suspend fun runOne(record: DownloadRecord, queue: CoroutineScope) {
        val spec = record.spec
        val workDir = folderOf(record.id)
        var isOffline = false
        try {
            currentCoroutineContext().ensureActive()
            val extractor = extractors.first { spec.platform in it.platforms }
            val file = retryWhenOffline {
                if (!workDir.isDirectory && !workDir.mkdirs()) {
                    throw DownloadException(DownloadError.STORAGE_FULL, "Cannot create $workDir")
                }
                reportingProgress(record.id) { report -> extractor.download(spec, workDir, report) }
            }
            val meta = MediaMeta(spec.platform, spec.kind, spec.folder, spec.fileName, file.extension.lowercase())
            val media = storage.save(file, meta, spec.toGallery)
            withContext(NonCancellable) {
                var isRecorded = false
                try {
                    isRecorded = repository.markDone(record.id, media)
                } finally {
                    if (!isRecorded) storage.delete(media)
                }
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // Rethrows a cancellation. A stopped download can also end with another exception, but it did not fail.
            currentCoroutineContext().ensureActive()
            // One broken download must not stop the rest of the queue.
            val error = if (e is DownloadException) e.error else DownloadError.UNKNOWN
            if (e !is DownloadException) android.util.Log.e("DownloadRunner", "Download ${record.id} failed", e)
            // First, because a full disk would also refuse to save the error.
            if (error != DownloadError.NO_INTERNET) workDir.deleteRecursively()
            onFailure(record.id, e)
            isOffline = repository.markFailed(record.id, error) && error == DownloadError.NO_INTERNET
        } finally {
            withContext(NonCancellable) {
                // RUNNING alone is no proof: after a quick retry it can belong to the next attempt of this record.
                val isInterrupted = !queue.isActive && repository.get(record.id)?.status == DownloadStatus.RUNNING
                // The next attempt continues what is in the folder.
                if (!isOffline && !isInterrupted) workDir.deleteRecursively()
            }
        }
    }

    private suspend fun <T> reportingProgress(id: Long, block: suspend ((Int?) -> Unit) -> T): T = coroutineScope {
        val updates = Channel<Int?>(Channel.CONFLATED)
        val writer = launch {
            var written: Int? = -1
            for (value in updates) {
                if (value != written) repository.setProgress(id, value)
                written = value
            }
        }
        try {
            block { updates.trySend(it) }
        } finally {
            updates.close()
            writer.cancel()
        }
    }
}
