package com.downloader.app.ui.player

import com.downloader.app.ui.player.TapResult.Skip
import com.downloader.app.ui.player.TapResult.Wait
import org.junit.Assert.assertEquals
import org.junit.Test

class SkipTapsTest {
    private val taps = SkipTaps()

    @Test
    fun `two quick taps skip five seconds and more taps add up`() {
        assertEquals(Wait, taps.tap(Side.FORWARD, 1_000))
        assertEquals(Skip(Side.FORWARD, 5), taps.tap(Side.FORWARD, 1_200))
        assertEquals(Skip(Side.FORWARD, 10), taps.tap(Side.FORWARD, 1_900))
        assertEquals(Skip(Side.FORWARD, 15), taps.tap(Side.FORWARD, 2_100))
    }

    @Test
    fun `slow taps stay single`() {
        assertEquals(Wait, taps.tap(Side.BACK, 1_000))
        assertEquals(Wait, taps.tap(Side.BACK, 1_400))
    }

    @Test
    fun `changing sides starts over`() {
        taps.tap(Side.FORWARD, 1_000)
        taps.tap(Side.FORWARD, 1_200)
        assertEquals(Wait, taps.tap(Side.BACK, 1_300))
        assertEquals(Skip(Side.BACK, 5), taps.tap(Side.BACK, 1_500))
    }

    @Test
    fun `a series ends after a pause`() {
        taps.tap(Side.FORWARD, 1_000)
        taps.tap(Side.FORWARD, 1_200)
        assertEquals(Wait, taps.tap(Side.FORWARD, 2_100))
    }
}
