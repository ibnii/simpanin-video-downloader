package com.downloader.app.download

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.downloader.app.DownloaderApp
import com.downloader.app.R
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val isLocal = inputData.getBoolean(KEY_LOCAL, false)
    private val notificationId = Notices.progressId(isLocal)

    override suspend fun doWork(): Result {
        val container = (applicationContext as DownloaderApp).container
        container.ready.join()
        showForeground()
        val platforms = platforms(isLocal)

        // A replaced worker may still be stopping, and must not remove the notification of this one.
        notificationLocks.getOrPut(notificationId) { Mutex() }.withLock {
            try {
                // Also those that were already waiting when the app started.
                container.round.add(
                    container.downloads.getAll().filter { it.status.isActive && it.spec.platform in platforms }.map { it.id },
                )
                coroutineScope {
                    val updates = launch { showProgress(container.downloads, platforms) }
                    container.runner.runQueue(platforms)
                    updates.cancel()
                }
                container.notices.showResult(isLocal, container.round.finish(platforms, container.downloads))
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // Mostly a full disk. The downloads are in the queue again, and a failed worker would leave them there.
                Log.e("DownloadWorker", "The queue stopped", e)
                return Result.retry()
            } finally {
                // WorkManager removes it only together with a foreground service, which Android may have refused.
                notifications.cancel(notificationId)
            }
        }
        return Result.success()
    }

    private suspend fun showProgress(downloads: DownloadRepository, platforms: Set<Platform>) = downloads.observeAll()
        .map { all ->
            val mine = all.filter { it.spec.platform in platforms }
            val running = mine.filter { it.status == DownloadStatus.RUNNING }
            Triple(running.size + mine.count { it.status == DownloadStatus.QUEUED }, running.firstOrNull()?.spec?.title, running.firstOrNull()?.progress)
        }
        .distinctUntilChanged()
        .conflate()
        .collect { (remaining, title, progress) ->
            if (remaining > 0) notifications.notify(notificationId, notification(remaining, title, progress))
            delay(700)
        }

    override suspend fun getForegroundInfo() =
        ForegroundInfo(notificationId, notification(1, null, null), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    private suspend fun showForeground() {
        try {
            setForeground(getForegroundInfo())
        } catch (e: IllegalStateException) {
            // Android refuses this when the work resumes in the background; it then runs as ordinary work.
            if (Build.VERSION.SDK_INT >= 31 && e !is ForegroundServiceStartNotAllowedException) throw e
        }
    }

    private fun notification(remaining: Int, title: String?, progress: Int?): Notification {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Unduhan", NotificationManager.IMPORTANCE_LOW),
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(if (remaining > 1) "Mengunduh, $remaining tersisa" else "Mengunduh")
            .setContentText(title)
            .setProgress(100, progress ?: 0, progress == null)
            .setContentIntent(openAppIntent(applicationContext))
            .addAction(0, if (remaining > 1) "Batalkan semua" else "Batalkan", CancelReceiver.intent(applicationContext, isLocal))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val KEY_LOCAL = "local"
        private const val CHANNEL = "downloads"
        private val notificationLocks = ConcurrentHashMap<Int, Mutex>()

        /** Copied from this phone, so they run without a network. */
        val LOCAL_PLATFORMS = setOf(Platform.WHATSAPP)

        /** What the local worker or the other one downloads. */
        fun platforms(isLocal: Boolean): Set<Platform> =
            if (isLocal) LOCAL_PLATFORMS else Platform.entries.toSet() - LOCAL_PLATFORMS

        fun start(context: Context, isLocal: Boolean, network: NetworkType, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_LOCAL to isLocal))
                .setConstraints(Constraints(requiredNetworkType = network))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(if (isLocal) "downloads-local" else "downloads", policy, request)
        }
    }
}
