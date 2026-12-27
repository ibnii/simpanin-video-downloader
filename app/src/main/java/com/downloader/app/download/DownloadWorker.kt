package com.downloader.app.download

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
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
import com.downloader.app.MainActivity
import com.downloader.app.R
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class DownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val notificationId = if (inputData.getBoolean(KEY_LOCAL, false)) 2 else 1

    override suspend fun doWork(): Result = coroutineScope {
        val container = (applicationContext as DownloaderApp).container
        container.ready.join()
        showForeground()
        val local = inputData.getBoolean(KEY_LOCAL, false)
        val platforms = if (local) LOCAL_PLATFORMS else Platform.entries.toSet() - LOCAL_PLATFORMS

        val updates = launch {
            container.downloads.observeAll()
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
        }
        container.runner.runQueue(platforms)
        updates.cancel()
        Result.success()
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
        val open = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(if (remaining > 1) "Mengunduh, $remaining tersisa" else "Mengunduh")
            .setContentText(title)
            .setProgress(100, progress ?: 0, progress == null)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val KEY_LOCAL = "local"
        private const val CHANNEL = "downloads"

        /** Copied from this phone, so they run without a network. */
        val LOCAL_PLATFORMS = setOf(Platform.WHATSAPP)

        fun start(context: Context, isLocal: Boolean, network: NetworkType, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_LOCAL to isLocal))
                .setConstraints(Constraints(requiredNetworkType = network))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(if (isLocal) "downloads-local" else "downloads", policy, request)
        }
    }
}
