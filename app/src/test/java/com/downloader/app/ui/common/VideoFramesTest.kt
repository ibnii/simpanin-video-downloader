package com.downloader.app.ui.common

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.fetch.SourceFetchResult
import coil3.network.NetworkFetcher
import coil3.request.Options
import coil3.size.Size
import coil3.toCoilUri
import com.downloader.app.DownloaderApp
import java.io.File
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
class VideoFramesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val video = Uri.parse("content://$AUTHORITY/video")
    private val fetchers = VideoFrameFetcher.Factory()
    private lateinit var file: File

    @Before
    fun setUp() {
        file = folder.newFile("video.mp4").apply { writeText("first") }
        Robolectric.buildContentProvider(Files::class.java).create(AUTHORITY).get().file = file
        describe(width = 1080, height = 1920)
    }

    private fun describe(width: Int, height: Int, rotation: Int = 0) {
        val source = DataSource.toDataSource(app, video)
        ShadowMediaMetadataRetriever.addMetadata(source, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH, "$width")
        ShadowMediaMetadataRetriever.addMetadata(source, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT, "$height")
        ShadowMediaMetadataRetriever.addMetadata(source, MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION, "$rotation")
    }

    /** What the video gives when it is asked for a picture of exactly this size. */
    private fun show(color: Int, width: Int = 405, height: Int = 720) {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        ShadowMediaMetadataRetriever.addScaledFrame(DataSource.toDataSource(app, video), 0, width, height, picture)
    }

    private fun loader(directory: File = File(folder.root, "cache")) = ImageLoader.Builder(app)
        .diskCache(DiskCache.Builder().directory(directory.toOkioPath()).maxSizeBytes(10_000_000).build())
        .build()

    private fun ImageLoader.fetch(uri: Uri = video, size: Size = Size(300, 300)): ByteArray? = runBlocking {
        val result = fetchers.create(uri.toCoilUri(), Options(app, size), this@fetch)!!.fetch() as SourceFetchResult?
        result?.source?.use {
            assertEquals("image/jpeg", result.mimeType)
            it.source().readByteArray()
        }
    }

    @Test
    fun `a picture is taken out of a video only once`() {
        val loader = loader()
        show(RED)
        val first = loader.fetch()
        show(BLUE)

        assertNotNull(first)
        assertArrayEquals(first, loader.fetch())
    }

    @Test
    fun `another file at the same address gets its own picture`() {
        val loader = loader()
        show(RED)
        val first = loader.fetch()!!
        show(BLUE)
        file.writeText("another one")

        assertFalse(first.contentEquals(loader.fetch()))
    }

    @Test
    fun `the whole screen does not get the picture of a tile`() {
        val loader = loader()
        show(RED)
        show(RED, 1080, 1920)

        fun widthAt(size: Size) = loader.fetch(size = size)!!.let { BitmapFactory.decodeByteArray(it, 0, it.size).width }
        assertEquals(405, widthAt(Size(480, 853)))
        assertEquals(1080, widthAt(Size(1080, 2400)))
    }

    @Test
    fun `a turned video is measured the way it is shown`() {
        describe(width = 1920, height = 1080, rotation = 90)
        show(RED)

        assertNotNull(loader().fetch())
    }

    @Test
    fun `a cache that cannot be written still shows the picture`() {
        show(RED)

        assertNotNull(loader(directory = File(folder.newFile("not a folder"), "cache")).fetch())
    }

    @Test
    fun `a video without a picture fails`() {
        assertThrows(IllegalStateException::class.java) { loader().fetch() }
    }

    @Test
    fun `photos and links are left to Coil`() {
        assertNull(loader().fetch(Uri.parse("content://$AUTHORITY/photo")))
        assertNull(fetchers.create(Uri.parse("https://example.com/a.jpg").toCoilUri(), Options(app), loader()))
    }

    @Test
    fun `the app asks for the kept picture first and still loads links`() {
        val loader = DownloaderApp().newImageLoader(app)
        fun fetcherOf(uri: String) = loader.components.newFetcher(Uri.parse(uri).toCoilUri(), Options(app), loader)?.first

        assertTrue(fetcherOf("$video") is VideoFrameFetcher)
        assertTrue(fetcherOf("https://example.com/a.jpg") is NetworkFetcher)
    }

    @Test
    fun `the key changes with the file`() {
        val key = frameKey("content://a/1", length = 10, modifiedAt = 5, side = 720)

        assertNotEquals(key, frameKey("content://a/2", length = 10, modifiedAt = 5, side = 720))
        assertNotEquals(key, frameKey("content://a/1", length = 11, modifiedAt = 5, side = 720))
        assertNotEquals(key, frameKey("content://a/1", length = 10, modifiedAt = 6, side = 720))
        assertNotEquals(key, frameKey("content://a/1", length = 10, modifiedAt = 5, side = 1920))
        assertNull(frameKey("content://a/1", length = -1, modifiedAt = 5, side = 720))
    }

    @Test
    fun `tiles and the whole screen are kept apart in memory`() {
        fun key(uri: String, size: Size) = VideoFrameKeyer().key(Uri.parse(uri).toCoilUri(), Options(app, size))

        assertNull(key("content://a/1", Size(480, 853)))
        assertEquals("content://a/1#large", key("content://a/1", Size(1080, 2400)))
        assertEquals("content://a/1#large", key("content://a/1", Size.ORIGINAL))
        assertNull(key("https://example.com/a.jpg", Size(1080, 2400)))
    }

    @Test
    fun `pictures keep their shape and never grow`() {
        assertEquals(405 to 720, fitWithin(720, 1080, 1920))
        assertEquals(720 to 405, fitWithin(720, 1920, 1080))
        assertEquals(320 to 240, fitWithin(720, 320, 240))
        assertEquals(720 to 1, fitWithin(720, 5000, 2))
    }

    /** Has one video, whose bytes are [file], and one photo. */
    class Files : ContentProvider() {
        lateinit var file: File

        override fun onCreate() = true
        override fun getType(uri: Uri) = if (uri.lastPathSegment == "video") "video/mp4" else "image/jpeg"
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

        override fun query(uri: Uri, columns: Array<String>?, where: String?, values: Array<String>?, order: String?): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, values: Array<String>?) = 0
        override fun update(uri: Uri, content: ContentValues?, where: String?, values: Array<String>?) = 0
    }

    private companion object {
        const val AUTHORITY = "com.downloader.app.test.videos"
        const val RED = 0xFFFF0000.toInt()
        const val BLUE = 0xFF0000FF.toInt()
    }
}
