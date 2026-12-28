package com.downloader.app.storage

import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import java.io.File
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Against Android's own folder access, which only a person can grant: first pick any folder in the debug app under
 * Pengaturan > Folder unduhan. Without one these tests are skipped.
 */
@RunWith(AndroidJUnit4::class)
class PickedFolderOnPhoneTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tree = context.contentResolver.persistedUriPermissions.map { it.uri }
        .firstOrNull { PickedFolder.isDocument(it) && PickedFolder(context).isUsable(it.toString()) }?.toString()
    private val storage = AndroidMediaStorage(context) { tree }
    private val saved = mutableListOf<StoredMedia>()
    private val meta =
        MediaMeta(Platform.TIKTOK, MediaKind.IMAGE, "StorageTest-${UUID.randomUUID()}", "#fyp", "jpg")

    @Before
    fun needsAFolder() = assumeNotNull(tree)

    @After
    fun tearDown(): Unit = runBlocking { saved.forEach { storage.delete(it) } }

    private suspend fun save(text: String): StoredMedia {
        val temp = File(context.cacheDir, "test-${UUID.randomUUID()}").apply { writeText(text) }
        return storage.save(temp, meta, toGallery = true).also { synchronized(saved) { saved += it } }
    }

    private fun read(media: StoredMedia) =
        context.contentResolver.openInputStream(media.uri.toUri())!!.use { it.readBytes().decodeToString() }

    @Test
    fun manyFilesWithTheSameNameAreAllSaved(): Unit = runBlocking {
        val texts = List(36) { "file $it" }
        val files = texts.take(30).map { save(it) } + texts.drop(30).map { async { save(it) } }.awaitAll()

        assertTrue(files.all { DocumentsContract.getTreeDocumentId(it.uri.toUri()) == PickedFolder.folderId(checkNotNull(tree)) })
        assertEquals(36, files.map { it.uri }.toSet().size)
        assertEquals(texts, files.map(::read))
    }

    @Test
    fun onlyADeletedFileIsGone(): Unit = runBlocking {
        val deleted = save("deleted")
        val kept = save("kept")
        assertFalse(storage.isGone(deleted))

        assertTrue(DocumentsContract.deleteDocument(context.contentResolver, deleted.uri.toUri()))

        assertTrue(storage.isGone(deleted))
        assertFalse(storage.exists(deleted))
        assertFalse(storage.isGone(kept))
    }

    @Test
    fun aFinishedFileSurvivesTheCleanup(): Unit = runBlocking {
        val kept = save("kept")

        storage.deleteLeftovers()

        assertTrue(storage.exists(kept))
    }
}
