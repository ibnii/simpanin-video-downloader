package com.downloader.app.storage

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidMediaStorageTest {
    private lateinit var context: Context
    private lateinit var storage: AndroidMediaStorage
    private lateinit var testFolder: String
    private val createdMedia = mutableListOf<StoredMedia>()
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        storage = AndroidMediaStorage(context)
        testFolder = "StorageTest-${UUID.randomUUID()}"
    }

    @After
    fun tearDown(): Unit = runBlocking {
        createdMedia.forEach { media ->
            storage.delete(media)
        }
        createdMedia.clear()
        tempFiles.forEach { file ->
            if (file.exists()) file.delete()
        }
        tempFiles.clear()

        val privateBase = context.getExternalFilesDir(null) ?: context.filesDir
        File(privateBase, "media/${Platform.PINEDRAMA.label}/$testFolder").deleteRecursively()
        File(privateBase, "media/${Platform.YOUTUBE.label}/$testFolder").deleteRecursively()
        File(privateBase, "media/${Platform.TIKTOK.label}/$testFolder").deleteRecursively()
    }

    @Test
    fun saveToGalleryAndReadBackMatchesExactly(): Unit = runBlocking {
        val payload = ByteArray(16 * 1024) { (it % 251).toByte() }
        val temp = createTempFileWith(payload, "mp4")
        val meta = MediaMeta(
            platform = Platform.YOUTUBE,
            kind = MediaKind.VIDEO,
            folder = testFolder,
            fileName = "gallery-sample",
            extension = "mp4",
        )

        val saved = storage.save(temp, meta, toGallery = true).also(createdMedia::add)

        assertTrue(saved.inGallery)
        assertEquals("video/mp4", saved.mimeType)
        assertEquals(payload.size.toLong(), saved.sizeBytes)
        assertTrue(storage.exists(saved))
        assertFalse("Temp file must be deleted after save succeeds", temp.exists())
        assertArrayEquals(payload, readBytes(saved.uri))
    }

    @Test
    fun saveToPrivateStorageWritesNoMediaAndMatchesExactly(): Unit = runBlocking {
        val payload = "private-audio-content".encodeToByteArray()
        val temp = createTempFileWith(payload, "mp3")
        val meta = MediaMeta(
            platform = Platform.YOUTUBE,
            kind = MediaKind.AUDIO,
            folder = testFolder,
            fileName = "private-sample",
            extension = "mp3",
        )

        val saved = storage.save(temp, meta, toGallery = false).also(createdMedia::add)

        assertFalse(saved.inGallery)
        assertTrue(saved.uri.startsWith("content://${context.packageName}.files/"))
        assertEquals("audio/mpeg", saved.mimeType)
        assertEquals(payload.size.toLong(), saved.sizeBytes)
        assertTrue(storage.exists(saved))
        assertFalse(temp.exists())
        assertArrayEquals(payload, readBytes(saved.uri))

        val privateBase = context.getExternalFilesDir(null) ?: context.filesDir
        assertTrue(File(privateBase, "media/.nomedia").isFile)
    }

    @Test
    fun saveToPrivateStorageResolvesSequentialAndConcurrentCollisions(): Unit = runBlocking {
        val meta = MediaMeta(
            platform = Platform.PINEDRAMA,
            kind = MediaKind.VIDEO,
            folder = testFolder,
            fileName = "episode",
            extension = "mp4",
        )

        val firstPayload = "first".encodeToByteArray()
        val secondPayload = "second".encodeToByteArray()
        val first = storage.save(createTempFileWith(firstPayload, "mp4"), meta, toGallery = false)
            .also(createdMedia::add)
        val second = storage.save(createTempFileWith(secondPayload, "mp4"), meta, toGallery = false)
            .also(createdMedia::add)

        assertNotEquals(first.uri, second.uri)
        assertTrue(Uri.parse(second.uri).lastPathSegment!!.endsWith(" (1).mp4"))
        assertArrayEquals(firstPayload, readBytes(first.uri))
        assertArrayEquals(secondPayload, readBytes(second.uri))

        val thirdPayload = "concurrent-a".encodeToByteArray()
        val fourthPayload = "concurrent-b".encodeToByteArray()
        val thirdTemp = createTempFileWith(thirdPayload, "mp4")
        val fourthTemp = createTempFileWith(fourthPayload, "mp4")

        val thirdDeferred = async { storage.save(thirdTemp, meta, toGallery = false) }
        val fourthDeferred = async { storage.save(fourthTemp, meta, toGallery = false) }
        val third = thirdDeferred.await().also(createdMedia::add)
        val fourth = fourthDeferred.await().also(createdMedia::add)

        assertNotEquals(third.uri, fourth.uri)
        assertArrayEquals(thirdPayload, readBytes(third.uri))
        assertArrayEquals(fourthPayload, readBytes(fourth.uri))
    }

    @Test
    fun copyBothDirectionsPreservesMetaAndKeepsSource(): Unit = runBlocking {
        val payload = ByteArray(8192) { ((it * 7) % 256).toByte() }
        val meta = MediaMeta(
            platform = Platform.TIKTOK,
            kind = MediaKind.IMAGE,
            folder = testFolder,
            fileName = "move-sample",
            extension = "png",
        )

        val initial = storage.save(createTempFileWith(payload, "png"), meta, toGallery = false)
            .also(createdMedia::add)

        val inGallery = storage.copy(initial, toGallery = true).also(createdMedia::add)
        assertTrue(inGallery.inGallery)
        assertEquals(meta, inGallery.meta)
        assertTrue(storage.exists(initial))
        assertTrue(storage.exists(inGallery))
        assertArrayEquals(payload, readBytes(inGallery.uri))

        val backToPrivate = storage.copy(inGallery, toGallery = false).also(createdMedia::add)
        assertFalse(backToPrivate.inGallery)
        assertEquals(meta, backToPrivate.meta)
        assertTrue(storage.exists(inGallery))
        assertTrue(storage.exists(backToPrivate))
        assertArrayEquals(payload, readBytes(backToPrivate.uri))
    }

    @Test
    fun deleteTwiceIsNotAnError(): Unit = runBlocking {
        val payload = "delete-me".encodeToByteArray()
        val galleryMeta = MediaMeta(
            platform = Platform.YOUTUBE,
            kind = MediaKind.IMAGE,
            folder = testFolder,
            fileName = "delete-gallery",
            extension = "jpg",
        )
        val gallerySaved = storage.save(createTempFileWith(payload, "jpg"), galleryMeta, toGallery = true)
            .also(createdMedia::add)
        storage.delete(gallerySaved)
        storage.delete(gallerySaved)
        assertFalse(storage.exists(gallerySaved))

        val privateMeta = galleryMeta.copy(fileName = "delete-private")
        val privateSaved = storage.save(createTempFileWith(payload, "jpg"), privateMeta, toGallery = false)
            .also(createdMedia::add)
        storage.delete(privateSaved)
        storage.delete(privateSaved)
        assertFalse(storage.exists(privateSaved))
    }

    @Test
    fun manyFilesWithTheSameNameAreAllSaved(): Unit = runBlocking {
        val meta = sameNameMeta()

        val saved = List(40) { save(meta, toGallery = true) }

        assertEquals(40, saved.map { it.uri }.toSet().size)
        assertEquals(List(40) { formatFileName("fyp", "jpg", it) }.toSet(), saved.map(::displayName).toSet())
    }

    @Test
    fun parallelSavesPastAndroidsLimitAllSucceed(): Unit = runBlocking {
        val meta = sameNameMeta()
        val before = List(31) { save(meta, toGallery = true) }

        val texts = List(8) { "parallel $it" }
        // Every result is recorded before a failure is reported, so that tearDown can delete it.
        val results = texts
            .map { text ->
                val temp = createTempFileWith(text.encodeToByteArray(), "jpg")
                async { runCatching { storage.save(temp, meta, toGallery = true) } }
            }
            .awaitAll()
        results.mapNotNullTo(createdMedia) { it.getOrNull() }
        val saved = results.map { it.getOrThrow() }

        assertEquals(39, (before + saved).map { it.uri }.toSet().size)
        assertEquals(39, (before + saved).map(::displayName).toSet().size)
        assertEquals(texts, saved.map { readBytes(it.uri).decodeToString() })
    }

    @Test
    fun onlyDeletedFilesAreGone(): Unit = runBlocking {
        val shown = save(sameNameMeta(), toGallery = true)
        val hidden = save(sameNameMeta(), toGallery = false)
        assertFalse(storage.isGone(shown))
        assertFalse(storage.isGone(hidden))

        assertEquals(1, context.contentResolver.delete(Uri.parse(shown.uri), null, null))
        assertTrue(File(privateTestFolder(), "fyp.jpg").delete())

        assertTrue(storage.isGone(shown))
        assertTrue(storage.isGone(hidden))
    }

    @Test
    fun onlyLeftoversOfAKilledProcessAreDeleted(): Unit = runBlocking {
        val saved = save(sameNameMeta(), toGallery = false)
        val leftover = File(privateTestFolder(), ".${UUID.randomUUID()}.part").apply { writeText("x") }
        val other = File(privateTestFolder(), "film.part").apply { writeText("x") }

        storage.deleteLeftovers()

        assertFalse(leftover.exists())
        assertTrue(other.exists())
        assertTrue(storage.exists(saved))
    }

    private fun sameNameMeta() = MediaMeta(
        platform = Platform.TIKTOK,
        kind = MediaKind.IMAGE,
        folder = testFolder,
        fileName = "fyp",
        extension = "jpg",
    )

    private suspend fun save(meta: MediaMeta, toGallery: Boolean): StoredMedia =
        storage.save(createTempFileWith("same-name".encodeToByteArray(), "jpg"), meta, toGallery).also(createdMedia::add)

    private fun privateTestFolder() =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "media/${Platform.TIKTOK.label}/$testFolder")

    private fun displayName(media: StoredMedia): String =
        context.contentResolver.query(Uri.parse(media.uri), arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)!!.use {
            it.moveToFirst()
            it.getString(0)
        }

    private fun createTempFileWith(content: ByteArray, extension: String): File {
        val file = File(context.cacheDir, "test-${UUID.randomUUID()}.$extension")
        file.writeBytes(content)
        tempFiles.add(file)
        return file
    }

    private fun readBytes(uriString: String): ByteArray =
        context.contentResolver.openInputStream(Uri.parse(uriString))!!.use { it.readBytes() }
}
