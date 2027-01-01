package com.downloader.app.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.downloader.app.DownloaderApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Does nothing itself. Android freezes an app that is out of sight and has no work, and reading a link of YouTube takes
 * longer than that. Started by a new process it ends right away, because links do not outlive one.
 */
class ReadingWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        isReading((applicationContext as DownloaderApp).container.links.pending).first { !it }
        return Result.success()
    }

    companion object {
        /** Never returns. */
        internal suspend fun follow(context: Context, pending: Flow<List<PendingLink>>) = isReading(pending).collect { isReading ->
            if (isReading) {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "reading", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<ReadingWorker>().build(),
                )
            }
        }

        private fun isReading(pending: Flow<List<PendingLink>>): Flow<Boolean> =
            pending.map { all -> all.any { it.state is LinkState.Reading } }.distinctUntilChanged()
    }
}
