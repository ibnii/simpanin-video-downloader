package com.downloader.app.extractor

import android.content.Context
import android.content.SharedPreferences
import com.downloader.app.extractor.ytdlp.forgetLostUpdate
import com.downloader.app.extractor.ytdlp.unpackProgram
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class YtDlpLostUpdateTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bundled = "bundled"

    private fun preferences(name: String, vararg values: Pair<String, String>): SharedPreferences =
        RuntimeEnvironment.getApplication().getSharedPreferences(name, Context.MODE_PRIVATE).also { preferences ->
            preferences.edit().apply { values.forEach { (key, value) -> putString(key, value) } }.commit()
        }

    private val versions = preferences(
        "versions",
        "dlpVersion" to "2026.12.12",
        "dlpVersionName" to "yt-dlp 2026.12.12",
        "pythonLibVersion" to "1",
    )
    private val checks = preferences("checks", "checked_at" to "1")

    private fun forget(program: File) = forgetLostUpdate(program, bundled.length.toLong(), versions, checks)

    private fun assertForgotten() {
        assertEquals("only yt-dlp was lost", setOf("pythonLibVersion"), versions.all.keys)
        assertTrue(checks.all.isEmpty())
    }

    @Test
    fun `a missing program takes its version along`() {
        forget(File(folder.root, "missing/yt-dlp"))
        assertForgotten()
    }

    @Test
    fun `a folder without the program counts as missing`() {
        forget(File(folder.newFolder("yt-dlp"), "yt-dlp"))
        assertForgotten()
    }

    @Test
    fun `the bundled program does not keep the version of a newer one`() {
        forget(folder.newFile().apply { writeText(bundled) })
        assertForgotten()
    }

    @Test
    fun `an updated program keeps its version`() {
        forget(folder.newFile().apply { writeText("a newer program") })
        assertEquals("2026.12.12", versions.getString("dlpVersion", null))
        assertTrue(checks.contains("checked_at"))
    }

    private fun zip(vararg names: String) = folder.newFile().apply {
        // yt-dlp's file starts with a line for the shell.
        val content = ByteArrayOutputStream()
        ZipOutputStream(content).use { zip -> names.forEach { zip.putNextEntry(ZipEntry(it)); zip.write(it.toByteArray()) } }
        writeBytes("#!/usr/bin/env python3\n".toByteArray() + content.toByteArray())
    }

    @Test
    fun `an unpacked program keeps its version`() {
        val program = File(folder.root, "yt-dlp")
        unpackProgram(zip("__main__.py", "yt_dlp/utils/a.py"), program)
        assertEquals("yt_dlp/utils/a.py", File(program, "yt_dlp/utils/a.py").readText())
        forget(program)
        assertEquals("2026.12.12", versions.getString("dlpVersion", null))
    }

    @Test
    fun `an unpacked program that lost its files is removed`() {
        val program = folder.newFolder("yt-dlp", "yt_dlp").parentFile!!
        forget(program)
        assertForgotten()
        assertFalse(program.exists())
    }

    @Test
    fun `a file that is not yt-dlp is not unpacked`() {
        assertThrows(IOException::class.java) { unpackProgram(zip("other.py"), File(folder.root, "a")) }
        assertThrows(IOException::class.java) { unpackProgram(folder.newFile(), File(folder.root, "b")) }
        assertThrows(IOException::class.java) { unpackProgram(zip("__main__.py", "../../out.py"), File(folder.root, "c/d")) }
        assertFalse(File(folder.root, "out.py").exists())
    }

    @Test
    fun `a bundled program that was never updated changes nothing`() {
        versions.edit().remove("dlpVersion").commit()
        forget(folder.newFile().apply { writeText(bundled) })
        assertTrue(checks.contains("checked_at"))
    }
}
