package com.downloader.app.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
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
    fun `subtitles sit exactly where the user wants`() {
        assertEquals(200, subtitleBottom(width = 400, height = 800, aspect = null, percent = 25))
        assertEquals("low places are kept too", 40, subtitleBottom(width = 400, height = 800, aspect = null, percent = 5))
        assertEquals("a wide screen has less height to spare", 50, subtitleBottom(width = 800, height = 400, aspect = null, percent = 25))
    }

    @Test
    fun `subtitles are placed on the picture and not on the black bars`() {
        // A drama on a long phone: bars of 200 around a picture of 1600.
        assertEquals(200 + 256, subtitleBottom(width = 900, height = 2000, aspect = 9f / 16, percent = 16))
        assertEquals("a wide video on an upright screen", 300 + 50, subtitleBottom(width = 400, height = 800, aspect = 2f, percent = 25))
        assertEquals("bars at the sides do not matter", 50, subtitleBottom(width = 800, height = 400, aspect = 9f / 16, percent = 25))
        assertEquals("a wide screen with bars above and below", 100 + 25, subtitleBottom(width = 800, height = 400, aspect = 4f, percent = 25))
    }

    @Test
    fun `text without a background of its own gets an outline`() {
        assertFalse(SubtitleStyle().needsShadow)
        assertTrue(SubtitleStyle(background = null).needsShadow)
        assertTrue(SubtitleStyle(textColor = SubtitleColor.BLACK, background = SubtitleColor.BLACK).needsShadow)
        assertTrue(SubtitleStyle(textColor = SubtitleColor(0xFF101010)).needsShadow)
    }

    @Test
    fun `subtitles that are pictures are not offered`() {
        val pictures = Format.Builder().setSelectionFlags(C.SELECTION_FLAG_DEFAULT).setSampleMimeType(MimeTypes.APPLICATION_PGS).build()
        assertFalse(isOfferedSubtitle(pictures, isChosen = true))
        val whileReading = pictures.buildUpon().setSampleMimeType(MimeTypes.APPLICATION_MEDIA3_CUES).setCodecs(MimeTypes.APPLICATION_PGS).build()
        assertFalse(isOfferedSubtitle(whileReading))
        assertTrue(isOfferedSubtitle(pictures.buildUpon().setSampleMimeType(MimeTypes.APPLICATION_SUBRIP).build()))
    }
}
