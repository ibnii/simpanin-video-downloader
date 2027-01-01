package com.downloader.app.ui.common

import android.content.ContentResolver.SCHEME_CONTENT
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
import android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
import android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
import android.system.Os
import androidx.core.graphics.scale
import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.Size
import coil3.size.pxOrElse
import coil3.toAndroidUri
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.Buffer

/**
 * The first picture of a video on the phone, kept in the disk cache. Coil by itself takes it out of the video again every
 * time, and for every tile of a list at once.
 */
internal class VideoFrameFetcher(
    private val data: Uri,
    private val options: Options,
    private val imageLoader: ImageLoader,
    private val slots: Semaphore,
) : Fetcher {
    private val uri = data.toAndroidUri()
    private val resolver = options.context.contentResolver
    private val longestSide = frameSide(options.size)

    /** Null leaves everything that is not a video to Coil. */
    override suspend fun fetch(): FetchResult? {
        if (resolver.getType(uri)?.startsWith("video/") != true) return null
        val key = resolver.openAssetFileDescriptor(uri, "r")?.use { file ->
            frameKey(data.toString(), file.length, Os.fstat(file.fileDescriptor).st_mtime, longestSide)
        }
        val cache = if (key == null) null else imageLoader.diskCache
        if (key == null || cache == null) return slots.withPermit { takeFrame() }.toResult()

        cache.find(key)?.let { return it.toResult(cache, key) }
        return slots.withPermit {
            // The same picture may have been waiting in front of this one.
            cache.find(key)?.toResult(cache, key) ?: takeFrame().let { jpeg ->
                cache.store(key, jpeg)?.toResult(cache, key) ?: jpeg.toResult()
            }
        }
    }

    /** The same picture that Coil takes, but never larger than [longestSide]. */
    private fun takeFrame(): ByteArray = MediaMetadataRetriever().use { retriever ->
        retriever.setDataSource(options.context, uri)
        fun number(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
        val isTurned = number(METADATA_KEY_VIDEO_ROTATION) % 180 != 0
        val width = number(if (isTurned) METADATA_KEY_VIDEO_HEIGHT else METADATA_KEY_VIDEO_WIDTH)
        val height = number(if (isTurned) METADATA_KEY_VIDEO_WIDTH else METADATA_KEY_VIDEO_HEIGHT)
        val frame = if (width > 0 && height > 0) {
            val (scaledWidth, scaledHeight) = fitWithin(longestSide, width, height)
            retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, scaledWidth, scaledHeight)
        } else {
            retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                val (scaledWidth, scaledHeight) = fitWithin(longestSide, it.width, it.height)
                it.scale(scaledWidth, scaledHeight)
            }
        }
        checkNotNull(frame) { "No picture in $uri" }
        ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
    }

    private fun ByteArray.toResult() = SourceFetchResult(
        ImageSource(Buffer().also { it.write(this) }, options.fileSystem),
        JPEG,
        DataSource.DISK,
    )

    private fun DiskCache.Snapshot.toResult(cache: DiskCache, key: String) = SourceFetchResult(
        ImageSource(this.data, cache.fileSystem, key, closeable = this),
        JPEG,
        DataSource.DISK,
    )

    class Factory : Fetcher.Factory<Uri> {
        private val slots = Semaphore(PARALLEL_FRAMES)

        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (data.scheme == SCHEME_CONTENT) VideoFrameFetcher(data, options, imageLoader, slots) else null
    }
}

/**
 * Keeps the small and the large picture of a video apart in memory. To Coil the small one looks like the full size, so it
 * would also be shown where the large one is needed.
 */
internal class VideoFrameKeyer : Keyer<Uri> {
    override fun key(data: Uri, options: Options): String? =
        if (data.scheme == SCHEME_CONTENT && frameSide(options.size) == LARGE_SIDE) "$data#large" else null
}

/** Longest side of the picture to keep for a place of [size]: one for all tiles, and one for the whole screen. */
internal fun frameSide(size: Size): Int {
    val longest = maxOf(size.width.pxOrElse { Int.MAX_VALUE }, size.height.pxOrElse { Int.MAX_VALUE })
    return if (longest <= SMALL_SIDE * 4 / 3) SMALL_SIDE else LARGE_SIDE
}

/** Null if the length is unknown: another file could then get the same key. */
internal fun frameKey(uri: String, length: Long, modifiedAt: Long, side: Int): String? =
    if (length < 0) null else "video-frame:$side:$length:$modifiedAt:$uri"

/** [width] and [height] made to fit, in the same shape and never larger than they were. */
internal fun fitWithin(side: Int, width: Int, height: Int): Pair<Int, Int> {
    val scale = (side.toFloat() / maxOf(width, height)).coerceAtMost(1f)
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

private fun DiskCache.find(key: String): DiskCache.Snapshot? = orNull { openSnapshot(key) }

/** Null if it could not be kept, or if the same picture is being written right now. */
private fun DiskCache.store(key: String, jpeg: ByteArray): DiskCache.Snapshot? = orNull {
    openEditor(key)?.let { editor ->
        try {
            fileSystem.write(editor.data) { write(jpeg) }
            editor.commitAndOpenSnapshot()
        } catch (e: Throwable) {
            orNull { editor.abort() }
            throw e
        }
    }
}

/** A full disk or a damaged cache is no reason to show no picture. */
private inline fun <T> orNull(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

private const val SMALL_SIDE = 720
private const val LARGE_SIDE = 1920
private const val PARALLEL_FRAMES = 3
private const val JPEG_QUALITY = 90
private const val JPEG = "image/jpeg"
