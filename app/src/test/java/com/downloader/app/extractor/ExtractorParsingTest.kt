package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.pinedrama.PineDramaApi
import com.downloader.app.extractor.ytdlp.Selector
import com.downloader.app.extractor.ytdlp.StreamProgress
import com.downloader.app.extractor.ytdlp.classifyYtDlpError
import com.downloader.app.extractor.ytdlp.imageUrl
import com.downloader.app.extractor.ytdlp.parseMedia
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractorParsingTest {
    private fun json(text: String) = parseObject(text)!!

    @Test
    fun `episode access needs a clear sign`() {
        fun access(fields: String) = PineDramaApi.accessOf(json("{$fields}"))
        assertEquals(EpisodeAccess.LIMITED_FREE, access(""""is_paid":true,"is_limited_free":true"""))
        assertEquals(EpisodeAccess.PURCHASED, access(""""is_paid":true,"has_purchased":true"""))
        assertEquals(EpisodeAccess.FREE, access(""""is_paid":false,"is_limited_free":false"""))
        assertEquals(EpisodeAccess.LOCKED, access(""""is_paid":true,"is_limited_free":false"""))
        assertEquals(EpisodeAccess.LOCKED, access(""""is_intro":false"""))
    }

    @Test
    fun `episode ids keep all digits and episodes are ordered`() {
        val episodes = PineDramaApi.parseEpisodes(
            json("""{"episode_list":[{"num":2,"video_id":7721641002838035733},{"num":1,"video_id":7721641002838035731}]}"""),
        )
        assertEquals(listOf("7721641002838035731", "7721641002838035733"), episodes.map { it.videoId })
    }

    @Test
    fun `drama video prefers resolution then h264`() {
        fun rate(url: String, width: Int, h265: Int, bits: Int) =
            """{"bit_rate":$bits,"is_bytevc1":$h265,"play_addr":{"width":$width,"height":1920,"url_list":["https://$url"]}}"""
        val video = PineDramaApi.parseVideo(
            json(
                """{"video_list":[{"collection_id":5,"video":{"aweme":{"paid_content_info":{"collection_name":"Judul"},
                "video":{"play_addr":{"url_list":["https://default"]},
                "bit_rate":[${rate("low", 576, 0, 900)},${rate("hevc", 1080, 1, 800)},${rate("avc", 1080, 0, 700)}]}}}}]}""",
            ),
        )!!
        assertEquals(listOf("https://avc", "https://default"), video.playUrls(1080))
        assertEquals(listOf("https://low", "https://default"), video.playUrls(720))
        assertEquals("all are too large", listOf("https://low", "https://default"), video.playUrls(360))
        assertEquals("Judul", video.collectionName)
        assertEquals("5", video.collectionId)
        assertNull(PineDramaApi.parseVideo(json("""{"video_list":[]}""")))
    }

    @Test
    fun `quality size adds sound to silent video and stays empty when unknown`() {
        val media = parseMedia(
            json(
                """{"title":"T","formats":[
                {"vcodec":"avc1","acodec":"none","width":1920,"height":1080,"ext":"mp4","filesize":1000},
                {"vcodec":"vp9","acodec":"none","width":1920,"height":1080,"ext":"webm","filesize":5000},
                {"vcodec":"avc1","acodec":"aac","width":1280,"height":720,"ext":"mp4","filesize_approx":700.5},
                {"vcodec":"avc1","acodec":"none","width":640,"height":360,"ext":"mp4"},
                {"vcodec":"avc1","acodec":"none","width":426,"height":240,"ext":"mp4","filesize":300},
                {"vcodec":"avc1","acodec":"aac","width":426,"height":240,"ext":"mp4","filesize":350},
                {"vcodec":"none","acodec":"aac","ext":"m4a","filesize":100}]}""",
            ),
            ParsedLink("https://x", Platform.YOUTUBE),
        ) as ResolvedMedia.Single
        assertEquals(listOf(1100L, 700L, null, 400L, 100L, null), media.options.map { it.sizeBytes })
    }

    @Test
    fun `vertical video is named by its short side`() {
        val media = parseMedia(
            json(
                """{"title":"T","duration":12.5,"formats":[
                {"vcodec":"avc1","acodec":"none","width":1080,"height":1920,"ext":"mp4"},
                {"vcodec":"avc1","acodec":"none","width":720,"height":1280,"ext":"mp4"},
                {"vcodec":"none","acodec":"aac","ext":"m4a"},{"vcodec":"none","acodec":"none","ext":"mhtml","width":48,"height":27}]}""",
            ),
            ParsedLink("https://x", Platform.YOUTUBE),
        ) as ResolvedMedia.Single
        assertEquals(listOf("1080p", "720p", "Audio M4A", "Audio MP3"), media.options.map { it.label })
        assertEquals(12, media.durationSeconds)
    }

    @Test
    fun `instagram carousel mixes photos and videos`() {
        val post = json(
            """{"_type":"playlist","title":"Post by nasa","description":"\nBulan\nbaris dua","entries":[
            {"formats":[],"thumbnails":[{"url":"https://small"},{"url":"https://big"}]},
            {"formats":[{"ext":"mp4"}],"thumbnails":[{"url":"https://cover"}]}]}""",
        )
        val media = parseMedia(post, ParsedLink("https://x", Platform.INSTAGRAM)) as ResolvedMedia.Gallery
        assertEquals("Bulan", media.title)
        assertEquals(listOf(MediaKind.IMAGE, MediaKind.VIDEO), media.items.map { it.kind })
        assertEquals("https://big", imageUrl(post, Selector.decode(media.items[0].selector) as Selector.Image))
        assertEquals(Selector.EntryVideo(1), Selector.decode(media.items[1].selector))
    }

    @Test
    fun `tiktok photos keep their order and ignore the music`() {
        val post = json(
            """{"title":"T","formats":[{"vcodec":"none","acodec":"aac"}],
            "thumbnails":[{"id":"photo-10","url":"https://10"},{"id":"photo-2","url":"https://2"}]}""",
        )
        val media = parseMedia(post, ParsedLink("https://x", Platform.TIKTOK)) as ResolvedMedia.Gallery
        assertEquals(listOf("https://2", "https://10"), media.items.map { it.thumbnailUrl })
        assertEquals("https://10", imageUrl(post, Selector.decode(media.items[1].selector) as Selector.Image))
    }

    @Test
    fun `selectors survive a round trip`() {
        listOf(
            Selector.Video(1080), Selector.Video(null), Selector.Audio("mp3"),
            Selector.Image(3, null), Selector.Image(0, 4), Selector.EntryVideo(2),
        ).forEach { assertEquals(it, Selector.decode(it.encode())) }
    }

    @Test
    fun `real error messages are understood`() {
        mapOf(
            "Sign in to confirm you’re not a bot. Use --cookies" to DownloadError.RATE_LIMITED,
            "Instagram sent an empty media response. use --cookies" to DownloadError.RATE_LIMITED,
            "[TikTok] 1: Your IP address is blocked from accessing this post" to DownloadError.REGION_BLOCKED,
            "Unable to download API page: [Errno 7] No address associated with hostname" to DownloadError.NO_INTERNET,
            "You do not have permission to view this post. Log into an account" to DownloadError.PRIVATE,
            "Unsupported URL: https://x" to DownloadError.UNSUPPORTED_LINK,
            "Video unavailable" to DownloadError.NOT_FOUND,
            "[Errno 28] No space left on device" to DownloadError.STORAGE_FULL,
            "something else" to DownloadError.UNKNOWN,
        ).forEach { (message, expected) -> assertEquals(message, expected, classifyYtDlpError(message)) }
    }

    @Test
    fun `progress never goes back between picture and sound`() {
        val seen = mutableListOf<Int?>()
        val progress = StreamProgress(seen::add)
        progress.onLine(-1f, "[youtube] x")
        progress.onLine(0f, "[download] Destination: a")
        progress.onLine(100f, "[download] 100%")
        progress.onLine(100f, "[download] Destination: b")
        progress.onLine(50f, "[download] 50%")
        progress.onLine(100f, "[download] 100%")
        assertEquals(listOf<Int?>(90, 95, 99), seen)
    }

    @Test
    fun `only refusals are retried`() = runTest {
        var calls = 0
        assertEquals("ok", retryWhenRefused { if (++calls < 3) throw DownloadException(DownloadError.RATE_LIMITED, "") else "ok" })
        calls = 0
        val failure = runCatching { retryWhenRefused { calls++; throw DownloadException(DownloadError.PRIVATE, "") } }
        assertTrue(failure.isFailure)
        assertEquals(1, calls)
    }
}
