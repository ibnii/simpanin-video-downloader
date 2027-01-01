package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.extractor.ytdlp.continueIn
import com.downloader.app.extractor.ytdlp.dropStaleResults
import com.downloader.app.extractor.ytdlp.finishedFile
import com.downloader.app.extractor.ytdlp.isNeverRun
import com.downloader.app.extractor.ytdlp.isOrphan
import com.downloader.app.extractor.ytdlp.isYouTube
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class YtDlpFilesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val workDir get() = temporary.root

    private fun file(path: String, content: String = "x") = File(workDir, path).apply {
        parentFile!!.mkdirs()
        writeText(content)
    }

    private fun report(vararg files: File) = file("result.txt", files.joinToString("") { "${it.absolutePath}\n" })

    private fun failure(): DownloadError? = try {
        finishedFile(workDir)
        null
    } catch (e: DownloadException) {
        e.error
    }

    @Test
    fun `the finished file is the one yt-dlp reported`() {
        file("info.json")
        file("136+140/media.mp4")
        file("136+140/media.f136.mp4")
        file("137+140/media.f137.mp4.part")
        file("137+140/media.temp.mp4")
        val finished = file("137+140/media.mp4")
        report(finished)
        assertEquals(finished, finishedFile(workDir))
    }

    @Test
    fun `leftovers are never taken for the finished file`() {
        file("136+140/media.mp4")
        file("137+140/media.mp4.part")
        assertEquals(DownloadError.UNKNOWN, failure())
        report(file("137+140/media.mp4", content = ""))
        assertEquals("empty", DownloadError.UNKNOWN, failure())
        report(File(workDir, "137+140/gone.mp4"))
        assertEquals("missing", DownloadError.UNKNOWN, failure())
    }

    @Test
    fun `the result of an earlier attempt is forgotten but its files stay`() {
        val finished = file("137+140/media.mp4")
        val part = file("136+140/media.f136.mp4.part")
        report(finished)
        dropStaleResults(workDir)
        assertEquals(DownloadError.UNKNOWN, failure())
        assertTrue(finished.exists())
        assertTrue(part.exists())
    }

    @Test
    fun `a conversion that was cut off starts again from its source`() {
        val source = file("140/media.m4a")
        val half = file("140/media.mp3")
        dropStaleResults(workDir, convertsTo = "mp3")
        assertTrue(source.exists())
        assertFalse(half.exists())
    }

    @Test
    fun `a merge that was cut off starts again from both streams`() {
        val streams = listOf(file("137+140/media.f137.mp4"), file("137+140/media.f140.m4a"))
        val half = file("137+140/media.temp.mp4")
        dropStaleResults(workDir)
        assertFalse(half.exists())
        assertTrue(streams.all(File::exists))
    }

    @Test
    fun `only programs without a parent are orphans`() {
        assertTrue(isOrphan("4321 (libffmpeg.so) R 1 900 0 0 -1"))
        assertFalse("its python still runs", isOrphan("4321 (libffmpeg.so) R 4300 900 0 0 -1"))
        assertFalse("already ended", isOrphan("4321 (libffmpeg.so) Z 1 900 0 0 -1"))
        assertFalse("another program", isOrphan("77 (some (odd) name) S 1 77 0 0 -1"))
        assertFalse(isOrphan(""))
    }

    @Test
    fun `complete sound is kept`() {
        val converted = file("140/media.mp3")
        val source = file("251/media.m4a")
        dropStaleResults(workDir, convertsTo = "mp3")
        dropStaleResults(workDir, convertsTo = "m4a")
        assertTrue(converted.exists())
        assertTrue(source.exists())
    }

    @Test
    fun `a stream in pieces starts over but complete streams stay`() {
        val complete = file("500+301/media.f500.mp4")
        val single = file("137+140.https+https/media.f137.mp4.part")
        val pieces = listOf("media.f301.m4a.part", "media.f301.m4a.ytdl", "media.f301.m4a.part-Frag7", "media.f301.m4a.part-Frag8.part")
            .map { file("500+301/$it") }
        dropStaleResults(workDir)
        assertTrue(complete.exists())
        assertTrue(single.exists())
        assertEquals(emptyList<File>(), pieces.filter(File::exists))
    }

    private val dash = "299+140.http_dash_segments+http_dash_segments"

    /** Pieces of 10 bytes, described like YouTube's: the last one ends behind the file. */
    private fun describe(format: String, size: Int) = file(
        "info.json",
        (0 until size step 10).joinToString(",", """{"formats":[{"format_id":"$format","filesize":$size,"fragments":[""", "]}]}") {
            """{"url":"https://x/y?a=1&range=$it-${minOf(it + 9, size)}"}"""
        },
    )

    private fun note(path: String, index: Int) = file(path, """{"downloader": {"current_fragment": {"index": $index}}}""")

    @Test
    fun `a youtube stream continues after its last whole piece`() {
        describe("299", size = 45)
        val part = file("$dash/media.f299.mp4.part", "a".repeat(20) + "half")
        val note = note("$dash/media.f299.mp4.ytdl", 3)
        val piece = file("$dash/media.f299.mp4.part-Frag4.part")
        dropStaleResults(workDir)
        assertEquals("a".repeat(20), part.readText())
        assertEquals("""{"downloader": {"current_fragment": {"index": 2}}}""", note.readText())
        assertFalse(piece.exists())
    }

    @Test
    fun `whole pieces that wait for a slower one are kept`() {
        fun piece(name: String, length: Int) = file("$dash/media.f299.mp4.part-Frag$name", "a".repeat(length))
        describe("299", size = 45)
        val part = file("$dash/media.f299.mp4.part", "a".repeat(10))
        note("$dash/media.f299.mp4.ytdl", 1)
        val kept = listOf(piece("3", 10), piece("5", 5))
        val dropped = listOf(piece("1", 10), piece("2.part", 10), piece("4", 9), piece("6", 10))
        dropStaleResults(workDir)
        assertEquals(10, part.length().toInt())
        assertTrue(kept.all(File::exists))
        assertEquals(emptyList<File>(), dropped.filter(File::exists))
    }

    @Test
    fun `pieces are kept while the first one is missing`() {
        describe("299", size = 45)
        val part = file("$dash/media.f299.mp4.part", "")
        note("$dash/media.f299.mp4.ytdl", 0)
        val piece = file("$dash/media.f299.mp4.part-Frag2", "a".repeat(10))
        dropStaleResults(workDir)
        assertTrue(part.exists() && piece.exists())
    }

    @Test
    fun `sound alone continues too`() {
        describe("140", size = 45)
        val part = file("140.http_dash_segments/media.m4a.part", "a".repeat(30))
        note("140.http_dash_segments/media.m4a.ytdl", 3)
        dropStaleResults(workDir, convertsTo = "mp3")
        assertEquals(30, part.length().toInt())
    }

    @Test
    fun `a youtube stream that cannot be trusted starts over`() {
        fun isKept(content: String, index: Int?): Boolean {
            val part = file("$dash/media.f299.mp4.part", content)
            val note = File(workDir, "$dash/media.f299.mp4.ytdl").apply { delete() }
            val piece = file("$dash/media.f299.mp4.part-Frag5", "a".repeat(5))
            if (index != null) note("$dash/media.f299.mp4.ytdl", index)
            dropStaleResults(workDir)
            assertEquals("all or none", setOf(part.exists()), setOf(note.exists(), piece.exists()))
            return part.exists()
        }
        assertFalse("no description", isKept("a".repeat(20), 2))
        describe("299", size = 45)
        assertTrue(isKept("a".repeat(20), 2))
        assertFalse("another stream", isKept("a".repeat(40), 1))
        assertFalse("yt-dlp would append everything again", isKept("a".repeat(40), null))
        describe("298", size = 45)
        assertFalse("another format", isKept("a".repeat(20), 2))
    }

    @Test
    fun `a stream with missing pieces is never accepted`() {
        val request = YoutubeDLRequest("https://x").apply { continueIn(workDir) }
        assertTrue("--abort-on-unavailable-fragments" in request.buildCommand())
    }

    @Test
    fun `only links to youtube itself count as youtube`() {
        assertTrue(isYouTube("https://www.youtube.com/watch?v=jNQXAC9IVRw"))
        assertFalse(isYouTube("https://www.instagram.com/youtube.com/p/DW1nEqGEbhB/"))
    }

    @Test
    fun `only an unpacked program that was never compiled is new`() {
        assertFalse("not unpacked", isNeverRun(file("zip")))
        val program = file("yt-dlp/yt_dlp/extractor/youtube/_video.py").let { File(workDir, "yt-dlp") }
        assertTrue(isNeverRun(program))
        file("yt-dlp/yt_dlp/extractor/youtube/__pycache__/_video.cpython-312.pyc")
        assertFalse(isNeverRun(program))
    }
}
