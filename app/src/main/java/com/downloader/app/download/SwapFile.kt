package com.downloader.app.download

import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.StoredMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Puts [copy] in the place of [original]. The record points to the copy before the original goes, so the file is
 * never lost halfway. Returns false if the user deleted or moved the original in the meantime.
 *
 * If deleting the original fails and it is known to be still there, the record goes back to it, the copy is deleted
 * and the error is thrown. If the original is gone or cannot be checked, the copy stays in its place and the result
 * is true. A file that the record points to is never deleted, even if the record cannot be changed back.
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
    var isRecordMoved = false
    try {
        repository.updateMedia(id, copy)
        isRecordMoved = true
        storage.delete(original)
    } catch (e: Exception) {
        if (storage.exists(original)) {
            e.suppressing { repository.updateMedia(id, original) }
            // Either update may have failed, so only the record itself tells whether it still needs the copy.
            e.suppressing { if (repository.get(id)?.media?.uri != copy.uri) storage.delete(copy) }
            throw e
        }
        // Also the answer when the storage cannot tell, so the copy may be the only file left.
        if (!isRecordMoved || e is CancellationException) throw e
    }
    true
}

/** Runs [step] without letting its error hide this one. */
private inline fun Exception.suppressing(step: () -> Unit) {
    try {
        step()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e !== this) addSuppressed(e)
    }
}
