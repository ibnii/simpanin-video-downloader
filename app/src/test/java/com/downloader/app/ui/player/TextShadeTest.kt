package com.downloader.app.ui.player

import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextShadeTest {
    private fun List<ShadeStop>.alphaAt(position: Float): Float {
        val (from, to) = zipWithNext().first { (from, to) -> position in from.position..to.position }
        if (to.position == from.position) return to.alpha
        return from.alpha + (to.alpha - from.alpha) * (position - from.position) / (to.position - from.position)
    }

    private fun luminance(gray: Float): Double = ((gray + 0.055) / 1.055).pow(2.4)

    @Test
    fun `see-through white text can be read on a white picture`() {
        val background = 1 - TEXT_SHADE
        val text = 0.85f + 0.15f * background
        assertTrue((luminance(text) + 0.05) / (luminance(background) + 0.05) >= 4.5)
    }

    @Test
    fun `it is dark behind all of the text and fades next to it`() {
        val stops = shadeStops(height = 360f, top = 64f, bottom = 91f, fade = 40f, middle = 0.2f)
        listOf(0f, 30f, 63f, 270f, 360f).forEach { assertEquals("$it", TEXT_SHADE, stops.alphaAt(it / 360f), 0.001f) }
        assertEquals(0.2f, stops.alphaAt(0.5f), 0.001f)
        assertEquals(stops.map { it.position }.sorted(), stops.map { it.position })
    }

    @Test
    fun `text on one side only leaves the other one clear`() {
        val top = shadeStops(height = 80f, top = 56f, bottom = 0f, fade = 24f, middle = 0f)
        assertEquals(TEXT_SHADE, top.alphaAt(0.69f), 0.001f)
        assertEquals(0f, top.alphaAt(1f), 0.001f)
        val bottom = shadeStops(height = 200f, top = 0f, bottom = 152f, fade = 48f, middle = 0f)
        assertEquals(0f, bottom.alphaAt(0f), 0.001f)
        assertEquals(TEXT_SHADE, bottom.alphaAt(0.25f), 0.001f)
    }

    @Test
    fun `a low window is dark everywhere`() {
        val stops = shadeStops(height = 200f, top = 64f, bottom = 91f, fade = 40f, middle = 0.2f)
        assertEquals(listOf(ShadeStop(0f, TEXT_SHADE), ShadeStop(1f, TEXT_SHADE)), stops)
    }
}
