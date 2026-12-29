package com.downloader.app.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeTest {
    @Test
    fun `both sides of the screen are left to the back gesture`() {
        assertTrue(isAtEdge(x = 0f, width = 1_000, edge = 100f))
        assertTrue(isAtEdge(x = 99f, width = 1_000, edge = 100f))
        assertTrue(isAtEdge(x = 901f, width = 1_000, edge = 100f))
        assertTrue(isAtEdge(x = 1_000f, width = 1_000, edge = 100f))
    }

    @Test
    fun `a swipe from further inside moves through the video`() {
        assertFalse(isAtEdge(x = 100f, width = 1_000, edge = 100f))
        assertFalse(isAtEdge(x = 500f, width = 1_000, edge = 100f))
        assertFalse(isAtEdge(x = 900f, width = 1_000, edge = 100f))
    }
}
