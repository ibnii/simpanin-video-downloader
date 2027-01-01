package com.downloader.app.ui.settings

import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTextTest {
    @Test
    fun `the quality of Instagram can be set while every download asks`() {
        assertEquals(listOf(Platform.INSTAGRAM), videoQualityPlatforms(askQuality = true))
        assertEquals(listOf(Platform.YOUTUBE, Platform.TIKTOK, Platform.INSTAGRAM), videoQualityPlatforms(askQuality = false))
    }

    @Test
    fun `automatic episodes mention mobile data only when it can be used`() {
        assertEquals("Mati", episodesAheadSummary(0, wifiOnly = false))
        assertEquals("Jika sisa kurang dari 3 episode, tambah 3 lagi", episodesAheadSummary(3, wifiOnly = true))
        assertEquals("Jika sisa kurang dari 3 episode, tambah 3 lagi. Bisa memakai data seluler.", episodesAheadSummary(3, wifiOnly = false))
    }
}
