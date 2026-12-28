package com.downloader.app.ui.player

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MayPlayTest {
    @Test
    fun `a video from another app is played through its content address`() = assertTrue(mayPlay(Intent.ACTION_VIEW, "content"))

    @Test
    fun `other addresses are refused`() {
        assertFalse(mayPlay(Intent.ACTION_VIEW, "file"))
        assertFalse(mayPlay(Intent.ACTION_VIEW, "https"))
        assertFalse(mayPlay(Intent.ACTION_VIEW, null))
    }

    @Test
    fun `an own download comes without an action`() = assertTrue(mayPlay(null, null))
}
