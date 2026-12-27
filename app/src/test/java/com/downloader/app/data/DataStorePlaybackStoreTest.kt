package com.downloader.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.downloader.app.core.WatchProgress
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStorePlaybackStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `remembers positions and episodes until they are dropped`() = runTest {
        val store = DataStorePlaybackStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") },
        )
        store.setPosition(1, 5_000, 60_000)
        store.setPosition(2, 7_000, 60_000)
        store.setPosition(3, 9_000, 60_000)
        store.setPosition(3, 0, 60_000)
        store.setLastEpisode("Cinta: Bagian 2", 4)
        store.keepOnly(setOf(2, 3))

        assertEquals(0, store.position(1))
        assertEquals(7_000, store.position(2))
        assertEquals(0, store.position(3))
        assertEquals(mapOf("Cinta: Bagian 2" to 4), store.lastEpisodes.first())
        assertEquals(mapOf(2L to WatchProgress(7_000, 60_000)), store.progress.first())
    }

    @Test
    fun `subtitles stay hidden for the next video`() = runTest {
        val store = DataStorePlaybackStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") },
        )
        assertEquals(true, store.subtitlesOn.first())
        store.setSubtitlesOn(false)
        store.keepOnly(emptySet())
        assertEquals(false, store.subtitlesOn.first())
    }
}
