package com.downloader.app.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CenterTapTest {
    @Test
    fun `the middle of the screen is the center`() {
        assertTrue(isCenterTap(x = 540f, y = 1200f, width = 1080, height = 2400))
        assertTrue(isCenterTap(x = 300f, y = 900f, width = 1080, height = 2400))
        assertTrue(isCenterTap(x = 1200f, y = 540f, width = 2400, height = 1080))
    }

    @Test
    fun `the sides, the top, and the bottom are not the center`() {
        assertFalse(isCenterTap(x = 100f, y = 1200f, width = 1080, height = 2400))
        assertFalse(isCenterTap(x = 980f, y = 1200f, width = 1080, height = 2400))
        assertFalse(isCenterTap(x = 540f, y = 500f, width = 1080, height = 2400))
        assertFalse(isCenterTap(x = 540f, y = 1900f, width = 1080, height = 2400))
    }

    @Test
    fun `only the center pauses, and never in focus mode`() {
        assertTrue(pausesOnTap(isFocused = false, isCenter = true))
        assertFalse(pausesOnTap(isFocused = false, isCenter = false))
        assertFalse(pausesOnTap(isFocused = true, isCenter = true))
        assertFalse(pausesOnTap(isFocused = true, isCenter = false))
    }
}
