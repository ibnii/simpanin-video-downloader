package com.downloader.app.ui.settings

import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Test

class GallerySummaryTest {
    private val all = Platform.entries.toSet()

    @Test
    fun `names the shorter side of the choice`() {
        assertEquals("Semua platform", gallerySummary(all))
        assertEquals("Semua kecuali PineDrama", gallerySummary(all - Platform.PINEDRAMA))
        assertEquals("Semua kecuali TikTok dan WhatsApp", gallerySummary(all - Platform.TIKTOK - Platform.WHATSAPP))
        assertEquals("Hanya YouTube dan TikTok", gallerySummary(setOf(Platform.TIKTOK, Platform.YOUTUBE)))
        assertEquals("Hanya Instagram", gallerySummary(setOf(Platform.INSTAGRAM)))
        assertEquals("Tidak ada, hanya di Riwayat", gallerySummary(emptySet()))
    }
}
