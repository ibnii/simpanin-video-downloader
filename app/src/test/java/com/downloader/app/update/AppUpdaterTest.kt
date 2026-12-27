package com.downloader.app.update

import java.io.File
import java.time.Instant
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppUpdaterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val json = """{"tag_name":"v1.2.0","published_at":"2026-12-26T20:45:55Z",
        "body":"Pembuka.\r\n\r\n## Yang berubah\r\n\r\n- Nama **Simpanin**.\r\n- Masuk ke `Movies`.\r\n\r\n## Batasan\r\n\r\n- Lama.",
        "assets":[
        {"name":"Simpanin-1.2.0-arm64-v8a.apk","size":88,"digest":"sha256:ABC","browser_download_url":"https://github.com/a/64.apk"},
        {"name":"Simpanin-1.2.0-armeabi-v7a.apk","size":81,"browser_download_url":"https://github.com/a/32.apk"}]}"""

    @Test
    fun releaseKeepsOnlyTheFirstListAndPicksThePreferredAbi() {
        val release = checkNotNull(parseRelease(json, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("1.2.0", release.version)
        assertEquals(Instant.parse("2026-12-26T20:45:55Z"), release.publishedAt)
        assertEquals(listOf("Nama Simpanin.", "Masuk ke Movies."), release.notes)
        assertEquals(AppRelease.Apk("https://github.com/a/64.apk", 88, "abc"), release.apk)
        assertEquals(AppRelease.Apk("https://github.com/a/32.apk", 81, null), parseRelease(json, listOf("armeabi-v7a"))?.apk)
    }

    @Test
    fun apkIsMissingForOtherPhonesOrHosts() {
        assertNull(checkNotNull(parseRelease(json, listOf("x86_64"))).apk)
        assertNull(checkNotNull(parseRelease(json.replace("https://github.com", "https://example.com"), listOf("arm64-v8a"))).apk)
        assertNull(parseRelease("""{"message":"Not Found"}""", listOf("arm64-v8a")))
        assertNull(parseRelease("<html>", listOf("arm64-v8a")))
    }

    @Test
    fun versionsAreComparedByNumber() {
        assertTrue(isNewer("1.10.0", "1.9.0"))
        assertTrue(isNewer("2", "1.9.9"))
        assertFalse(isNewer("1.1.0", "1.1.0"))
        assertFalse(isNewer("1.1", "1.1.0"))
        assertFalse(isNewer("1.0.9", "1.1.0"))
    }

    @Test
    fun anUpdateIsDeletedOnlyOnceTheInstallerNoLongerNeedsIt() {
        val updater = AppUpdater(OkHttpClient(), folder.root, emptyList())
        val apk = File(folder.root, "simpanin.apk").apply { writeText("x") }

        updater.clearOld(now = apk.lastModified() + 60_000)
        assertTrue(apk.exists())
        updater.clearOld(now = apk.lastModified() + 2 * 60 * 60_000)
        assertFalse(apk.exists())
    }
}
