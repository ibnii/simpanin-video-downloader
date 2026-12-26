package com.downloader.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["status", "createdAt", "id"]),
        Index(value = ["createdAt", "id"]),
    ],
)
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val platform: String,
    val sourceUrl: String,
    val selector: String,
    val kind: String,
    val title: String,
    val folder: String?,
    val fileName: String,
    val thumbnailUrl: String?,
    val toGallery: Boolean,
    val status: String,
    val progress: Int?,
    val error: String?,
    val mediaUri: String?,
    val mediaInGallery: Boolean?,
    val mediaSizeBytes: Long?,
    val mediaMimeType: String?,
    val mediaPlatform: String?,
    val mediaKind: String?,
    val mediaFolder: String?,
    val mediaFileName: String?,
    val mediaExtension: String?,
    val createdAt: Long,
)

internal fun DownloadSpec.toEntity(createdAt: Long): DownloadEntity = DownloadEntity(
    platform = platform.name,
    sourceUrl = sourceUrl,
    selector = selector,
    kind = kind.name,
    title = title,
    folder = folder,
    fileName = fileName,
    thumbnailUrl = thumbnailUrl,
    toGallery = toGallery,
    status = DownloadStatus.QUEUED.name,
    progress = null,
    error = null,
    mediaUri = null,
    mediaInGallery = null,
    mediaSizeBytes = null,
    mediaMimeType = null,
    mediaPlatform = null,
    mediaKind = null,
    mediaFolder = null,
    mediaFileName = null,
    mediaExtension = null,
    createdAt = createdAt,
)

internal fun DownloadEntity.toRecord(): DownloadRecord {
    val parsedStatus = DownloadStatus.valueOf(status)
    return DownloadRecord(
        id = id,
        spec = DownloadSpec(
            platform = Platform.valueOf(platform),
            sourceUrl = sourceUrl,
            selector = selector,
            kind = MediaKind.valueOf(kind),
            title = title,
            folder = folder,
            fileName = fileName,
            thumbnailUrl = thumbnailUrl,
            toGallery = toGallery,
        ),
        status = parsedStatus,
        progress = progress,
        error = error?.let(DownloadError::valueOf),
        media = if (parsedStatus == DownloadStatus.DONE) toStoredMedia() else null,
        createdAt = createdAt,
    )
}

private fun DownloadEntity.toStoredMedia(): StoredMedia? {
    val uri = mediaUri ?: return null
    val inGallery = mediaInGallery ?: return null
    val sizeBytes = mediaSizeBytes ?: return null
    val mimeType = mediaMimeType ?: return null
    val savedPlatform = mediaPlatform ?: return null
    val savedKind = mediaKind ?: return null
    val savedFileName = mediaFileName ?: return null
    val extension = mediaExtension ?: return null
    return StoredMedia(
        uri = uri,
        inGallery = inGallery,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        meta = MediaMeta(
            platform = Platform.valueOf(savedPlatform),
            kind = MediaKind.valueOf(savedKind),
            folder = mediaFolder,
            fileName = savedFileName,
            extension = extension,
        ),
    )
}
