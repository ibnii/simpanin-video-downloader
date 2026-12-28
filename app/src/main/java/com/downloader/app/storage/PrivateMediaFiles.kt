package com.downloader.app.storage

import android.content.Context
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.OutputStream

internal class PrivateMediaFiles(private val context: Context) : FileFolder(context) {

    suspend fun write(
        meta: MediaMeta,
        mimeType: String,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        val mediaRoot = File(context.getExternalFilesDir(null) ?: context.filesDir, MEDIA_DIR_NAME)
        hideFromGallery(mediaRoot)
        val saved = saveFile(mediaRoot, meta, writer)
        return StoredMedia(uriOf(saved.file).toString(), inGallery = false, saved.sizeBytes, mimeType, meta)
    }

    override fun rootNamed(pathName: String): File? = when (pathName) {
        EXTERNAL_PATH_NAME -> context.getExternalFilesDir(null)
        INTERNAL_PATH_NAME -> context.filesDir
        else -> null
    }?.let { File(it, MEDIA_DIR_NAME) }

    override suspend fun deleteLeftovers() =
        cleanUpEach(listOf(EXTERNAL_PATH_NAME, INTERNAL_PATH_NAME)) { name -> rootNamed(name)?.let { deleteLeftoversBelow(it) } }

    private companion object {
        const val MEDIA_DIR_NAME = "media"
        const val EXTERNAL_PATH_NAME = "external_media"
        const val INTERNAL_PATH_NAME = "internal_media"
    }
}
