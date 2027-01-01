package com.downloader.app

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextTest {
    private val link = "https://youtu.be/dQw4w9WgXcQ"

    @Test
    fun `a fresh share is read`() {
        assertEquals(link, sharedTextIn(0, link))
        assertEquals(link, sharedTextIn(Intent.FLAG_ACTIVITY_NEW_TASK, link))
    }

    @Test
    fun `a share repeated by the list of recent apps is ignored`() {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY
        assertNull(sharedTextIn(flags, link))
    }

    @Test
    fun `opening the app without a share holds no text`() {
        assertNull(sharedTextIn(0, null))
    }
}
