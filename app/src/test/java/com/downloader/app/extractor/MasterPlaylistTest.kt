package com.downloader.app.extractor

import com.downloader.app.extractor.freereels.FetchedPlaylist
import com.downloader.app.extractor.freereels.describeStreams
import com.downloader.app.extractor.freereels.hasDub
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterPlaylistTest {
    private val original = """#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="en-US",DEFAULT=YES,URI="en.m3u8""""
    private val dub = """#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="id-ID",DEFAULT=NO,URI="id.m3u8""""
    private val high =
        """#EXT-X-STREAM-INF:BANDWIDTH=1620184,AVERAGE-BANDWIDTH=1564995,RESOLUTION=720x1280,CODECS="avc1.42c01f,mp4a.40.2",AUDIO="aud""""

    private fun describe(vararg lines: String) =
        describeStreams(FetchedPlaylist("#EXTM3U\n" + lines.joinToString("\n"), "https://cdn.example/a/b/master.m3u8?sig=1".toHttpUrl()))

    private fun formats(vararg lines: String): List<JsonElement> = describe(*lines).array("formats")

    private fun ids(vararg lines: String) = formats(*lines).map { it.string("format_id") }

    @Test
    fun `streams are described and named like yt-dlp does`() {
        val metadata = describe("#EXT-X-VERSION:3", original, dub, high, "s0.m3u8", "")
        assertEquals("Generic", metadata.string("extractor_key"))
        assertNull("yt-dlp would read the link again", metadata.string("webpage_url"))
        val (sound, dubbed, video) = metadata.array("formats")
        assertEquals(
            parseObject("""{"format_id":"aud-en-US","url":"https://cdn.example/a/b/en.m3u8","ext":"mp4","protocol":"m3u8_native","vcodec":"none"}"""),
            sound,
        )
        assertEquals("aud-id-ID", dubbed.string("format_id"))
        assertEquals(-2, dubbed.int("source_preference"))
        assertEquals(
            parseObject(
                """{"format_id":"1564","url":"https://cdn.example/a/b/s0.m3u8","ext":"mp4","protocol":"m3u8_native",
                    "tbr":1564.995,"width":720,"height":1280,"vcodec":"avc1.42c01f","acodec":"none"}""",
            ),
            video,
        )
        assertTrue(hasDub(metadata!!))
        assertFalse(hasDub(describe(original, high, "s0.m3u8")!!))
    }

    @Test
    fun `addresses are completed but never rewritten`() {
        fun url(line: String) = formats(high, line).single().string("url")
        assertEquals("https://cdn.example/a/b/s.m3u8?x=1", url("s.m3u8?x=1"))
        assertEquals("https://cdn.example/s.m3u8", url("/s.m3u8"))
        assertEquals("https://other.example/s.m3u8", url("//other.example/s.m3u8"))
        assertEquals("https://other.example/s.m3u8?q=a|b%2f", url("https://other.example/s.m3u8?q=a|b%2f"))
    }

    @Test
    fun `line ends and commas in quotes do not confuse the parser`() {
        val (sound, video) = formats(
            """#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="a,URI=x",URI="en.m3u8?a=1,2"""" + "\r",
            "$high\r",
            "# a comment\r",
            "s0.m3u8\r",
        )
        assertEquals("aud-a_URI=x", sound.string("format_id"))
        assertEquals("https://cdn.example/a/b/en.m3u8?a=1,2", sound.string("url"))
        assertEquals("avc1.42c01f", video.string("vcodec"))
        assertEquals("https://cdn.example/a/b/s0.m3u8", video.string("url"))
    }

    @Test
    fun `names are unique and a dub keeps its ending`() {
        assertEquals(
            listOf("aud-id-ID", "aud_2-id-ID", "1564", "1564_2", "1564_3"),
            ids(dub, dub.replace("id.m3u8", "id2.m3u8"), high, "a.m3u8", high, "b.m3u8", high, "c.m3u8"),
        )
        assertEquals(listOf("720p"), ids("""$high,NAME="720p"""", "a.m3u8"))
    }

    @Test
    fun `a picture is silent only if its sound is somewhere else`() {
        fun sound(vararg lines: String) = formats(*lines).last().string("acodec")
        assertEquals("none", sound(original, high, "s.m3u8"))
        assertEquals("no such group", "mp4a.40.2", sound(high, "s.m3u8"))
        assertEquals("the group has no address", "mp4a.40.2", sound(original.substringBefore(",URI"), high, "s.m3u8"))
        assertEquals("only sound", "mp4a.40.2", sound(original, high.replace("avc1.42c01f,", ""), "s.m3u8"))
    }

    @Test
    fun `missing codecs and sizes are left out`() {
        val video = formats(original, """#EXT-X-STREAM-INF:BANDWIDTH=800000,AUDIO="aud"""", "s.m3u8").last()
        assertEquals("800", video.string("format_id"))
        listOf("vcodec", "acodec", "width", "height").forEach { assertNull(it, video.string(it)) }
    }

    @Test
    fun `anything unusual is left to yt-dlp`() {
        assertNotNull(describe(high, "s.m3u8"))
        fun assertLeft(reason: String, vararg lines: String) = assertNull(reason, describe(*lines))
        assertLeft("no choice of streams", "#EXT-X-TARGETDURATION:4", "#EXTINF:4,", "s.ts")
        assertLeft("empty")
        assertLeft("protected", """#EXT-X-SESSION-KEY:METHOD=SAMPLE-AES,URI="skd://x"""", high, "s.m3u8")
        assertLeft("an address without a description", high, "s.m3u8", "t.m3u8")
        assertLeft("no bandwidth", """#EXT-X-STREAM-INF:RESOLUTION=720x1280,CODECS="avc1.42c01f"""", "s.m3u8")
        assertLeft("an unknown codec", high.replace("avc1.42c01f", "dvh1.05.01"), "s.m3u8")
        assertLeft("pictures in a group", original.replace("AUDIO", "VIDEO"), high, "s.m3u8")
        assertLeft("several groups of sound", high, "s.m3u8", high.replace("\"aud\"", "\"low\""), "t.m3u8")
        assertLeft("an address that cannot be completed", high, "data:text/plain,x")
        assertNull("no playlist", describeStreams(FetchedPlaylist("<html>#EXTM3U</html>", "https://x/".toHttpUrl())))
    }
}
