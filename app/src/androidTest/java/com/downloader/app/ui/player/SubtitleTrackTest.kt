package com.downloader.app.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubtitleTrackTest {
    private fun offers(language: String?, flags: Int = 0) =
        isOfferedSubtitle(Format.Builder().setLanguage(language).setSelectionFlags(flags).build())

    /** Media3 has its own spelling for Indonesian, and FFmpeg writes "ind" into the file. */
    @Test
    fun indonesianCountsHoweverItIsSpelled() {
        assertTrue(offers("ind"))
        assertTrue(offers("id"))
    }

    @Test
    fun otherLanguagesCountOnlyAsTheDefault() {
        assertTrue(offers("en", C.SELECTION_FLAG_DEFAULT))
        assertFalse(offers("en"))
        assertFalse(offers(null))
    }
}
