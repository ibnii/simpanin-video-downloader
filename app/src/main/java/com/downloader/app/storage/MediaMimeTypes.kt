package com.downloader.app.storage

import android.webkit.MimeTypeMap
import java.util.Locale

internal object MediaMimeTypes {
    private const val DEFAULT_MIME_TYPE = "application/octet-stream"

    private val knownTypes = mapOf(
        "mp4" to "video/mp4",
        "webm" to "video/webm",
        "mkv" to "video/x-matroska",
        "mov" to "video/quicktime",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "heic" to "image/heic",
        "gif" to "image/gif",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "opus" to "audio/opus",
        "ogg" to "audio/ogg",
    )

    fun normalizeExtension(extension: String): String =
        extension.trim().trimStart('.').lowercase(Locale.ROOT)

    fun fromExtension(extension: String): String {
        val normalized = normalizeExtension(extension)
        if (normalized.isEmpty()) return DEFAULT_MIME_TYPE
        knownTypes[normalized]?.let { return it }
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(normalized) ?: DEFAULT_MIME_TYPE
    }
}
