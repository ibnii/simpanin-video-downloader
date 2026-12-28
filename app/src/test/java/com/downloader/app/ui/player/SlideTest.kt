package com.downloader.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SlideTest {
    @Test
    fun `the whole width is 90 seconds of a long video`() {
        assertEquals(190_000, slideTarget(fromMs = 100_000, fraction = 1f, durationMs = 600_000))
        assertEquals(55_000, slideTarget(fromMs = 100_000, fraction = -0.5f, durationMs = 600_000))
    }

    @Test
    fun `the whole width is all of a short video`() {
        assertEquals(15_000, slideTarget(fromMs = 5_000, fraction = 0.5f, durationMs = 20_000))
    }

    @Test
    fun `stays inside the video, and just before its end`() {
        assertEquals(0, slideTarget(fromMs = 5_000, fraction = -1f, durationMs = 600_000))
        assertEquals(599_500, slideTarget(fromMs = 590_000, fraction = 1f, durationMs = 600_000))
        assertEquals(0, slideTarget(fromMs = 0, fraction = 1f, durationMs = 300))
    }

    @Test
    fun `the label tells the jump and the new position`() {
        assertEquals("+15 detik · 1:20 / 3:45", Slide(65_000, 80_000).label(225_000))
        assertEquals("-5 detik · 1:00 / 3:45", Slide(65_000, 60_000).label(225_000))
        assertEquals("0 detik · 1:05 / 3:45", Slide(65_000, 65_400).label(225_000))
    }
}
