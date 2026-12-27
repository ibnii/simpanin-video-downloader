package com.downloader.app.download

import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.StoredMedia
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Puts [copy] in the place of [original]. The record points to the copy before the original goes, so the file is
 * never lost halfway. Returns false if the user deleted or moved the original in the meantime. Throws, with
 * everything as it was, if the original cannot be deleted.
 */
internal suspend fun swapFile(
    repository: DownloadRepository,
    storage: MediaStorage,
    id: Long,
    original: StoredMedia,
    copy: StoredMedia,
): Boolean = withContext(NonCancellable) {
    if (repository.get(id)?.media != original) {
        storage.delete(copy)
        return@withContext false
    }
    try {
        repository.updateMedia(id, copy)
        storage.delete(original)
    } catch (e: Exception) {
        // In this order, so that the record never points to a deleted copy.
        repository.updateMedia(id, original)
        storage.delete(copy)
        throw e
    }
    true
}
