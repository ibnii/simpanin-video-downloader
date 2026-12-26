package com.downloader.app.storage

import android.content.Context
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.FileNotFoundException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class AndroidMediaStorage(context: Context) : MediaStorage {
    private val appContext = context.applicationContext
    private val gallery = MediaStoreGallery(appContext)
    private val privateFiles = PrivateMediaFiles(appContext)

    override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean): StoredMedia =
        withContext(Dispatchers.IO) {
            try {
                if (!temp.isFile) {
                    throw FileNotFoundException("Temporary file not found: ${temp.absolutePath}")
                }
                val mimeType = MediaMimeTypes.fromExtension(meta.extension)
                val stored = writeToDestination(meta, mimeType, toGallery) { output ->
                    temp.inputStream().use { input -> copyCancellable(input, output) }
                }
                temp.delete()
                stored
            } catch (e: Throwable) {
                throw mapStorageError(e)
            }
        }

    override suspend fun move(media: StoredMedia, toGallery: Boolean): StoredMedia =
        withContext(Dispatchers.IO) {
            if (media.inGallery == toGallery) return@withContext media

            try {
                val mimeType = media.mimeType.ifBlank {
                    MediaMimeTypes.fromExtension(media.meta.extension)
                }
                val copied = writeToDestination(media.meta, mimeType, toGallery) { output ->
                    copyFrom(media, output)
                }
                try {
                    deleteStrictly(media)
                } catch (e: Throwable) {
                    withContext(NonCancellable) {
                        deleteQuietly(copied)
                    }
                    throw e
                }
                copied
            } catch (e: Throwable) {
                throw mapStorageError(e)
            }
        }

    override suspend fun delete(media: StoredMedia): Unit = withContext(Dispatchers.IO) {
        if (media.inGallery) {
            gallery.delete(media.uri)
        } else {
            privateFiles.delete(media.uri)
        }
    }

    override suspend fun exists(media: StoredMedia): Boolean = withContext(Dispatchers.IO) {
        try {
            if (media.inGallery) {
                gallery.exists(media.uri)
            } else {
                privateFiles.exists(media.uri)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun writeToDestination(
        meta: MediaMeta,
        mimeType: String,
        toGallery: Boolean,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia = if (toGallery) {
        gallery.write(meta, mimeType, writer)
    } else {
        privateFiles.write(meta, mimeType, writer)
    }

    private suspend fun copyFrom(media: StoredMedia, output: OutputStream): Long {
        val input = if (media.inGallery) {
            gallery.openInputStream(media.uri)
        } else {
            privateFiles.openInputStream(media.uri)
        }
        return input.use { copyCancellable(it, output) }
    }

    private fun deleteStrictly(media: StoredMedia) {
        if (media.inGallery) {
            gallery.deleteStrictly(media.uri)
        } else {
            privateFiles.deleteStrictly(media.uri)
        }
    }

    private fun deleteQuietly(media: StoredMedia) {
        try {
            if (media.inGallery) {
                gallery.delete(media.uri)
            } else {
                privateFiles.delete(media.uri)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort rollback so original error is preserved.
        }
    }
}
