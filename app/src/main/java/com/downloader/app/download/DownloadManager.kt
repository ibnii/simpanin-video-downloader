package com.downloader.app.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.SettingsRepository
import kotlinx.coroutines.flow.first

/** The one entry point the screens use to change downloads. */
class DownloadManager(
    context: Context,
    private val repository: DownloadRepository,
    private val storage: MediaStorage,
    private val settings: SettingsRepository,
    private val runner: DownloadRunner,
) {
    private val work = WorkManager.getInstance(context)

    suspend fun enqueue(specs: List<DownloadSpec>) {
        if (specs.isEmpty()) return
        repository.enqueue(specs)
        schedule(specs.map { it.platform in DownloadWorker.LOCAL_PLATFORMS }.toSet())
    }

    suspend fun cancel(ids: List<Long>) {
        repository.cancel(ids)
        runner.stop(ids)
    }

    suspend fun retry(ids: List<Long>) {
        repository.retry(ids)
        schedule(setOf(true, false))
    }

    /** Deletes the record and its file. */
    suspend fun delete(id: Long) {
        cancel(listOf(id))
        repository.get(id)?.media?.let { storage.delete(it) }
        repository.delete(id)
    }

    suspend fun move(id: Long, toGallery: Boolean) {
        val media = repository.get(id)?.media ?: return
        repository.updateMedia(id, storage.move(media, toGallery))
    }

    /** Continues what was left when the app was closed. */
    suspend fun resume() {
        val waiting = repository.observeAll().first().filter { it.status == DownloadStatus.QUEUED }
        schedule(waiting.map { it.spec.platform in DownloadWorker.LOCAL_PLATFORMS }.toSet())
    }

    /** Running downloads go back to the queue and wait for a network that fits the new setting. */
    suspend fun applyNetworkSetting() = schedule(setOf(false), ExistingWorkPolicy.REPLACE)

    private suspend fun schedule(
        kinds: Set<Boolean>,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE,
    ) = kinds.forEach { local ->
        val network = when {
            local -> NetworkType.NOT_REQUIRED
            settings.settings.first().wifiOnly -> NetworkType.UNMETERED
            else -> NetworkType.CONNECTED
        }
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_LOCAL to local))
            .setConstraints(Constraints(requiredNetworkType = network))
            .build()
        work.enqueueUniqueWork(if (local) "downloads-local" else "downloads", policy, request)
    }
}
