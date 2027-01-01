package com.downloader.app.ui.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    private val state = MutableStateFlow<Sleep?>(null)
    private var volume = 1f
    private var pauses = 0

    /** How far the clock went on while the phone slept, and every delay stood still. */
    private var slept = 0L

    private fun TestScope.timer() =
        SleepTimer(state, backgroundScope, now = { currentTime + slept }, setVolume = { volume = it }, pause = { pauses++ })

    private fun TestScope.passes(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun `the audio fades, pauses, and gets its volume back`() = runTest {
        timer().set(sleepIn(15, currentTime))

        passes(14 * 60_000L)
        assertEquals(1f, volume)
        passes(58_000)
        assertTrue("volume $volume", volume in 0.01f..0.5f)
        assertEquals(0, pauses)

        passes(2_000)
        assertEquals(1, pauses)
        assertEquals(1f, volume)
        assertNull(state.value)
    }

    @Test
    fun `switching it off while it fades brings the volume back`() = runTest {
        val timer = timer()
        timer.set(sleepIn(15, currentTime))
        passes(15 * 60_000L - 1_000)

        timer.set(null)
        passes(60_000)

        assertEquals(1f, volume)
        assertEquals(0, pauses)
    }

    @Test
    fun `a new time replaces the old one`() = runTest {
        val timer = timer()
        timer.set(sleepIn(15, currentTime))
        timer.set(sleepIn(30, currentTime))

        passes(20 * 60_000L)
        assertEquals(0, pauses)
        passes(10 * 60_000L)
        assertEquals(1, pauses)
    }

    @Test
    fun `a timer that ran out while the phone slept does not stop what plays next`() = runTest {
        val timer = timer()
        timer.set(sleepIn(15, currentTime))
        passes(1_000)
        slept = 60 * 60_000L

        timer.onPlay()
        passes(60_000)

        assertNull(state.value)
        assertEquals(0, pauses)
    }

    @Test
    fun `only a timer for this audio stops at its end, and only once`() = runTest {
        val timer = timer()
        assertFalse(timer.onTrackEnd())
        timer.set(sleepIn(15, currentTime))
        assertFalse(timer.onTrackEnd())

        timer.set(Sleep.AfterTrack)
        assertTrue(timer.stopsAfterTrack)
        assertTrue(timer.onTrackEnd())
        assertFalse(timer.onTrackEnd())
    }

    @Test
    fun `the chip shows what is left`() {
        assertEquals("Timer", sleepLabel(null, 0))
        assertEquals("Timer 15:00", sleepLabel(sleepIn(15, 0), 0))
        assertEquals("Timer 0:01", sleepLabel(sleepIn(15, 0), 15 * 60_000L - 1))
        assertEquals("Timer 0:00", sleepLabel(sleepIn(15, 0), 16 * 60_000L))
        assertEquals("Timer: setelah audio ini", sleepLabel(Sleep.AfterTrack, 0))
    }
}
