package com.downloader.app.whatsapp

import android.os.Build
import com.downloader.app.core.MediaKind
import com.downloader.app.core.StatusItem
import com.downloader.app.core.WhatsAppAccount
import java.util.Locale

internal const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
internal const val DIRECTORY_MIME_TYPE = "vnd.android.document/directory"

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "3gp", "mov", "m4v")
private val EXTENSION_PATTERN = Regex("^[a-z0-9]+$")

internal fun statusDocumentId(statusPath: String): String =
    "primary:${statusPath.trim('/')}"

internal fun matchesStatusDocumentId(
    authority: String?,
    treeDocumentId: String?,
    statusPath: String,
): Boolean {
    if (authority != EXTERNAL_STORAGE_AUTHORITY || treeDocumentId.isNullOrBlank()) {
        return false
    }
    return treeDocumentId.equals(statusDocumentId(statusPath), ignoreCase = true)
}

/** The folder WhatsApp uses on this version of Android. */
internal fun currentStatusPath(account: WhatsAppAccount, sdk: Int): String =
    if (sdk < Build.VERSION_CODES.R) account.oldStatusPath else account.statusPath

internal fun isStatusFolder(authority: String?, treeDocumentId: String?, account: WhatsAppAccount): Boolean =
    matchesStatusDocumentId(authority, treeDocumentId, account.statusPath) ||
        matchesStatusDocumentId(authority, treeDocumentId, account.oldStatusPath)

/** Newest first. A status that was copied to the other folder appears once. */
internal fun mergeStatuses(folders: List<List<StatusItem>>): List<StatusItem> =
    folders.flatten().sortedByDescending { it.modifiedAt }.distinctBy { it.name }

internal fun resolveStatusMediaKind(mimeType: String?, fileName: String?): MediaKind? {
    val trimmedName = fileName?.trim()
    if (trimmedName.equals(".nomedia", ignoreCase = true)) {
        return null
    }

    val normalizedMime = mimeType?.trim()?.lowercase(Locale.ROOT)
    if (!normalizedMime.isNullOrEmpty() && normalizedMime != "application/octet-stream") {
        return when {
            normalizedMime == DIRECTORY_MIME_TYPE -> null
            normalizedMime.startsWith("image/") -> MediaKind.IMAGE
            normalizedMime.startsWith("video/") -> MediaKind.VIDEO
            else -> null
        }
    }

    val extension = trimmedName?.let(::rawExtension) ?: return null
    return when (extension) {
        in IMAGE_EXTENSIONS -> MediaKind.IMAGE
        in VIDEO_EXTENSIONS -> MediaKind.VIDEO
        else -> null
    }
}

internal fun extractExtension(fileName: String?, fallbackKind: MediaKind): String {
    val candidate = fileName?.let(::rawExtension)
    if (candidate != null && EXTENSION_PATTERN.matches(candidate)) {
        return candidate
    }
    return when (fallbackKind) {
        MediaKind.VIDEO -> "mp4"
        MediaKind.IMAGE -> "jpg"
        MediaKind.AUDIO -> "m4a"
    }
}

internal fun computeProgressPercent(bytesCopied: Long, totalBytes: Long): Int? {
    if (totalBytes <= 0L) return null
    return ((bytesCopied * 100L) / totalBytes).toInt().coerceIn(0, 100)
}

private fun rawExtension(name: String): String? {
    val baseName = name.substringAfterLast('/').substringAfterLast('\\')
    val dotIndex = baseName.lastIndexOf('.')
    if (dotIndex <= 0 || dotIndex == baseName.lastIndex) {
        return null
    }
    return baseName.substring(dotIndex + 1).lowercase(Locale.ROOT)
}
