package com.downloader.app.extractor

import android.content.Context
import android.content.SharedPreferences
import com.downloader.app.extractor.ytdlp.forgetLostUpdate
import java.io.File
import org.junit.Assert.assertEquals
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

    @Test
    fun `a bundled program that was never updated changes nothing`() {
        versions.edit().remove("dlpVersion").commit()
        forget(folder.newFile().apply { writeText(bundled) })
        assertTrue(checks.contains("checked_at"))
    }
}
