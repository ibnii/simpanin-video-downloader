package com.downloader.app.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Makes 16-bit audio louder and turns it down for a moment where it would otherwise distort. */
class Booster(sampleRate: Int, private val channels: Int) {
    private val rampStep = 1 - exp(-1f / (RAMP_SECONDS * sampleRate))
    private val releaseStep = 1 - exp(-1f / (RELEASE_SECONDS * sampleRate))
    private val frame = ShortArray(channels)
    private var gain = Float.NaN
    private var limit = 1f

    /** Moves all whole frames of [input] to [output], [target] times as loud. */
    fun process(input: ShortBuffer, output: ShortBuffer, target: Float) {
        if (gain.isNaN()) gain = target
        while (input.remaining() >= channels) {
            input.get(frame)
            gain += (target - gain) * rampStep
            var peak = 0
            for (sample in frame) peak = max(peak, abs(sample.toInt()))
            // Audio that is not boosted must stay exactly as it is in the file.
            val allowed = if (peak * gain > CEILING) max(CEILING, peak.toFloat()) / (peak * gain) else 1f
            limit = min(allowed, limit + (1 - limit) * releaseStep)
            val factor = gain * limit
            for (sample in frame) output.put(Math.round(sample * factor).coerceIn(-32768, 32767).toShort())
        }
    }

    private companion object {
        const val RAMP_SECONDS = 0.1f
        const val RELEASE_SECONDS = 0.2f

        /** 1 dB below the loudest possible sample. */
        const val CEILING = 29_204f
    }
}

@OptIn(UnstableApi::class)
class BoostProcessor : BaseAudioProcessor() {
    @Volatile
    private var target = 1f
    private var booster: Booster? = null

    fun setBoost(db: Float) {
        target = 10f.pow(db / 20)
    }

    // Other formats skip this step and play as they are.
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val booster = booster ?: return
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        booster.process(inputBuffer.asShortBuffer(), output.asShortBuffer(), target)
        inputBuffer.position(inputBuffer.limit())
        output.limit(size)
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        booster = if (isActive) Booster(inputAudioFormat.sampleRate, inputAudioFormat.channelCount) else null
    }

    override fun onReset() {
        booster = null
    }
}

@OptIn(UnstableApi::class)
class BoostRenderersFactory(context: Context, private val processor: AudioProcessor) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
        .setAudioProcessors(arrayOf(processor))
        .build()
}
