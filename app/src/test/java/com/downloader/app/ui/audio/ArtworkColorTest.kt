package com.downloader.app.ui.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkColorTest {
    private fun parts(color: Int?) = listOf(16, 8, 0).map { checkNotNull(color) shr it and 0xFF }

    @Test
    fun `a strong color decides and is darkened for white text`() {
        val picture = IntArray(90) { 0xFF808080.toInt() } + IntArray(10) { 0xFFFF0000.toInt() }
        val (red, green, blue) = parts(backdropColor(picture))
        assertEquals(96.0, red.toDouble(), 1.0)
        assertTrue("$green, $blue", green < 40 && blue < 40)
    }

    @Test
    fun `a dark picture is not made brighter`() = assertEquals(listOf(10, 10, 10), parts(backdropColor(IntArray(4) { 0xFF0A0A0A.toInt() })))

    @Test
    fun `without light there is no color`() {
        assertNull(backdropColor(IntArray(4) { 0xFF000000.toInt() }))
        assertNull(backdropColor(IntArray(0)))
    }

    private fun picture(vararg rows: Int) = rows.flatMap { shade -> List(4) { (0xFF shl 24) or (shade * 0x010101) } }.toIntArray()

    @Test
    fun `black bars on both sides are zoomed away`() {
        assertEquals(10f / 6, zoomPastBars(picture(0, 90, 90, 90, 90, 90, 90, 90, 90, 0), 4), 0.01f)
        assertEquals("only the sky is dark", 1f, zoomPastBars(picture(0, 0, 90, 90, 90, 90), 4), 0f)
        assertEquals("black all over", 1f, zoomPastBars(picture(0, 0, 0, 0, 0, 0), 4), 0f)
        assertEquals(1f, zoomPastBars(IntArray(0), 0), 0f)
    }
}
