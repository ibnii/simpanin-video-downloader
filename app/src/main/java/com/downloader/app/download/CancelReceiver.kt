package com.downloader.app.download

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.downloader.app.DownloaderApp
import kotlinx.coroutines.launch

/** The cancel button of the progress notification. */
class CancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as DownloaderApp).container
        val isLocal = intent.getBooleanExtra(KEY_LOCAL, false)
        val pending = goAsync()
        container.scope.launch {
            try {
                container.ready.join()
                container.manager.cancelAll(DownloadWorker.platforms(isLocal))
                // A worker removes its own, but one whose process was killed leaves it behind.
                context.getSystemService(NotificationManager::class.java).cancel(Notices.progressId(isLocal))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val KEY_LOCAL = "local"

        fun intent(context: Context, isLocal: Boolean): PendingIntent = PendingIntent.getBroadcast(
            context,
            // Extras alone do not tell two pending intents apart.
            if (isLocal) 1 else 0,
            Intent(context, CancelReceiver::class.java).putExtra(KEY_LOCAL, isLocal),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
