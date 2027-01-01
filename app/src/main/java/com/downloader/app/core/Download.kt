package com.downloader.app.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Everything needed to run one download later, even after the app was restarted. */
data class DownloadSpec(
    val platform: Platform,
    val sourceUrl: String,
    /** Opaque choice made on the resolve screen: format, photo index, or "collectionId:videoId" for an episode. */
    val selector: String,
    val kind: MediaKind,
    val title: String,
    /** Sub-folder such as a drama title, or null. Not sanitized yet. */
    val folder: String?,
    /** File name without extension. Not sanitized yet. */
    val fileName: String,
    val thumbnailUrl: String?,
    val toGallery: Boolean,
) {
    /** Kept, because lists are sorted by it again for every percent of a download, and searching the names is slow. */
    val episodeNumber: Int? by lazy(LazyThreadSafetyMode.PUBLICATION) { findEpisodeNumber(fileName, title) }
}

enum class DownloadStatus { QUEUED, RUNNING, DONE, FAILED, CANCELED }

enum class DownloadError {
    UNSUPPORTED_LINK, PRIVATE, LOGIN_REQUIRED, REGION_BLOCKED, EPISODE_LOCKED, NOT_FOUND,

    /** A broadcast that is still going on or has not started. Once it is over it is an ordinary video. */
    LIVE_STREAM,
    RATE_LIMITED, NO_INTERNET, STORAGE_FULL, UNKNOWN,
}

class DownloadException(
    val error: DownloadError,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

data class DownloadRecord(
    val id: Long,
    val spec: DownloadSpec,
    val status: DownloadStatus,
    /** 0..100, or null while the size is unknown. */
    val progress: Int?,
    val error: DownloadError?,
    /** Present only when [status] is [DownloadStatus.DONE]. */
    val media: StoredMedia?,
    val createdAt: Long,
)

interface DownloadRepository {
    /** Newest first. What it hands over first may be a moment old, so decisions after a change use [getAll]. */
    fun observeAll(): Flow<List<DownloadRecord>>

    /** Newest first, as it is right now. */
    suspend fun getAll(): List<DownloadRecord> = observeAll().first()
    suspend fun get(id: Long): DownloadRecord?

    /** Adds the specs as QUEUED, in order, in one transaction. Returns their ids in the same order. */
    suspend fun enqueue(specs: List<DownloadSpec>): List<Long>

    /** Atomically moves the oldest QUEUED record of [platforms] to RUNNING and returns it, or null if there is none. */
    suspend fun claimNext(platforms: Set<Platform>): DownloadRecord?

    /** Changes progress only while the record is RUNNING. */
    suspend fun setProgress(id: Long, progress: Int?)

    /**
     * RUNNING -> DONE. Returns false, changing nothing, if the record is no longer RUNNING.
     *
     * Saving never overwrites a file, so another record with the same address lost its file outside the app. That
     * record is deleted: deleting it later would take the new file along.
     */
    suspend fun markDone(id: Long, media: StoredMedia): Boolean

    /** RUNNING -> FAILED. Returns false, changing nothing, if the record is no longer RUNNING. */
    suspend fun markFailed(id: Long, error: DownloadError): Boolean

    /** QUEUED or RUNNING -> CANCELED. */
    suspend fun cancel(ids: List<Long>)

    /** FAILED or CANCELED -> QUEUED, clearing progress and error. */
    suspend fun retry(ids: List<Long>)

    /** RUNNING -> QUEUED, in one step, for the records of [platforms] whose download was stopped by the system. */
    suspend fun requeueInterrupted(platforms: Set<Platform> = Platform.entries.toSet())

    /** Replaces the stored file of a DONE record after it moved. Another record with the same address goes, as in [markDone]. */
    suspend fun updateMedia(id: Long, media: StoredMedia)
    suspend fun delete(id: Long)
}
