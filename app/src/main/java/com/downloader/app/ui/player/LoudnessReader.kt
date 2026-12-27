package com.downloader.app.ui.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Measures a file by decoding a few pieces of its sound, or returns null when that is not possible. */
suspend fun readLoudness(context: Context, uri: Uri): Float? = withContext(Dispatchers.IO) {
    withTimeoutOrNull(TIMEOUT_MS) {
        try {
            decodeLoudness(context, uri) { ensureActive() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The volume is a nicety; a file that cannot be measured still plays.
            null
        }
    }
}

private fun decodeLoudness(context: Context, uri: Uri, checkActive: () -> Unit): Float? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
        } ?: return null
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        val reader = PieceReader(extractor, codec, checkActive)
        piecesToMeasure(durationUs).forEach(reader::read)
        return reader.meter?.loudness()
    } finally {
        codec?.release()
        extractor.release()
    }
}

/** Times in microseconds: a short video as a whole, a long one in pieces spread from start to end. */
internal fun piecesToMeasure(durationUs: Long): List<LongRange> {
    if (durationUs <= PIECE_US * PIECES) return listOf(0 until PIECE_US * PIECES)
    return List(PIECES) {
        val start = it * (durationUs - PIECE_US) / (PIECES - 1)
        start until start + PIECE_US
    }
}

private class PieceReader(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    private val checkActive: () -> Unit,
) {
    var meter: LoudnessMeter? = null
        private set
    private var format: Triple<Int, Int, Int>? = null
    private val info = MediaCodec.BufferInfo()

    fun read(piece: LongRange) {
        extractor.seekTo(piece.first, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        meter?.skip()
        var allFed = false
        while (true) {
            checkActive()
            // A decoder that always has more to do is several times faster.
            while (!allFed) allFed = feed(piece.last) ?: break
            when (val index = codec.dequeueOutputBuffer(info, WAIT_US)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> useFormat(codec.outputFormat)
                else -> if (index >= 0) {
                    codec.getOutputBuffer(index)?.let(::measure)
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
        // Makes the decoder accept the next piece after the end mark.
        codec.flush()
    }

    /** Returns true once the end of the piece is handed over, or null when the decoder is full. */
    private fun feed(lastUs: Long): Boolean? {
        val index = codec.dequeueInputBuffer(0)
        if (index < 0) return null
        val timeUs = extractor.sampleTime
        if (timeUs !in 0..lastUs) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0).coerceAtLeast(0)
        codec.queueInputBuffer(index, 0, size, timeUs, 0)
        extractor.advance()
        return false
    }

    private fun useFormat(output: MediaFormat) {
        val encoding = if (output.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            output.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
        val sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val new = Triple(encoding, sampleRate, channels)
        // Some decoders repeat the format for every piece.
        if (new == format) return
        check(encoding == AudioFormat.ENCODING_PCM_16BIT || encoding == AudioFormat.ENCODING_PCM_FLOAT)
        format = new
        meter = LoudnessMeter(sampleRate, channels)
    }

    private fun measure(buffer: ByteBuffer) {
        val meter = meter ?: return
        buffer.position(info.offset).limit(info.offset + info.size)
        buffer.order(ByteOrder.nativeOrder())
        if (format?.first == AudioFormat.ENCODING_PCM_FLOAT) {
            val samples = buffer.asFloatBuffer()
            while (samples.hasRemaining()) meter.add(samples.get())
        } else {
            val samples = buffer.asShortBuffer()
            while (samples.hasRemaining()) meter.add(samples.get() / 32_768f)
        }
    }

    private companion object {
        const val WAIT_US = 5_000L
    }
}

/** Phones decode sound only about ten times faster than it plays, so little of it can be measured in time. */
private const val PIECE_US = 600_000L
private const val PIECES = 8
private const val TIMEOUT_MS = 10_000L
