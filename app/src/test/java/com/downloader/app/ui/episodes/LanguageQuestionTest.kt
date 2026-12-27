package com.downloader.app.ui.episodes

import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageQuestionTest {
    private fun episodes(subtitled: Int, bare: Int) =
        List(subtitled + bare) { Episode("e$it", it + 1, EpisodeAccess.FREE, hasSubtitle = it < subtitled) }

    private fun series(hasDub: Boolean?) =
        ResolvedMedia.Series(Platform.FREEREELS, "u", "Drama", null, "d", episodes(10, 0), hasDub)

    private fun ask(hasDub: Boolean?, subtitled: Int, bare: Int, remembered: Boolean? = null) =
        languageQuestion(series(hasDub), episodes(subtitled, bare), remembered)

    @Test
    fun `nothing is asked when the platform does not say`() = assertNull(ask(null, 0, 3))

    @Test
    fun `a dub with subtitles asks until an answer is remembered`() {
        assertEquals(LanguageQuestion.SubtitlesWithDub, ask(true, 1, 2))
        assertNull(ask(true, 1, 2, remembered = true))
        assertNull(ask(true, 1, 2, remembered = false))
    }

    @Test
    fun `the other cases are always told`() {
        for (remembered in listOf(null, true, false)) {
            assertEquals(LanguageQuestion.DubOnly, ask(true, 0, 2, remembered))
            assertEquals(LanguageQuestion.SubtitlesOnly, ask(false, 2, 0, remembered))
            assertEquals(LanguageQuestion.NothingIndonesian(3, 10), ask(false, 7, 3, remembered))
        }
    }

    @Test
    fun `a remembered no only counts for dubbed dramas`() {
        assertFalse(wantsSubtitles(series(true), remembered = false))
        assertTrue(wantsSubtitles(series(true), remembered = null))
        assertTrue(wantsSubtitles(series(false), remembered = false))
        assertTrue(wantsSubtitles(series(null), remembered = false))
    }

    @Test
    fun `leaving subtitles out is part of the download`() {
        fun selectors(vararg withSubtitles: Boolean) = withSubtitles.map {
            DownloadSpecs.series(series(true), episodes(1, 0), toGallery = true, withSubtitles = it).single().selector
        }
        assertEquals(listOf("d:e0", "d:e0:nosub"), selectors(true, false))
        assertEquals("d:e0", DownloadSpecs.series(series(true), episodes(1, 0), toGallery = true).single().selector)
    }
}
