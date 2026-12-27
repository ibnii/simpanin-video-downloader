package com.downloader.app.storage

import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SaveFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val root get() = File(folder.root, "Simpanin")
    private val meta = MediaMeta(Platform.PINEDRAMA, MediaKind.VIDEO, "Cinta", "Episode 1", "mp4")

    private suspend fun save(text: String) = saveFile(root, meta) { output ->
        output.write(text.encodeToByteArray())
        text.length.toLong()
    }

    @Test
    fun `creates the folder and its subfolders`() = runTest {
        val saved = save("isi")

        assertEquals(File(root, "PineDrama/Cinta/Episode 1.mp4"), saved.file)
        assertEquals(3L, saved.sizeBytes)
        assertEquals("isi", saved.file.readText())
    }

    @Test
    fun `files that finish together never overwrite each other`() = runTest {
        val texts = List(20) { "isi $it" }

        val saved = texts.map { async(Dispatchers.IO) { save(it) } }.awaitAll()

        assertEquals(texts.toSet(), saved.map { it.file.readText() }.toSet())
        assertEquals(20, saved.first().file.parentFile!!.list()!!.size)
    }

    @Test
    fun `nothing is visible while writing, and a failure leaves nothing`() = runTest {
        val dir = File(root, "PineDrama/Cinta")
        val result = runCatching {
            saveFile(root, meta) {
                assertTrue(dir.list()!!.all { name -> name.startsWith(".") })
                throw IOException("putus")
            }
        }

        assertEquals("putus", result.exceptionOrNull()?.message)
        assertEquals(0, dir.list()!!.size)
    }

    @Test
    fun `a folder hidden from the gallery keeps its marker on the next use`() {
        val dir = File(root, "Pribadi")

        repeat(2) { hideFromGallery(dir) }

        assertEquals(listOf(".nomedia"), dir.list()!!.toList())
    }
}
