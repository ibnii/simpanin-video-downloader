package com.downloader.app.storage

import android.app.AppOpsManager
import android.os.Environment
import com.downloader.app.forgetFileRoots
import com.downloader.app.core.HOME_FOLDER
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowEnvironment

@RunWith(RobolectricTestRunner::class)
class HomeFolderTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication()
    private val storage = AndroidMediaStorage(app) { HOME_FOLDER }
    private val meta = MediaMeta(Platform.PINEDRAMA, MediaKind.VIDEO, "Cinta", "Episode 1", "mp4")
    private lateinit var home: File

    @Before
    fun setUp() {
        ShadowEnvironment.setExternalStorageDirectory(temp.newFolder("storage").toPath())
        // Android looks the access up for the first storage of the phone, and Robolectric has none by itself.
        ShadowEnvironment.addExternalDir("storage")
        forgetFileRoots()
        home = File(Environment.getExternalStorageDirectory(), "Simpanin")
        setAccess(true)
    }

    private fun setAccess(isAllowed: Boolean) {
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(
            "android:manage_external_storage",
            app.applicationInfo.uid,
            app.packageName,
            if (isAllowed) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED,
        )
    }

    private suspend fun save(text: String, toGallery: Boolean = true): StoredMedia =
        storage.save(temp.newFile().apply { writeText(text) }, meta, toGallery)

    @Test
    fun `a file for the gallery goes to its drama folder`() = runTest {
        val saved = save("isi")

        assertTrue(saved.inGallery)
        assertEquals(3L, saved.sizeBytes)
        assertEquals("video/mp4", saved.mimeType)
        assertEquals("isi", File(home, "PineDrama/Cinta/Episode 1.mp4").readText())
        assertFalse(File(home, ".nomedia").exists())
        assertTrue(storage.exists(saved))
        assertFalse(storage.isGone(saved))
        assertTrue(storage.isInCurrentFolder(saved))
    }

    @Test
    fun `a file kept out of the gallery is hidden and can be read back`() = runTest {
        val hidden = save("rahasia", toGallery = false)

        assertFalse(hidden.inGallery)
        assertTrue(File(home, "Pribadi/.nomedia").isFile)
        assertEquals("rahasia", File(home, "Pribadi/PineDrama/Cinta/Episode 1.mp4").readText())

        val shown = storage.copy(hidden, toGallery = true)

        assertTrue(shown.inGallery)
        assertEquals("rahasia", File(home, "PineDrama/Cinta/Episode 1.mp4").readText())
        assertTrue(storage.exists(hidden))
    }

    @Test
    fun `the same name gets a number`() = runTest {
        val first = save("satu")
        val second = save("dua")

        assertNotEquals(first.uri, second.uri)
        assertEquals("satu", File(home, "PineDrama/Cinta/Episode 1.mp4").readText())
        assertEquals("dua", File(home, "PineDrama/Cinta/Episode 1 (1).mp4").readText())
    }

    @Test
    fun `deleting removes the file, and doing it twice is fine`() = runTest {
        val saved = save("isi")

        repeat(2) { storage.delete(saved) }

        assertFalse(File(home, "PineDrama/Cinta/Episode 1.mp4").exists())
        assertFalse(storage.exists(saved))
        assertTrue(storage.isGone(saved))
    }

    @Test
    fun `a file deleted by hand is gone`() = runTest {
        val saved = save("isi")

        assertTrue(File(home, "PineDrama/Cinta/Episode 1.mp4").delete())

        assertFalse(storage.exists(saved))
        assertTrue(storage.isGone(saved))
    }

    @Test
    fun `without access a file is out of reach, not gone`() = runTest {
        val saved = save("isi")
        // Android hides the files of the folder from the app as well.
        val hidden = File(home.parentFile, "hidden")
        assertTrue(home.renameTo(hidden))
        setAccess(false)

        assertFalse(storage.exists(saved))
        assertFalse(storage.isGone(saved))
        assertTrue(runCatching { storage.delete(saved) }.exceptionOrNull() is IOException)

        assertTrue(hidden.renameTo(home))
        setAccess(true)
        assertTrue(storage.exists(saved))
    }

    @Test
    fun `only leftovers of a killed process are deleted`() = runTest {
        val saved = save("isi")
        val leftovers = listOf("PineDrama", "PineDrama/Cinta", "Pribadi/TikTok").map { part(File(home, it)) }
        val others = listOf(
            File(home, "PineDrama/film.part"),
            File(home, "PineDrama/.film.part"),
            File(home, "PineDrama/${UUID.randomUUID()}.part"),
            File(home, "PineDrama/.${UUID.randomUUID()}.part.mp4"),
        ).onEach { it.writeText("x") } + part(File(home, "Liburan"))

        storage.deleteLeftovers()

        assertEquals(emptyList<File>(), leftovers.filter(File::exists))
        assertEquals(others, others.filter(File::exists))
        assertTrue(storage.exists(saved))
    }

    @Test
    fun `leftovers stay without access, and no folder is created for them`() = runTest {
        storage.deleteLeftovers()
        assertFalse(home.exists())

        val leftover = part(File(home, "TikTok"))
        setAccess(false)
        storage.deleteLeftovers()
        assertTrue(leftover.exists())
    }

    @Test
    fun `leftovers in the private folders are deleted too`() = runTest {
        val leftovers = listOfNotNull(app.getExternalFilesDir(null), app.filesDir).map { part(File(it, "media/TikTok")) }

        storage.deleteLeftovers()

        assertEquals(emptyList<File>(), leftovers.filter(File::exists))
    }

    @Test
    fun `a file that is being written survives the cleanup`() = runTest {
        val saved = saveFile(home, meta) { output ->
            storage.deleteLeftovers()
            output.write(1)
            1L
        }

        assertEquals(1L, saved.file.length())
    }

    private fun part(dir: File): File {
        dir.mkdirs()
        return File(dir, ".${UUID.randomUUID()}.part").apply { writeText("x") }
    }
}
