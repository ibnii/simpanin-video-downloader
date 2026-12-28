package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

fun spec(platform: Platform = Platform.TIKTOK, url: String = "u", inGallery: Boolean = true) =
    DownloadSpec(platform, url, "s", MediaKind.VIDEO, "t", null, "f", null, inGallery)

fun stored(uri: String, inGallery: Boolean = true) =
    StoredMedia(uri, inGallery, 1, "video/mp4", MediaMeta(Platform.TIKTOK, MediaKind.VIDEO, null, "f", "mp4"))

/** Follows the rules in [DownloadRepository] without a database. */
class FakeDownloads : DownloadRepository {
    private val all = MutableStateFlow(emptyList<DownloadRecord>())

    fun uris() = all.value.map { it.media?.uri }
    fun statuses() = all.value.map { it.status }
    fun addDone(id: Long, uri: String, inGallery: Boolean = true) = all.update {
        it + DownloadRecord(id, spec(inGallery = inGallery), DownloadStatus.DONE, null, null, stored(uri, inGallery), id)
    }

    override fun observeAll() = all
    override suspend fun get(id: Long) = all.value.firstOrNull { it.id == id }

    override suspend fun enqueue(specs: List<DownloadSpec>): List<Long> = specs.map { spec ->
        val id = (all.value.maxOfOrNull { it.id } ?: 0L) + 1
        all.update { it + DownloadRecord(id, spec, DownloadStatus.QUEUED, null, null, null, id) }
        id
    }

    override suspend fun claimNext(platforms: Set<Platform>): DownloadRecord? {
        val next = all.value.firstOrNull { it.status == DownloadStatus.QUEUED && it.spec.platform in platforms } ?: return null
        change(next.id, DownloadStatus.QUEUED) { it.copy(status = DownloadStatus.RUNNING) }
        return get(next.id)
    }

    override suspend fun setProgress(id: Long, progress: Int?) {
        change(id, DownloadStatus.RUNNING) { it.copy(progress = progress) }
    }

    override suspend fun markDone(id: Long, media: StoredMedia) =
        change(id, DownloadStatus.RUNNING) { it.copy(status = DownloadStatus.DONE, media = media) }
            .also { if (it) deleteOthersAt(media.uri, id) }

    override suspend fun markFailed(id: Long, error: DownloadError) =
        change(id, DownloadStatus.RUNNING) { it.copy(status = DownloadStatus.FAILED, error = error) }

    override suspend fun cancel(ids: List<Long>) = ids.forEach { id ->
        change(id, DownloadStatus.QUEUED, DownloadStatus.RUNNING) { it.copy(status = DownloadStatus.CANCELED) }
    }

    override suspend fun retry(ids: List<Long>) = ids.forEach { id ->
        change(id, DownloadStatus.FAILED, DownloadStatus.CANCELED) {
            it.copy(status = DownloadStatus.QUEUED, progress = null, error = null)
        }
    }

    override suspend fun requeueInterrupted(platforms: Set<Platform>) = all.value.filter { it.spec.platform in platforms }.forEach { record ->
        change(record.id, DownloadStatus.RUNNING) { it.copy(status = DownloadStatus.QUEUED, progress = null) }
    }

    override suspend fun updateMedia(id: Long, media: StoredMedia) {
        if (change(id, DownloadStatus.DONE) { it.copy(media = media) }) deleteOthersAt(media.uri, id)
    }

    override suspend fun delete(id: Long) = all.update { list -> list.filter { it.id != id } }

    private fun deleteOthersAt(uri: String, id: Long) = all.update { list -> list.filter { it.id == id || it.media?.uri != uri } }

    private fun change(id: Long, vararg from: DownloadStatus, edit: (DownloadRecord) -> DownloadRecord): Boolean {
        if (all.value.none { it.id == id && it.status in from }) return false
        all.update { list -> list.map { if (it.id == id) edit(it) else it } }
        return true
    }
}
