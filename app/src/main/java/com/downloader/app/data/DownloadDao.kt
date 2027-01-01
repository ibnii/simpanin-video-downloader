package com.downloader.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC, id DESC")
    suspend fun getAll(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert
    suspend fun insertAll(entities: List<DownloadEntity>): List<Long>

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' AND platform IN (:platforms) ORDER BY createdAt ASC, id ASC LIMIT 1")
    suspend fun findOldestQueued(platforms: List<String>): DownloadEntity?

    @Query("UPDATE downloads SET status = 'RUNNING' WHERE id = :id AND status = 'QUEUED'")
    suspend fun markRunning(id: Long): Int

    @Query("SELECT id FROM downloads WHERE status = 'RUNNING'")
    suspend fun findRunningIds(): List<Long>

    @Query(
        """
        UPDATE downloads SET
            status = 'DONE',
            progress = 100,
            error = NULL,
            mediaUri = :uri,
            mediaInGallery = :inGallery,
            mediaSizeBytes = :sizeBytes,
            mediaMimeType = :mimeType,
            mediaPlatform = :platform,
            mediaKind = :kind,
            mediaFolder = :folder,
            mediaFileName = :fileName,
            mediaExtension = :extension
        WHERE id = :id AND status = 'RUNNING'
        """,
    )
    suspend fun markDone(
        id: Long,
        uri: String,
        inGallery: Boolean,
        sizeBytes: Long,
        mimeType: String,
        platform: String,
        kind: String,
        folder: String?,
        fileName: String,
        extension: String,
    ): Int

    @Query("UPDATE downloads SET status = 'FAILED', error = :error WHERE id = :id AND status = 'RUNNING'")
    suspend fun markFailed(id: Long, error: String): Int

    @Query("UPDATE downloads SET status = 'CANCELED' WHERE id IN (:ids) AND status IN ('QUEUED', 'RUNNING')")
    suspend fun cancel(ids: List<Long>): Int

    @Query(
        """
        UPDATE downloads SET
            status = 'QUEUED',
            progress = NULL,
            error = NULL,
            mediaUri = NULL,
            mediaInGallery = NULL,
            mediaSizeBytes = NULL,
            mediaMimeType = NULL,
            mediaPlatform = NULL,
            mediaKind = NULL,
            mediaFolder = NULL,
            mediaFileName = NULL,
            mediaExtension = NULL
        WHERE id IN (:ids) AND status IN ('FAILED', 'CANCELED')
        """,
    )
    suspend fun retry(ids: List<Long>): Int

    @Query("UPDATE downloads SET status = 'QUEUED', progress = NULL, error = NULL WHERE status = 'RUNNING' AND platform IN (:platforms)")
    suspend fun requeueInterrupted(platforms: List<String>): Int

    @Query(
        """
        UPDATE downloads SET
            mediaUri = :uri,
            mediaInGallery = :inGallery,
            mediaSizeBytes = :sizeBytes,
            mediaMimeType = :mimeType,
            mediaPlatform = :platform,
            mediaKind = :kind,
            mediaFolder = :folder,
            mediaFileName = :fileName,
            mediaExtension = :extension
        WHERE id = :id AND status = 'DONE'
        """,
    )
    suspend fun updateMedia(
        id: Long,
        uri: String,
        inGallery: Boolean,
        sizeBytes: Long,
        mimeType: String,
        platform: String,
        kind: String,
        folder: String?,
        fileName: String,
        extension: String,
    ): Int

    @Query("DELETE FROM downloads WHERE mediaUri = :uri AND id != :id")
    suspend fun deleteOthersAt(uri: String, id: Long): Int

    @Query(
        """
        DELETE FROM downloads WHERE mediaUri IS NOT NULL
            AND id NOT IN (SELECT MAX(id) FROM downloads WHERE mediaUri IS NOT NULL GROUP BY mediaUri)
        """,
    )
    suspend fun deleteOlderOfSameFile(): Int

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long): Int
}
