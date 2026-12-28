package com.downloader.app.storage

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.whatsapp.EXTERNAL_STORAGE_AUTHORITY
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PickedFolderTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication()
    private val tree: Uri = DocumentsContract.buildTreeDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:Simpanin")
    private val storage = AndroidMediaStorage(app) { tree.toString() }
    private val picked = PickedFolder(app)
    private val meta = MediaMeta(Platform.TIKTOK, MediaKind.VIDEO, null, "#fyp", "mp4")
    private lateinit var documents: FakeDocuments
    private lateinit var folder: File

    @Before
    fun setUp() {
        documents = FakeDocuments.install(temp.newFolder("storage"))
        folder = File(documents.root, "Simpanin").apply { mkdir() }
        assertTrue(picked.accept(tree))
    }

    private suspend fun save(text: String): StoredMedia =
        storage.save(temp.newFile().apply { writeText(text) }, meta, toGallery = true)

    private fun namesIn(path: String): Set<String> = File(folder, path).list().orEmpty().toSet()

    @Test
    fun `a file goes to the folder of its platform and can be read back`() = runTest {
        val saved = save("isi")

        assertTrue(saved.inGallery)
        assertEquals(3L, saved.sizeBytes)
        assertEquals("isi", File(folder, "TikTok/#fyp.mp4").readText())
        assertEquals("isi", picked.openInputStream(saved.uri).use { it.readBytes().decodeToString() })
        assertTrue(storage.exists(saved))
        assertFalse(storage.isGone(saved))
        assertTrue(storage.isInCurrentFolder(saved))
    }

    @Test
    fun `an existing folder is used again even if its case differs`() = runTest {
        File(folder, "tiktok").mkdir()

        save("isi")

        assertEquals(setOf("tiktok"), namesIn("."))
        assertEquals(setOf("#fyp.mp4"), namesIn("tiktok"))
    }

    @Test
    fun `numbering goes on where Android gives up`() = runTest {
        val count = FakeDocuments.NAMES + 3

        val saved = List(count) { save("isi $it") }

        assertEquals(count, saved.map { it.uri }.toSet().size)
        assertEquals(List(count) { formatFileName("#fyp", "mp4", it) }.toSet(), namesIn("TikTok"))
        assertEquals("isi ${count - 1}", File(folder, "TikTok/#fyp (${count - 1}).mp4").readText())
    }

    @Test
    fun `deleting removes the file, and doing it twice is fine`() = runTest {
        val saved = save("isi")

        repeat(2) { storage.delete(saved) }

        assertEquals(emptySet<String>(), namesIn("TikTok"))
        assertTrue(storage.isGone(saved))
    }

    @Test
    fun `a file deleted by hand is gone`() = runTest {
        val saved = save("isi")

        assertTrue(File(folder, "TikTok/#fyp.mp4").delete())

        assertFalse(storage.exists(saved))
        assertTrue(storage.isGone(saved))
    }

    @Test
    fun `a file that cannot be checked is not gone`() = runTest {
        val saved = save("isi")

        documents.failure = SecurityException("no access")

        assertFalse(storage.exists(saved))
        assertFalse(storage.isGone(saved))
    }

    @Test
    fun `without permission a file is out of reach, not gone`() = runTest {
        val saved = save("isi")
        assertTrue(File(folder, "TikTok/#fyp.mp4").delete())

        app.contentResolver.releasePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )

        assertFalse(storage.isGone(saved))
        assertTrue(runCatching { storage.delete(saved) }.exceptionOrNull() is IOException)
    }

    @Test
    fun `a failure leaves nothing behind`() = runTest {
        val result = runCatching {
            picked.write(tree.toString(), meta, "video/mp4") {
                assertTrue(namesIn("TikTok").single().startsWith("."))
                throw IOException("putus")
            }
        }

        assertEquals("putus", result.exceptionOrNull()?.message)
        assertEquals(emptySet<String>(), namesIn("TikTok"))
    }

    @Test
    fun `only leftovers in the app's own folders are deleted`() = runTest {
        val saved = save("isi")
        val leftovers = listOf("TikTok", "pinedrama/Cinta").map(::part)
        val others = listOf("Liburan", "Liburan/TikTok").map(::part) + File(folder, "TikTok/.film.part").apply { writeText("x") }

        storage.deleteLeftovers()

        assertEquals(emptyList<File>(), leftovers.filter(File::exists))
        assertEquals(others, others.filter(File::exists))
        assertTrue(storage.exists(saved))
    }

    @Test
    fun `a file that is being written survives the cleanup`() = runTest {
        picked.write(tree.toString(), meta, "video/mp4") { output ->
            storage.deleteLeftovers()
            output.write(1)
            1L
        }

        assertEquals(1L, File(folder, "TikTok/#fyp.mp4").length())
    }

    private fun part(path: String): File {
        val dir = File(folder, path).apply { mkdirs() }
        return File(dir, ".${UUID.randomUUID()}.part").apply { writeText("x") }
    }
}
