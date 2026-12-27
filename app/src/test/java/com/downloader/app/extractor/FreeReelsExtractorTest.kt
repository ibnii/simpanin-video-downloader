package com.downloader.app.extractor

import com.downloader.app.extractor.freereels.EpisodeSelector
import com.downloader.app.extractor.freereels.hasDub
import com.downloader.app.extractor.freereels.withSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeReelsExtractorTest {
    private fun json(text: String) = parseObject(text)!!

    @Test
    fun `the subtitle text travels unchanged inside the metadata`() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\n\"Halo,\"\nkata \\dia\n"
        val metadata = json("""{"title":"T","formats":[{"format_id":"1"}]}""")
        val result = parseObject(withSubtitle(metadata, "\uFEFF$srt").toString())
        val subtitle = result.obj("subtitles").array("id").single()
        assertEquals("srt", subtitle.string("ext"))
        assertEquals(srt, subtitle.string("data"))
        assertEquals(metadata["formats"], result!!["formats"])
        assertEquals("T", result.string("title"))
    }

    @Test
    fun `a dub is a sound format named after indonesian`() {
        fun formats(id: String, vcodec: String) = json("""{"formats":[{"format_id":"$id","vcodec":"$vcodec"}]}""")
        assertTrue(hasDub(formats("audio-id-ID", "none")))
        assertFalse(hasDub(formats("audio-id-ID", "avc1")))
        assertFalse(hasDub(formats("audio-zh-CN", "none")))
        assertFalse(hasDub(formats("stream_1", "none")))
        assertFalse(hasDub(json("{}")))
    }

    @Test
    fun `the selector says whether subtitles are wanted`() {
        assertEquals(EpisodeSelector("d", "e", wantsSubtitles = true), EpisodeSelector.decode("d:e"))
        assertEquals(EpisodeSelector("d", "e", wantsSubtitles = false), EpisodeSelector.decode("d:e:nosub"))
    }
}
