package com.downloader.app.ui.player

import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeBoostTest {
    /** A 997 Hz tone in stereo, which BS.1770 defines to be as many LUFS as its peak in dBFS. */
    private fun tone(db: Float, seconds: Int = 5, rate: Int = RATE) = FloatArray(rate * seconds * 2) {
        (10.0.pow(db / 20.0) * sin(2 * PI * 997 * (it / 2) / rate)).toFloat()
    }

    private fun loudness(vararg parts: FloatArray, rate: Int = RATE): Float? {
        val meter = LoudnessMeter(rate, 2)
        parts.forEach { part -> part.forEach(meter::add) }
        return meter.loudness()
    }

    private fun boost(samples: FloatArray, db: Float): ShortArray {
        val input = ShortArray(samples.size) { (samples[it] * 32_767).toInt().toShort() }
        val output = ShortArray(input.size)
        Booster(RATE, 2).process(ShortBuffer.wrap(input), ShortBuffer.wrap(output), 10f.pow(db / 20))
        return output
    }

    @Test
    fun `measures a reference tone at any sample rate`() {
        assertEquals(-20f, loudness(tone(-20f))!!, 0.1f)
        assertEquals(-33f, loudness(tone(-33f, rate = 44_100), rate = 44_100)!!, 0.1f)
    }

    @Test
    fun `pauses do not make a video count as quiet`() {
        assertEquals(-20f, loudness(tone(-20f), FloatArray(RATE * 20))!!, 0.3f)
    }

    @Test
    fun `silence has no loudness and is not boosted`() {
        assertNull(loudness(FloatArray(RATE * 4)))
        assertEquals(0f, boostDb(null), 0f)
    }

    @Test
    fun `quiet videos are raised, loud ones stay, and noise is not raised without end`() {
        assertEquals(10f, boostDb(-24f), 0f)
        assertEquals(0f, boostDb(-9f), 0f)
        assertEquals(20f, boostDb(-60f), 0f)
    }

    @Test
    fun `boosted sound reaches the target`() {
        val boosted = boost(tone(-30f), boostDb(-30f))
        assertEquals(-14f, loudness(FloatArray(boosted.size) { boosted[it] / 32_768f })!!, 0.1f)
    }

    @Test
    fun `sudden loud sound stays below the ceiling`() {
        val boosted = boost(tone(-30f, 1) + tone(-1f, 1) + tone(-30f, 2), 16f)
        assertTrue(boosted.maxOf { abs(it.toInt()) } <= 29_205)
        // Back at full boost once the loud part is over.
        val end = boosted.takeLast(RATE).maxOf { abs(it.toInt()) }
        assertEquals(32_767 * 10.0.pow(-14 / 20.0), end.toDouble(), 100.0)
    }

    @Test
    fun `sound without boost is not changed`() {
        val loud = tone(0f, 1)
        assertArrayEquals(ShortArray(loud.size) { (loud[it] * 32_767).toInt().toShort() }, boost(loud, 0f))
    }

    @Test
    fun `short videos are measured whole and long ones from start to end`() {
        assertEquals(listOf(0L until 4_800_000L), piecesToMeasure(4_000_000))
        val pieces = piecesToMeasure(3_600_000_000)
        assertEquals(8, pieces.size)
        assertEquals(0L, pieces.first().first)
        assertEquals(3_599_999_999, pieces.last().last)
    }

    private companion object {
        const val RATE = 48_000
    }
}
