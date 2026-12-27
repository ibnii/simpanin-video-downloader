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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Downloads queued records until none are left. */
class DownloadRunner(
    private val repository: DownloadRepository,
    private val storage: MediaStorage,
    private val extractors: List<MediaExtractor>,
    private val workRoot: File,
) {
    private val active = ConcurrentHashMap<Long, Job>()

    /** Stops running downloads; their records must already be marked as canceled. */
    fun stop(ids: List<Long>) = ids.forEach { active[it]?.cancel() }

    suspend fun runQueue(platforms: Set<Platform>, parallelism: Int = 2) = coroutineScope {
        repeat(parallelism) {
            launch {
                while (true) {
                    val record = repository.claimNext(platforms) ?: break
                    // A child job, so that stopping one download leaves this loop running.
                    val job = launch { runOne(record) }
                    active[record.id] = job
                    // Covers a cancellation that arrived between claiming and registering the job.
                    if (repository.get(record.id)?.status != DownloadStatus.RUNNING) job.cancel()
                    job.join()
                    active.remove(record.id)
                }
            }
        }
    }

    private suspend fun runOne(record: DownloadRecord) {
        val spec = record.spec
        val workDir = File(workRoot, record.id.toString())
        try {
            val extractor = extractors.first { spec.platform in it.platforms }
            val file = retryWhenOffline {
                workDir.deleteRecursively()
                if (!workDir.mkdirs()) throw DownloadException(DownloadError.STORAGE_FULL, "Cannot create $workDir")
                reportingProgress(record.id) { report -> extractor.download(spec, workDir, report) }
            }
            val meta = MediaMeta(spec.platform, spec.kind, spec.folder, spec.fileName, file.extension.lowercase())
            val media = storage.save(file, meta, spec.toGallery)
            withContext(NonCancellable) {
                if (!repository.markDone(record.id, media)) storage.delete(media)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                // Still RUNNING means the system stopped the work, not the user: put it back in the queue.
                if (repository.get(record.id)?.status == DownloadStatus.RUNNING) {
                    repository.cancel(listOf(record.id))
                    repository.retry(listOf(record.id))
                }
            }
            throw e
        } catch (e: DownloadException) {
            repository.markFailed(record.id, e.error)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // One broken download must not stop the rest of the queue.
            android.util.Log.e("DownloadRunner", "Download ${record.id} failed", e)
            repository.markFailed(record.id, DownloadError.UNKNOWN)
        } finally {
            workDir.deleteRecursively()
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
