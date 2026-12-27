package com.downloader.app.download

import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import com.downloader.app.FakeSettings
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadManagerTest {
    private val downloads = FakeDownloads()
    private val settings = FakeSettings()
    private val deleted = mutableListOf<String>()
    private var isStuck = false
    private val started = mutableListOf<Triple<Boolean, NetworkType, ExistingWorkPolicy>>()

    private val storage = object : MediaStorage {
        override suspend fun copy(media: StoredMedia, toGallery: Boolean) = stored("copy", toGallery)
        override suspend fun delete(media: StoredMedia) {
            if (isStuck) throw IOException()
            deleted += media.uri
        }
        override suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean) = error("Unused")
        override suspend fun isInCurrentFolder(media: StoredMedia) = error("Unused")
        override suspend fun exists(media: StoredMedia) = error("Unused")
    }
    private val manager = DownloadManager(
        downloads, storage, settings, DownloadRunner(downloads, storage, emptyList(), File("unused")),
    ) { isLocal, network, policy -> started += Triple(isLocal, network, policy) }

    @Test
    fun `a record goes only together with its file`() = runTest {
        downloads.addDone(1, "file")
        isStuck = true
        assertTrue(runCatching { manager.delete(1) }.exceptionOrNull() is IOException)
        assertNotNull(downloads.get(1))

        isStuck = false
        manager.delete(1)
        assertNull(downloads.get(1))
        assertEquals(listOf("file"), deleted)
    }

    @Test
    fun `moving changes the place once`() = runTest {
        downloads.addDone(1, "file")
        manager.move(1, toGallery = true)
        assertEquals(listOf<String?>("file"), downloads.uris())

        manager.move(1, toGallery = false)
        assertEquals(listOf<String?>("copy"), downloads.uris())
        assertEquals(listOf("file"), deleted)
    }

    @Test
    fun `each kind of download waits for the network it needs`() = runTest {
        manager.enqueue(listOf(spec(Platform.WHATSAPP)))
        manager.enqueue(listOf(spec()))
        settings.setWifiOnly(true)
        manager.applyNetworkSetting()

        assertEquals(
            listOf(
                Triple(true, NetworkType.NOT_REQUIRED, ExistingWorkPolicy.APPEND_OR_REPLACE),
                Triple(false, NetworkType.CONNECTED, ExistingWorkPolicy.APPEND_OR_REPLACE),
                Triple(false, NetworkType.UNMETERED, ExistingWorkPolicy.REPLACE),
            ),
            started,
        )
    }

    @Test
    fun `another quality replaces the old download, unless that one is finished`() = runTest {
        val waiting = manager.enqueue(listOf(spec(url = "a"))).single()
        manager.replace(waiting, spec(url = "b"))
        assertEquals(listOf(DownloadStatus.QUEUED), downloads.statuses())

        downloads.addDone(9, "file")
        manager.replace(9, spec(url = "c"))
        assertNotNull(downloads.get(9))
    }
}
