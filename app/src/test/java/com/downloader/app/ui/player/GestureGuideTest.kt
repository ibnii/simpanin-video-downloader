package com.downloader.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class GestureGuideTest {
    private fun result(gesture: String, isDrama: Boolean = false, landscape: Boolean = false, fastSpeed: Float = 2f) =
        gestures(isDrama, landscape, fastSpeed).toMap()[gesture]

    @Test
    fun `the guide says what the gestures do right now`() {
        assertEquals("Jeda atau putar", result("Ketuk"))
        assertEquals("Tampilkan atau sembunyikan kontrol", result("Ketuk", landscape = true))
        assertEquals("Putar dengan kecepatan 3x selama ditahan", result("Tahan", fastSpeed = 3f))
    }

    @Test
    fun `only a drama has other episodes`() {
        assertEquals(null, result("Geser ke atas atau bawah"))
        assertEquals("Episode berikutnya atau sebelumnya", result("Geser ke atas atau bawah", isDrama = true))
    }
}
