package com.downloader.app.ui.collection

import org.junit.Assert.assertEquals
import org.junit.Test

class DragToSelectTest {
    private val order = listOf(11L, 12L, 13L, 14L, 15L)

    @Test
    fun `everything between the first and the last episode is selected`() {
        assertEquals(setOf(12L, 13L, 14L), selectAcross(order, emptySet(), from = 12, to = 14))
        assertEquals("upwards", setOf(12L, 13L, 14L), selectAcross(order, emptySet(), from = 14, to = 12))
        assertEquals("back at the start", setOf(12L), selectAcross(order, emptySet(), from = 12, to = 12))
    }

    @Test
    fun `earlier choices stay`() =
        assertEquals(setOf(11L, 14L, 15L), selectAcross(order, setOf(11L), from = 14, to = 15))

    @Test
    fun `an episode that is gone changes nothing`() =
        assertEquals(setOf(11L), selectAcross(order, setOf(11L), from = 99, to = 15))
}
