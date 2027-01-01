package com.downloader.app.download

import com.downloader.app.core.Platform
import com.downloader.app.core.WaitReason
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkWaitTest {
    @Test
    fun `mobile data holds downloads back only when Wi-Fi is required`() {
        assertEquals(WaitReason.WIFI, waitReason(isOnline = true, isMetered = true, isValidated = true, wifiOnly = true))
        assertEquals(WaitReason.TURN, waitReason(isOnline = true, isMetered = true, isValidated = true, wifiOnly = false))
        assertEquals(WaitReason.TURN, waitReason(isOnline = true, isMetered = false, isValidated = true, wifiOnly = true))
    }

    @Test
    fun `without a network the one that is needed is named`() {
        assertEquals(WaitReason.INTERNET, waitReason(isOnline = false, isMetered = true, isValidated = false, wifiOnly = false))
        assertEquals(WaitReason.WIFI, waitReason(isOnline = false, isMetered = true, isValidated = false, wifiOnly = true))
    }

    @Test
    fun `a network without internet is not enough`() {
        assertEquals(WaitReason.INTERNET, waitReason(isOnline = true, isMetered = false, isValidated = false, wifiOnly = true))
        assertEquals(WaitReason.INTERNET, waitReason(isOnline = true, isMetered = true, isValidated = false, wifiOnly = false))
        assertEquals(WaitReason.WIFI, waitReason(isOnline = true, isMetered = true, isValidated = false, wifiOnly = true))
    }

    @Test
    fun `a status never waits for a network`() = assertEquals(WaitReason.TURN, WaitReason.WIFI.of(Platform.WHATSAPP))
}
