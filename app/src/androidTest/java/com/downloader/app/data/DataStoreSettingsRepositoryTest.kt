package com.downloader.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.downloader.app.core.AppSettings
import com.downloader.app.core.Platform
import com.downloader.app.core.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DataStoreSettingsRepositoryTest {

    @Test
    fun defaultsMatchAppSettings() = runTest {
        withTestDataStore { dataStore ->
            val repository = DataStoreSettingsRepository(dataStore)
            assertEquals(AppSettings(), repository.settings.first())
        }
    }

    @Test
    fun disablingOnePlatformKeepsOthersEnabledAndCanBeReenabled() = runTest {
        withTestDataStore { dataStore ->
            val repository = DataStoreSettingsRepository(dataStore)

            repository.setSaveToGallery(Platform.TIKTOK, enabled = false)
            assertEquals(
                Platform.entries.toSet() - Platform.TIKTOK,
                repository.settings.first().galleryPlatforms,
            )

            repository.setSaveToGallery(Platform.TIKTOK, enabled = true)
            assertEquals(
                Platform.entries.toSet(),
                repository.settings.first().galleryPlatforms,
            )
        }
    }

    @Test
    fun updatesHeightWifiOnlyAndTheme() = runTest {
        withTestDataStore { dataStore ->
            val repository = DataStoreSettingsRepository(dataStore)

            repository.setPreferredHeight(Platform.entries.toSet(), 720)
            repository.setWifiOnly(true)
            repository.setTheme(ThemeMode.DARK)

            assertEquals(
                AppSettings(
                    galleryPlatforms = Platform.entries.toSet(),
                    preferredHeights = Platform.entries.associateWith { 720 },
                    wifiOnly = true,
                    theme = ThemeMode.DARK,
                ),
                repository.settings.first(),
            )
        }
    }

    @Test
    fun unknownEnumValuesFallBackToDefaults() = runTest {
        withTestDataStore { dataStore ->
            dataStore.edit { preferences ->
                preferences[stringSetPreferencesKey("disabled_gallery_platforms")] =
                    setOf("UNKNOWN_PLATFORM", Platform.INSTAGRAM.name)
                preferences[stringPreferencesKey("theme")] = "INVALID_THEME"
            }

            val repository = DataStoreSettingsRepository(dataStore)
            val settings = repository.settings.first()

            assertEquals(Platform.entries.toSet() - Platform.INSTAGRAM, settings.galleryPlatforms)
            assertEquals(ThemeMode.SYSTEM, settings.theme)
        }
    }

    @Test
    fun ioExceptionWhenReadingReturnsDefaults() = runTest {
        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk read error") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk write error")
        }

        val repository = DataStoreSettingsRepository(failingDataStore)
        assertEquals(AppSettings(), repository.settings.first())
    }

    private suspend fun withTestDataStore(block: suspend (DataStore<Preferences>) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "settings_test_${UUID.randomUUID()}.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        try {
            block(dataStore)
        } finally {
            scope.cancel()
            file.delete()
        }
    }
}
