package com.downloader.app.ui.common

import com.downloader.app.ui.player.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedTest {
    @Test
    fun stepsOfATenthUpToTwoAndOfTwoTenthsUpToThree() = assertEquals(
        listOf("1x", "1,1x", "1,2x", "1,3x", "1,4x", "1,5x", "1,6x", "1,7x", "1,8x", "1,9x", "2x", "2,2x", "2,4x", "2,6x", "2,8x", "3x"),
        SPEEDS.map(::speedLabel),
    )

    @Test
    fun theButtonsGoToTheNextStepAndStopAtTheEnds() {
        assertEquals(2.2f, nextSpeed(2f, faster = true))
        assertEquals(1.9f, nextSpeed(2f, faster = false))
        assertEquals(1f, nextSpeed(0.75f, faster = true))
        assertNull(nextSpeed(3f, faster = true))
        assertNull(nextSpeed(1f, faster = false))
    }

    @Test
    fun holdingThePictureIsNeverSlowerThanTheChosenSpeed() {
        assertEquals(2f, Playback(speed = 1.9f).fastSpeed)
        assertEquals(3f, Playback(speed = 2f).fastSpeed)
        assertEquals(3f, Playback(speed = 3f).fastSpeed)
    }
}
