package com.downloader.app.data

import android.database.SQLException
import android.util.Log
import androidx.room.withTransaction
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn

/** With [sharingScope], everyone who observes the downloads shares one reading of the table instead of each doing their own. */
class RoomDownloadRepository(
    private val database: AppDatabase,
    sharingScope: CoroutineScope? = null,
) : DownloadRepository {

    private val dao = database.downloadDao()
    private val runningProgress = RunningProgress()

    private val stored: Flow<List<DownloadRecord>> = dao.observeAll()
        .map { entities -> entities.map(DownloadEntity::toRecord) }
        .let { records -> if (sharingScope == null) records else records.sharedIn(sharingScope) }

    private fun Flow<List<DownloadRecord>>.sharedIn(scope: CoroutineScope) = this
        // An error would end the reading for everyone, and nobody could start it again.
        .retryWhen { error, _ ->
            (error is SQLException).also { isPassing ->
                if (isPassing) {
                    Log.w("RoomDownloadRepository", "Could not read the downloads", error)
                    delay(RETRY_MS)
                }
            }
        }
        .shareIn(scope, SharingStarted.WhileSubscribed(KEEP_MS, replayExpirationMillis = 0), replay = 1)

    override fun observeAll(): Flow<List<DownloadRecord>> =
        runningProgress.applyTo(stored)

    override suspend fun getAll(): List<DownloadRecord> = dao.getAll().map { runningProgress.applyTo(it.toRecord()) }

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
        const val RETRY_MS = 1_000L

        /** Survives a rotation and the change from one screen to the next. */
        const val KEEP_MS = 5_000L
    }
}
