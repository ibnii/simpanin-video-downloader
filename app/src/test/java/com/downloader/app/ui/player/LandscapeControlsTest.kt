package com.downloader.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LandscapeControlsTest {
    @Test
    fun `minutes always have two digits`() {
        assertEquals("00:30", clock(30_000))
        assertEquals("12:05", clock(725_000))
        assertEquals("1:02:03", clock(3_723_000))
    }

    @Test
    fun `controls leave a paused video alone only in landscape`() {
        assertTrue(hidesControls(isPlaying = true, Playback(), landscape = false))
        assertFalse(hidesControls(isPlaying = false, Playback(), landscape = false))
        assertTrue(hidesControls(isPlaying = false, Playback(), landscape = true))
        assertFalse(hidesControls(isPlaying = false, Playback(ended = true), landscape = true))
    }
}
