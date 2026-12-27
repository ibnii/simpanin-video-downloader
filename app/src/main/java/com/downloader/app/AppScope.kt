package com.downloader.app

import android.database.SQLException
import java.io.IOException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Work that outlives the screens. Settings or downloads that cannot be written, mostly because the storage is full, go
 * to [onStorageFailure] instead of closing the app. Any other error is a bug and still closes it.
 */
internal fun appScope(onStorageFailure: (Throwable) -> Unit) = CoroutineScope(
    SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error ->
        if (error is IOException || error is SQLException) {
            onStorageFailure(error)
        } else {
            val thread = Thread.currentThread()
            thread.uncaughtExceptionHandler?.uncaughtException(thread, error)
        }
    },
)
