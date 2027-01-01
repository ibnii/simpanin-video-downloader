package com.downloader.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeSpaceTest {
    @Test
    fun `a download needs room for two copies`() {
        assertTrue(hasRoomFor(1_000_000_000, 2_050_000_000))
        assertFalse(hasRoomFor(1_000_000_000, 2_049_999_999))
        assertTrue("an unknown size is no reason to warn", hasRoomFor(null, 0))
    }
}
