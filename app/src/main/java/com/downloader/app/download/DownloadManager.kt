package com.downloader.app.download

import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.core.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The one entry point the screens use to change downloads. */
class DownloadManager(
    private val repository: DownloadRepository,
    private val storage: MediaStorage,
    private val settings: SettingsRepository,
    private val runner: DownloadRunner,
    private val round: DownloadRound = DownloadRound(),
    private val startWork: (isLocal: Boolean, NetworkType, ExistingWorkPolicy) -> Unit,
) {
    /** Keeps a retry from starting a new attempt while [cancel] is still stopping the old one. */
    private val changes = Mutex()

    /** Returns the ids of the new downloads, in the order of [specs]. */
    suspend fun enqueue(specs: List<DownloadSpec>): List<Long> {
        if (specs.isEmpty()) return emptyList()
        val ids = repository.enqueue(specs)
        round.add(ids)
        schedule(specs.map { it.platform in DownloadWorker.LOCAL_PLATFORMS }.toSet())
        return ids
    }

    /** Downloads [spec] instead of [id], unless that one just finished: then both are kept. */
    suspend fun replace(id: Long, spec: DownloadSpec): Long {
        cancel(listOf(id))
        if (repository.get(id)?.status != DownloadStatus.DONE) repository.delete(id)
        return enqueue(listOf(spec)).first()
    }

    suspend fun cancel(ids: List<Long>) = changes.withLock {
        repository.cancel(ids)
        withContext(Dispatchers.IO) { runner.stop(ids) }
    }

    /** Everything of [platforms] that is running or waiting. */
    suspend fun cancelAll(platforms: Set<Platform>) =
        cancel(repository.getAll().filter { it.status.isActive && it.spec.platform in platforms }.map { it.id })

    suspend fun retry(ids: List<Long>) {
        changes.withLock { repository.retry(ids) }
        round.add(ids)
        schedule(setOf(true, false))
    }

    /** Deletes the record and its file. Throws and keeps the record if the file cannot be deleted. */
    suspend fun delete(id: Long) {
        cancel(listOf(id))
        repository.get(id)?.media?.let { storage.delete(it) }
        repository.delete(id)
    }

    suspend fun move(id: Long, toGallery: Boolean) {
        val media = repository.get(id)?.media ?: return
        if (media.inGallery != toGallery) swapFile(repository, storage, id, media, storage.copy(media, toGallery))
    }

    /** Continues what was left when the app was closed. */
    suspend fun resume() {
        val waiting = repository.getAll().filter { it.status == DownloadStatus.QUEUED }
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
        startWork(local, network, policy)
    }
}
