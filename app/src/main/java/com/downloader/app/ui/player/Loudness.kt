package com.downloader.app.ui.player

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/** Integrated loudness in LUFS as in ITU-R BS.1770, so numbers match what TikTok and FFmpeg report. */
class LoudnessMeter(sampleRate: Int, private val channels: Int) {
    private val filters = Array(channels) { KWeighting(sampleRate.toDouble()) }
    private val stepFrames = sampleRate / STEPS_PER_SECOND
    private val lastSteps = ArrayDeque<Double>()
    private val blocks = mutableListOf<Double>()
    private var stepEnergy = 0.0
    private var framesInStep = 0
    private var channel = 0

    /** Takes one sample between -1 and 1; channels are interleaved. */
    fun add(sample: Float) {
        val weighted = filters[channel].next(sample.toDouble())
        stepEnergy += weighted * weighted
        if (++channel < channels) return
        channel = 0
        if (++framesInStep < stepFrames) return
        lastSteps += stepEnergy / stepFrames
        stepEnergy = 0.0
        framesInStep = 0
        if (lastSteps.size < STEPS_PER_BLOCK) return
        blocks += lastSteps.average()
        lastSteps.removeFirst()
    }

    /** Call before samples that do not directly follow the previous ones. */
    fun skip() {
        filters.forEach(KWeighting::reset)
        lastSteps.clear()
        stepEnergy = 0.0
        framesInStep = 0
        channel = 0
    }

    /** Null when there was nothing to hear. */
    fun loudness(): Float? {
        val audible = blocks.filter { toLufs(it) > SILENCE_LUFS }
        if (audible.isEmpty()) return null
        // Pauses should not make a video count as quiet.
        val gate = toLufs(audible.average()) - PAUSE_GATE_LU
        return toLufs(audible.filter { toLufs(it) > gate }.average()).toFloat()
    }

    private fun toLufs(energy: Double) = -0.691 + 10 * log10(energy)

    private companion object {
        const val STEPS_PER_SECOND = 10
        const val STEPS_PER_BLOCK = 4
        const val SILENCE_LUFS = -70.0
        const val PAUSE_GATE_LU = 10.0
    }
}

/** How much louder a video must be played. Loud videos are left alone. */
fun boostDb(loudness: Float?): Float =
    if (loudness == null) 0f else (TARGET_LUFS - loudness).coerceIn(0f, MAX_BOOST_DB)

/** The usual level of streaming services. */
private const val TARGET_LUFS = -14f

/** More than this mostly amplifies noise. */
private const val MAX_BOOST_DB = 20f

/** The two filters of BS.1770 that imitate how ears weigh pitches, for any sample rate. */
private class KWeighting(sampleRate: Double) {
    private val shelf: Biquad
    private val highPass: Biquad

    init {
        val shelfK = tan(PI * 1681.974450955533 / sampleRate)
        val shelfQ = 0.7071752369554196
        val high = 10.0.pow(3.999843853973347 / 20)
        val band = high.pow(0.4996667741545416)
        val shelfA0 = 1 + shelfK / shelfQ + shelfK * shelfK
        shelf = Biquad(
            b0 = (high + band * shelfK / shelfQ + shelfK * shelfK) / shelfA0,
            b1 = 2 * (shelfK * shelfK - high) / shelfA0,
            b2 = (high - band * shelfK / shelfQ + shelfK * shelfK) / shelfA0,
            a1 = 2 * (shelfK * shelfK - 1) / shelfA0,
            a2 = (1 - shelfK / shelfQ + shelfK * shelfK) / shelfA0,
        )
        val passK = tan(PI * 38.13547087602444 / sampleRate)
        val passQ = 0.5003270373238773
        val passA0 = 1 + passK / passQ + passK * passK
        highPass = Biquad(1.0, -2.0, 1.0, 2 * (passK * passK - 1) / passA0, (1 - passK / passQ + passK * passK) / passA0)
    }

    fun next(sample: Double) = highPass.next(shelf.next(sample))

    fun reset() {
        shelf.reset()
        highPass.reset()
    }
}

private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun next(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }
}
