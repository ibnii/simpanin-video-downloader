package com.downloader.app.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LandscapeTest {
    @Test
    fun `only a video that is wider than high gets the button`() {
        assertTrue(isWide(16f / 9))
        assertFalse(isWide(1f))
        assertFalse(isWide(9f / 16))
        assertFalse(isWide(null))
    }

    @Test
    fun `full screen lasts while the next episode loads and ends at an upright one`() {
        assertTrue(staysLandscape(wanted = true, aspect = 16f / 9))
        assertTrue(staysLandscape(wanted = true, aspect = null))
        assertFalse(staysLandscape(wanted = true, aspect = 9f / 16))
        assertFalse(staysLandscape(wanted = false, aspect = 16f / 9))
    }
}
