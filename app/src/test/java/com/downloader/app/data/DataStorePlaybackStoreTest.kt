package com.downloader.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.Platform
import com.downloader.app.core.WatchProgress
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        store.setLastEpisode(Platform.PINEDRAMA, "Cinta: Bagian 2", 4)
        store.keepOnly(setOf(2, 3))

        assertEquals(0, store.position(1))
        assertEquals(7_000, store.position(2))
        assertEquals(0, store.position(3))
        assertEquals(DramaWatch(last = 4), store.history.first().of(Platform.PINEDRAMA, "Cinta: Bagian 2"))
        assertEquals(mapOf(2L to WatchProgress(7_000, 60_000)), store.progress.first())
    }

    @Test
    fun `watched episodes stay when an earlier one is opened, and belong to one platform`() = runTest {
        val store = DataStorePlaybackStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") },
        )
        store.setLastEpisode(Platform.PINEDRAMA, "Cinta", 20)
        store.addWatched(Platform.PINEDRAMA, "Cinta", 20)
        store.setLastEpisode(Platform.PINEDRAMA, "Cinta", 1)
        store.keepOnly(emptySet())

        assertEquals(DramaWatch(last = 1, watched = setOf(20)), store.history.first().of(Platform.PINEDRAMA, "Cinta"))
        assertEquals(DramaWatch(), store.history.first().of(Platform.FREEREELS, "Cinta"))
    }

    @Test
    fun `marks from older versions are kept once the drama is opened again`() = runTest {
        val preferences = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") }
        preferences.edit { it[intPreferencesKey("episode:Cinta")] = 4 }
        val store = DataStorePlaybackStore(preferences)
        assertEquals(DramaWatch(last = 4, watched = setOf(1, 2, 3)), store.history.first().of(Platform.PINEDRAMA, "Cinta"))

        store.setLastEpisode(Platform.PINEDRAMA, "Cinta", 9)
        store.addWatched(Platform.PINEDRAMA, "Cinta", 9)
        assertEquals(DramaWatch(last = 9, watched = setOf(1, 2, 3, 9)), store.history.first().of(Platform.PINEDRAMA, "Cinta"))
        assertEquals(DramaWatch(last = 4, watched = setOf(1, 2, 3)), store.history.first().of(Platform.FREEREELS, "Cinta"))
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

    @Test
    fun `the guide is seen only once`() = runTest {
        val store = DataStorePlaybackStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") },
        )
        assertEquals(false, store.guideSeen.first())
        store.setGuideSeen()
        store.keepOnly(emptySet())
        assertEquals(true, store.guideSeen.first())
    }

    @Test
    fun `the loudness of a download is kept until the download is dropped`() = runTest {
        val preferences = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") }
        val store = DataStorePlaybackStore(preferences)
        assertNull(store.loudness(1))

        store.setLoudness(1, -23.5f)
        store.setLoudness(2, -14f)
        assertEquals(-23.5f, DataStorePlaybackStore(preferences).loudness(1))

        store.keepOnly(setOf(2))
        assertNull(store.loudness(1))
        assertEquals(-14f, store.loudness(2))
        assertEquals("it says nothing about how far it was watched", emptyMap<Long, WatchProgress>(), store.progress.first())
    }
}
