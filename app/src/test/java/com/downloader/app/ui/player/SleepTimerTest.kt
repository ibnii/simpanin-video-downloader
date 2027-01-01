package com.downloader.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    @Test
    fun `the timer is due at its end`() {
        val timer = SleepTimer.inMinutes(15, nowMs = 1_000)
        assertFalse(timer.isDue(900_999))
        assertTrue(timer.isDue(901_000))
    }

    @Test
    fun `the rest is counted in whole minutes`() {
        val timer = SleepTimer.inMinutes(15, nowMs = 0)
        assertEquals("Sisa 15 menit", timer.status(0))
        assertEquals("Sisa 15 menit", timer.status(59_999))
        assertEquals("Sisa 14 menit", timer.status(60_000))
        assertEquals("Sisa 1 menit", timer.status(899_000))
        assertEquals("Sisa 1 menit", timer.status(900_500))
        assertEquals("Mati", null.status(0))
        assertEquals("Setelah episode ini", SleepTimer.AfterEpisode.status(0))
    }
}
