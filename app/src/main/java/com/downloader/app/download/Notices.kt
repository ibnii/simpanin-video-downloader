package com.downloader.app.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.downloader.app.MainActivity
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.link.parseLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** With a [link], opening the notification goes to the choice for it. */
internal data class Notice(val title: String, val text: String?, val link: String? = null)

/** Null when nothing was saved and nothing failed, for example because the user canceled everything. */
internal fun resultNotice(ended: List<DownloadRecord>): Notice? {
    val saved = ended.count { it.status == DownloadStatus.DONE }
    val failed = ended.size - saved
    return when {
        ended.isEmpty() -> null
        ended.size == 1 -> Notice(if (saved == 1) "Tersimpan" else "Gagal diunduh", ended.single().spec.title)
        else -> Notice(
            title = listOfNotNull("$saved tersimpan".takeIf { saved > 0 }, "$failed gagal".takeIf { failed > 0 }).joinToString(),
            text = ended.map { it.spec.folder }.distinct().singleOrNull(),
        )
    }
}

internal fun choiceNotice(waiting: List<PendingLink>): Notice? = when (waiting.size) {
    0 -> null
    1 -> waiting.single().let { entry ->
        (entry.state as? LinkState.Choosing)?.media?.let { media ->
            val title = when (media) {
                is ResolvedMedia.Single -> "Pilih kualitas"
                is ResolvedMedia.Series -> "Pilih episode"
                is ResolvedMedia.Playlist -> "Pilih video"
                is ResolvedMedia.Gallery -> "Pilih foto atau video"
            }
            // Not every address that was cleaned up can be read as a pasted link again.
            val link = listOf(entry.link.url, media.sourceUrl).firstOrNull { url -> parseLink(url)?.let(entry::isFor) == true }
            Notice(title, media.title, link)
        }
    }
    // Stays true when the app is closed in the meantime, which forgets the links.
    else -> Notice("${waiting.size} link selesai dibaca", "Buka untuk memilih. Jika tidak ada di daftar, bagikan lagi linknya.")
}

/** Links that began to wait for a choice while the app was out of sight. */
internal class UnseenChoices {
    private var seen = emptySet<Long>()

    fun update(pending: List<PendingLink>, isAppVisible: Boolean): List<PendingLink> {
        val waiting = pending.filter { it.state is LinkState.Choosing }
        if (isAppVisible) seen = waiting.mapTo(mutableSetOf()) { it.id }
        return waiting.filter { it.id !in seen }
    }
}

/** Opens the tabs exactly as the app icon does, or as sharing [link] does. */
internal fun openAppIntent(context: Context, link: String? = null): PendingIntent = PendingIntent.getActivity(
    context,
    // Extras alone do not tell two pending intents apart.
    if (link == null) 0 else 1,
    MainActivity.openIntent(context, link),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** Notifications about what happened while the app was out of sight. They go once it is opened. */
class Notices(private val context: Context, private val isAppVisible: StateFlow<Boolean>) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    internal fun showResult(isLocal: Boolean, ended: List<DownloadRecord>) {
        val notice = resultNotice(ended) ?: return
        if (isAppVisible.value) return
        val id = if (isLocal) LOCAL_RESULT_ID else RESULT_ID
        show(id, RESULT_CHANNEL, "Hasil unduhan", notice)
        // Opened in the meantime, when there was nothing to remove yet.
        if (isAppVisible.value) manager.cancel(id)
    }

    /** Never returns. */
    internal suspend fun follow(pending: Flow<List<PendingLink>>) {
        val unseen = UnseenChoices()
        var wasShown = false
        combine(pending, isAppVisible) { links, isVisible ->
            if (isVisible) {
                manager.cancel(RESULT_ID)
                manager.cancel(LOCAL_RESULT_ID)
                manager.cancel(CHOICE_ID)
            }
            choiceNotice(unseen.update(links, isVisible))
        }.distinctUntilChanged().collect { notice ->
            when {
                notice == null -> {
                    manager.cancel(CHOICES_ID)
                    // One from an earlier process can stay: it brings its link along, while the list of links is gone.
                    if (wasShown) manager.cancel(CHOICE_ID)
                }
                notice.link != null -> {
                    manager.cancel(CHOICES_ID)
                    show(CHOICE_ID, CHOICE_CHANNEL, CHOICE_CHANNEL_NAME, notice)
                }
                else -> {
                    manager.cancel(CHOICE_ID)
                    show(CHOICES_ID, CHOICE_CHANNEL, CHOICE_CHANNEL_NAME, notice)
                }
            }
            if (notice != null) wasShown = true
        }
    }

    private fun show(id: Int, channel: String, channelName: String, notice: Notice) {
        manager.createNotificationChannel(NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(
            id,
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(notice.title)
                .setContentText(notice.text)
                .setContentIntent(openAppIntent(context, notice.link))
                .setAutoCancel(true)
                .build(),
        )
    }

    internal companion object {
        private const val PROGRESS_ID = 1
        private const val LOCAL_PROGRESS_ID = 2
        const val RESULT_ID = 3
        const val LOCAL_RESULT_ID = 4

        /** For one link, which the notification brings along. */
        const val CHOICE_ID = 5

        /** For links that are only in the list. */
        const val CHOICES_ID = 6
        private const val RESULT_CHANNEL = "results"
        private const val CHOICE_CHANNEL = "choices"
        private const val CHOICE_CHANNEL_NAME = "Link menunggu pilihan"

        /** The notification a worker shows while it downloads. */
        fun progressId(isLocal: Boolean): Int = if (isLocal) LOCAL_PROGRESS_ID else PROGRESS_ID
    }
}
