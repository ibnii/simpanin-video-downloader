package com.downloader.app.ui.player

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DoubleTapsTest {
    private var singles = 0
    private val skips = mutableListOf<Int>()

    private fun DoubleTaps.tapAt(timeMs: Long, side: Side = Side.FORWARD) =
        tap(side, Offset.Zero, timeMs, onSingle = { singles++ }, onSkip = { skips += it })

    @Test
    fun `a single tap counts once no second one follows`() = runTest {
        val taps = DoubleTaps(this)
        taps.tapAt(0)
        advanceTimeBy(SkipTaps.DOUBLE_TAP_MS - 1)
        assertEquals(0, singles)
        advanceTimeBy(2)
        assertEquals(1, singles)
        assertEquals(emptyList<Int>(), skips)
    }

    @Test
    fun `a double tap only skips, and its overlay goes away`() = runTest {
        val taps = DoubleTaps(this)
        taps.tapAt(0, Side.BACK)
        taps.tapAt(200, Side.BACK)
        assertEquals(listOf(-5), skips)
        assertTrue(taps.isShown)
        advanceTimeBy(SkipTaps.SERIES_MS + 1)
        assertFalse(taps.isShown)
        assertEquals(5, taps.last?.totalSeconds)
        assertEquals(0, singles)
    }

    @Test
    fun `a tap on the play button replaces the single tap before it`() = runTest {
        val taps = DoubleTaps(this)
        taps.tapAt(0)
        taps.cancelSingle()
        advanceTimeBy(SkipTaps.DOUBLE_TAP_MS + 1)
        assertEquals(0, singles)
    }

    @Test
    fun `only taps on the play button itself count as such`() {
        assertTrue(isOnPlayButton(x = 540f, y = 1200f, width = 1080, height = 2400, reach = 126f))
        assertTrue(isOnPlayButton(x = 650f, y = 1200f, width = 1080, height = 2400, reach = 126f))
        assertFalse(isOnPlayButton(x = 760f, y = 1200f, width = 1080, height = 2400, reach = 126f))
        assertFalse(isOnPlayButton(x = 320f, y = 1200f, width = 1080, height = 2400, reach = 126f))
    }

    @Test
    fun `the light moves over the arrows and wraps around`() {
        assertEquals(1f, arrowAlpha(index = 0, step = 0f), 0.001f)
        assertEquals(0.3f, arrowAlpha(index = 1, step = 0f), 0.001f)
        assertEquals(1f, arrowAlpha(index = 2, step = 2f), 0.001f)
        assertEquals(0.65f, arrowAlpha(index = 0, step = 2.5f), 0.001f)
    }
}
