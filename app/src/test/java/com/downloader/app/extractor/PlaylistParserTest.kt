package com.downloader.app.extractor

import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.extractor.ytdlp.MAX_PLAYLIST
import com.downloader.app.extractor.ytdlp.isPlaylist
import com.downloader.app.extractor.ytdlp.parsePlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistParserTest {
    private val link = ParsedLink("https://www.youtube.com/playlist?list=PLBCF2DAC6FFB574DE", Platform.YOUTUBE)

    private fun parse(text: String): ResolvedMedia.Playlist? = parsePlaylist(parseObject(text)!!, link)

    private fun entry(id: String, fields: String = """"title":"Judul $id"""") = """{"_type":"url","id":"$id",$fields}"""

    private fun parseEntries(vararg entries: String) = parse("""{"entries":[${entries.joinToString(",")}]}""")!!

    @Test
    fun `a real list is read with its unavailable video`() {
        val playlist = parse(
            """{"_type":"playlist","title":"Google Search Stories","uploader":"Google Search Stories",
            "channel":"Google Search Stories","playlist_count":13,"availability":null,
            "thumbnails":[{"url":"https://i.ytimg.com/small.jpg"},{"url":"https://i.ytimg.com/large.jpg"}],
            "entries":[
            {"_type":"url","ie_key":"Youtube","id":"GvgqDSnpRQM","url":"https://www.youtube.com/watch?v=GvgqDSnpRQM",
            "title":"Andrew Willis, Skatepark Engineer","duration":90,"live_status":null,"availability":null,
            "thumbnails":[{"url":"https://i.ytimg.com/168.jpg","width":168},{"url":"https://i.ytimg.com/336.jpg","width":336}]},
            {"_type":"url","ie_key":"Youtube","id":"fIc_VEQ7Vo0","url":"https://www.youtube.com/watch?v=fIc_VEQ7Vo0",
            "title":null,"duration":null,"live_status":null,"availability":null,"thumbnails":[]}]}""",
        )!!
        assertEquals(link.url, playlist.sourceUrl)
        assertEquals("Google Search Stories", playlist.title)
        assertEquals("Google Search Stories", playlist.author)
        assertEquals("https://i.ytimg.com/large.jpg", playlist.thumbnailUrl)
        assertFalse(playlist.isCut)

        val (first, second) = playlist.videos
        assertEquals("https://www.youtube.com/watch?v=GvgqDSnpRQM", first.url)
        assertEquals("Andrew Willis, Skatepark Engineer", first.title)
        assertEquals("https://i.ytimg.com/336.jpg", first.thumbnailUrl)
        assertEquals(90, first.durationSeconds)
        assertTrue(first.isAvailable)
        assertEquals("Video tidak tersedia", second.title)
        assertNull(second.durationSeconds)
        assertFalse(second.isAvailable)
    }

    @Test
    fun `shorts get the watch address and a repeated video is listed once`() {
        val videos = parseEntries(
            entry("abc", """"title":"Pendek","url":"https://www.youtube.com/shorts/abc""""),
            entry("def"),
            entry("abc"),
        ).videos
        assertEquals(listOf("https://www.youtube.com/watch?v=abc", "https://www.youtube.com/watch?v=def"), videos.map { it.url })
        assertEquals("Pendek", videos.first().title)
    }

    @Test
    fun `videos that cannot be downloaded are marked and keep a readable title`() {
        val videos = parseEntries(
            entry("a", """"title":"[Private video]""""),
            entry("b", """"title":"[Deleted video]""""),
            entry("c", """"title":"Siaran","live_status":"is_live""""),
            entry("d", """"title":"Nanti","live_status":"is_upcoming""""),
            entry("e", """"title":"Anggota","availability":"subscriber_only""""),
            entry("f", """"title":"Masuk","availability":"needs_auth""""),
        ).videos
        assertEquals(listOf("Video privat", "Video dihapus", "Siaran", "Nanti", "Anggota", "Masuk"), videos.map { it.title })
        assertTrue(videos.none { it.isAvailable })
    }

    @Test
    fun `finished broadcasts and unlisted videos can be downloaded`() {
        val videos = parseEntries(
            entry("a", """"title":"Selesai","live_status":"was_live""""),
            entry("b", """"title":"Tidak publik","availability":"unlisted""""),
        ).videos
        assertTrue(videos.all { it.isAvailable })
    }

    @Test
    fun `a list longer than the limit is cut`() {
        fun isCut(count: Int) = parse("""{"playlist_count":$count,"entries":[${entry("a")}]}""")!!.isCut
        assertFalse(isCut(MAX_PLAYLIST))
        assertTrue(isCut(MAX_PLAYLIST + 1))
        assertFalse("unknown length", parseEntries(entry("a")).isCut)
    }

    @Test
    fun `every quality is offered without asking the videos`() {
        val options = parseEntries(entry("a")).options
        assertEquals(
            listOf("2160p", "1440p", "1080p", "720p", "480p", "360p", "Audio M4A", "Audio MP3"),
            options.map { it.label },
        )
        assertEquals("video:1080", options[2].selector)
        assertEquals(1080, options[2].height)
        assertEquals(listOf("audio:m4a", "audio:mp3"), options.filter { it.kind == MediaKind.AUDIO }.map { it.selector })
    }

    @Test
    fun `a list without videos is nothing`() {
        assertNull(parse("""{"title":"Kosong","entries":[]}"""))
        assertNull(parse("""{"title":"Kosong"}"""))
        assertNull(parse("""{"entries":[null,{"title":"Tanpa id"}]}"""))
    }

    @Test
    fun `only the address of a list is a list`() {
        assertTrue(isPlaylist(link.url))
        assertFalse(isPlaylist("https://www.youtube.com/watch?v=abc"))
        assertFalse(isPlaylist("https://www.tiktok.com/@a/video/1"))
    }
}
