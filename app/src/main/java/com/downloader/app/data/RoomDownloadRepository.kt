package com.downloader.app.data

import androidx.room.withTransaction
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomDownloadRepository(
    private val database: AppDatabase,
) : DownloadRepository {

    private val dao = database.downloadDao()
    private val runningProgress = RunningProgress()

    override fun observeAll(): Flow<List<DownloadRecord>> =
        runningProgress.applyTo(dao.observeAll().map { entities -> entities.map(DownloadEntity::toRecord) })

    override suspend fun get(id: Long): DownloadRecord? =
        dao.getById(id)?.toRecord()?.let { runningProgress.applyTo(it) }

    override suspend fun enqueue(specs: List<DownloadSpec>): List<Long> {
        if (specs.isEmpty()) return emptyList()
        val createdAt = System.currentTimeMillis()
        return dao.insertAll(specs.map { it.toEntity(createdAt) })
    }

    override suspend fun claimNext(platforms: Set<Platform>): DownloadRecord? = database.withTransaction {
        val next = dao.findOldestQueued(platforms.map(Platform::name)) ?: return@withTransaction null
        if (dao.markRunning(next.id) != 1) return@withTransaction null
        // Before the commit, so that nobody sees the record running with the progress of an earlier attempt.
        runningProgress.start(next.id, dao.findRunningIds())
        dao.getById(next.id)?.toRecord()
    }

    override suspend fun setProgress(id: Long, progress: Int?) {
        runningProgress.set(id, progress)
    }

    override suspend fun markDone(id: Long, media: StoredMedia): Boolean = replacingOthersAt(media.uri, id) {
        dao.markDone(
            id = id,
            uri = media.uri,
            inGallery = media.inGallery,
            sizeBytes = media.sizeBytes,
            mimeType = media.mimeType,
            platform = media.meta.platform.name,
            kind = media.meta.kind.name,
            folder = media.meta.folder,
            fileName = media.meta.fileName,
            extension = media.meta.extension,
        )
    }

    override suspend fun markFailed(id: Long, error: DownloadError): Boolean =
        dao.markFailed(id, error.name) > 0

    override suspend fun cancel(ids: List<Long>) {
        if (ids.isEmpty()) return
        database.withTransaction {
            ids.distinct().chunked(MAX_SQL_IDS).forEach { chunk ->
                dao.cancel(chunk)
            }
        }
    }

    override suspend fun retry(ids: List<Long>) {
        if (ids.isEmpty()) return
        database.withTransaction {
            ids.distinct().chunked(MAX_SQL_IDS).forEach { chunk ->
                dao.retry(chunk)
            }
        }
    }

    override suspend fun requeueInterrupted(platforms: Set<Platform>) {
        dao.requeueInterrupted(platforms.map(Platform::name))
    }

    override suspend fun updateMedia(id: Long, media: StoredMedia) {
        replacingOthersAt(media.uri, id) {
            dao.updateMedia(
                id = id,
                uri = media.uri,
                inGallery = media.inGallery,
                sizeBytes = media.sizeBytes,
                mimeType = media.mimeType,
                platform = media.meta.platform.name,
                kind = media.meta.kind.name,
                folder = media.meta.folder,
                fileName = media.meta.fileName,
                extension = media.meta.extension,
            )
        }
    }

    /** Runs [update] and, if it changed the record [id], deletes the other records at [uri]. */
    private suspend fun replacingOthersAt(uri: String, id: Long, update: suspend () -> Int): Boolean = database.withTransaction {
        val isChanged = update() > 0
        if (isChanged) dao.deleteOthersAt(uri, id)
        isChanged
    }

    /**
     * Up to version 1.6.6 a file that was deleted outside the app and downloaded again left two records of one file.
     * Deleting one of them would take the file of the other along.
     */
    suspend fun deleteOlderOfSameFile() {
        dao.deleteOlderOfSameFile()
    }

    override suspend fun delete(id: Long) {
        dao.delete(id)
    }

    private companion object {
        // Stay below SQLite's 999 bind parameter limit on older Android builds.
        const val MAX_SQL_IDS = 900
    }
}
