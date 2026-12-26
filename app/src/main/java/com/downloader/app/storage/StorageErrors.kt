package com.downloader.app.storage

import android.system.ErrnoException
import android.system.OsConstants
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import java.util.Collections
import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException

internal fun Throwable.isStorageFull(): Boolean {
    val visited = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    var current: Throwable? = this
    while (current != null && visited.add(current)) {
        if (current is ErrnoException && current.errno == OsConstants.ENOSPC) {
            return true
        }
        current = current.cause
    }
    return false
}

internal fun mapStorageError(error: Throwable): Throwable {
    if (error is CancellationException || error is DownloadException) return error
    if (error.isStorageFull()) {
        return DownloadException(
            error = DownloadError.STORAGE_FULL,
            message = "Penyimpanan tidak cukup.",
            cause = error,
        )
    }
    return error
}
