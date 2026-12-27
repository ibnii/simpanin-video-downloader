package com.downloader.app.ui.player

import com.downloader.app.core.SubtitleColor
import com.downloader.app.core.SubtitleStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitlesTest {
    @Test
    fun `texts shown at the same time become lines`() {
        assertEquals("Halo\nApa kabar?", subtitleText(listOf("Halo", null, " Apa kabar? ")))
        assertNull(subtitleText(emptyList()))
        assertNull(subtitleText(listOf(null, "  ")))
    }

    @Test
    fun `subtitles sit where the user wants and never under the controls`() {
        assertEquals(200, subtitleBottom(width = 400, height = 800, controls = 0, percent = 25))
        assertEquals("the same place with controls", 200, subtitleBottom(width = 400, height = 800, controls = 150, percent = 25))
        assertEquals("the controls reach higher", 150, subtitleBottom(width = 400, height = 800, controls = 150, percent = 5))
        assertEquals("a wide screen has less height to spare", 50, subtitleBottom(width = 800, height = 400, controls = 0, percent = 25))
    }

    @Test
    fun `text without a background of its own gets an outline`() {
        assertFalse(SubtitleStyle().needsShadow)
        assertTrue(SubtitleStyle(background = null).needsShadow)
        assertTrue(SubtitleStyle(textColor = SubtitleColor.BLACK, background = SubtitleColor.BLACK).needsShadow)
        assertTrue(SubtitleStyle(textColor = SubtitleColor(0xFF101010)).needsShadow)
    }
}
