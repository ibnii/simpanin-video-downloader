package com.downloader.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.downloader.app.core.Platform
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PreferredHeightSettingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.dataStore() =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") }

    @Test
    fun `a platform keeps its own quality`() = runTest {
        val repository = DataStoreSettingsRepository(dataStore())
        repository.setPreferredHeight(setOf(Platform.PINEDRAMA), 480)

        val settings = repository.settings.first()
        assertEquals(480, settings.preferredHeight(Platform.PINEDRAMA))
        assertEquals(1080, settings.preferredHeight(Platform.YOUTUBE))
    }

    @Test
    fun `the single quality of older versions counts until a platform gets its own`() = runTest {
        val dataStore = dataStore()
        dataStore.edit { it[intPreferencesKey("preferred_height")] = 720 }
        val repository = DataStoreSettingsRepository(dataStore)
        assertEquals(Platform.entries.associateWith { 720 }, repository.settings.first().preferredHeights)

        repository.setPreferredHeight(setOf(Platform.YOUTUBE), 2160)
        assertEquals(
            Platform.entries.associateWith { if (it == Platform.YOUTUBE) 2160 else 720 },
            repository.settings.first().preferredHeights,
        )
    }

    @Test
    fun `the quality is asked until that is turned off`() = runTest {
        val repository = DataStoreSettingsRepository(dataStore())
        assertEquals(true, repository.settings.first().askQuality)
        repository.setAskQuality(false)
        assertEquals(false, repository.settings.first().askQuality)
    }

    @Test
    fun `one quality can be set for several platforms at once`() = runTest {
        val repository = DataStoreSettingsRepository(dataStore())
        repository.setPreferredHeight(Platform.entries.toSet(), 360)
        assertEquals(Platform.entries.associateWith { 360 }, repository.settings.first().preferredHeights)
    }
}
