package com.downloader.app.extractor

import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.isIn
import com.downloader.app.extractor.ytdlp.Selector
import com.downloader.app.extractor.ytdlp.Subtitle
import com.downloader.app.extractor.ytdlp.parseMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleOptionsTest {
    private fun video(subtitles: String, automatic: String, platform: Platform = Platform.YOUTUBE) = parseMedia(
        parseObject(
            """{"title": "a", "language": "en", "subtitles": {$subtitles}, "automatic_captions": {$automatic},
                "formats": [{"vcodec": "avc1", "acodec": "mp4a", "width": 1280, "height": 720}]}""",
        )!!,
        ParsedLink("https://www.youtube.com/watch?v=a", platform),
    ) as ResolvedMedia.Single

    private fun ResolvedMedia.Single.names() = subtitles.map { it.selector }

    @Test
    fun `indonesian comes first and translations by youtube are left out`() {
        assertEquals(
            listOf("auto:en-orig"),
            video("", """"ab": [], "en-orig": [], "en": [], "id": [], "fr": []""").names(),
        )
        assertEquals(
            "what somebody wrote is better than what a machine heard",
            listOf("sub:id", "sub:ar", "sub:en"),
            video(""""en": [], "ar": [], "id": [], "live_chat": []""", """"en-orig": [], "en": [], "id": []""").names(),
        )
        assertEquals(listOf("sub:id", "auto:en-orig", "sub:ar"), video(""""ar": [], "id": []""", """"en-orig": [], "en": [], "id": []""").names())
        assertEquals("not every video marks what is spoken", listOf("auto:en"), video("", """"en": [], "id": []""").names())
    }

    @Test
    fun `languages have indonesian names`() {
        assertEquals(listOf("Indonesia", "Inggris"), video(""""id": []""", """"en-orig": []""").subtitles.map { it.label })
    }

    @Test
    fun `only youtube offers them`() = assertTrue(video(""""en": []""", "", Platform.TIKTOK).subtitles.isEmpty())

    @Test
    fun `the choice travels with the download and only with a video`() {
        val media = video(""""en": []""", "")
        val subtitle = media.subtitles.single()
        val spec = DownloadSpecs.single(media, media.options.first(), toGallery = true, subtitle)
        assertEquals(Selector.Video(720, Subtitle("en", isAutomatic = false)), Selector.decode(spec.selector))
        assertTrue(media.options.first().isIn(spec.selector))
        assertFalse(media.options.first().copy(selector = "video:72").isIn(spec.selector))
        val audio = DownloadSpecs.single(media, media.options.last(), toGallery = true, subtitle)
        assertEquals("audio:mp3", audio.selector)
    }

    @Test
    fun `selectors with and without subtitles survive a round trip`() {
        listOf(Selector.Video(720), Selector.Video(null), Selector.Video(1080, Subtitle("en-orig", true)), Selector.Video(null, Subtitle("zh-Hans", false)))
            .forEach { assertEquals(it, Selector.decode(it.encode())) }
    }
}
