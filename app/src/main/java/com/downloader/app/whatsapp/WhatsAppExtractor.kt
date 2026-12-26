package com.downloader.app.whatsapp

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class WhatsAppExtractor(context: Context) : MediaExtractor {
    private val appContext = context.applicationContext
    private val resolver get() = appContext.contentResolver

    override val platforms: Set<Platform> = setOf(Platform.WHATSAPP)

    override suspend fun resolve(link: ParsedLink): ResolvedMedia {
        throw DownloadException(
            DownloadError.UNSUPPORTED_LINK,
            "Status WhatsApp dibuka dari tab Status, bukan lewat tautan.",
        )
    }

    override suspend fun download(
        spec: DownloadSpec,
        workDir: File,
        onProgress: (Int?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val sourceUri = Uri.parse(spec.sourceUrl)
        val totalBytes = queryFileSize(sourceUri)
        val extension = extractExtension(spec.selector, spec.kind)
        val target = File(workDir, "status.$extension")

        try {
            workDir.mkdirs()
            val input = resolver.openInputStream(sourceUri)
                ?: throw DownloadException(
                    DownloadError.NOT_FOUND,
                    "File status sudah tidak ditemukan.",
                )

            input.use { source ->
                target.outputStream().use { destination ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var copiedBytes = 0L
                    var lastReported = if (totalBytes > 0L) 0 else -1
                    onProgress(if (totalBytes > 0L) 0 else null)

                    while (true) {
                        coroutineContext.ensureActive()
                        val read = source.read(buffer)
                        if (read == -1) break
                        destination.write(buffer, 0, read)
                        copiedBytes += read

                        if (totalBytes > 0L) {
                            val progress = computeProgressPercent(copiedBytes, totalBytes)
                            if (progress != null && progress != lastReported) {
                                lastReported = progress
                                onProgress(progress)
                            }
                        }
                    }

                    destination.flush()
                    if (totalBytes > 0L && lastReported != 100) {
                        onProgress(100)
                    }
                }
            }
            target
        } catch (e: CancellationException) {
            target.delete()
            throw e
        } catch (e: FileNotFoundException) {
            target.delete()
            throw DownloadException(
                DownloadError.NOT_FOUND,
                "File status sudah tidak ditemukan.",
                e,
            )
        } catch (e: SecurityException) {
            target.delete()
            throw DownloadException(
                DownloadError.NOT_FOUND,
                "Status WhatsApp tidak dapat diakses. Berikan ulang izin folder.",
                e,
            )
        } catch (e: IllegalArgumentException) {
            target.delete()
            throw DownloadException(
                DownloadError.NOT_FOUND,
                "File status sudah tidak ditemukan.",
                e,
            )
        } catch (e: IOException) {
            target.delete()
            if (isNoSpaceError(e)) {
                throw DownloadException(DownloadError.STORAGE_FULL, "Penyimpanan penuh.", e)
            }
            throw DownloadException(
                DownloadError.UNKNOWN,
                "Gagal menyalin status WhatsApp.",
                e,
            )
        }
    }

    private fun queryFileSize(uri: Uri): Long = try {
        resolver.query(uri, SIZE_PROJECTION, null, null, null)?.use { cursor ->
            val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst() && sizeCol >= 0 && !cursor.isNull(sizeCol)) {
                cursor.getLong(sizeCol)
            } else {
                -1L
            }
        } ?: -1L
    } catch (e: FileNotFoundException) {
        throw DownloadException(
            DownloadError.NOT_FOUND,
            "File status sudah tidak ditemukan.",
            e,
        )
    } catch (e: SecurityException) {
        throw DownloadException(
            DownloadError.NOT_FOUND,
            "Status WhatsApp tidak dapat diakses. Berikan ulang izin folder.",
            e,
        )
    } catch (_: IllegalArgumentException) {
        // Let openInputStream surface a definitive error for invalid or deleted URIs.
        -1L
    }

    private fun isNoSpaceError(error: IOException): Boolean {
        val errno = (error.cause as? ErrnoException)?.errno
        if (errno == OsConstants.ENOSPC) return true
        val message = error.message ?: return false
        return message.contains("No space left", ignoreCase = true) ||
            message.contains("ENOSPC", ignoreCase = true)
    }

    private companion object {
        const val COPY_BUFFER_BYTES = 64 * 1024
        val SIZE_PROJECTION = arrayOf(OpenableColumns.SIZE)
    }
}
