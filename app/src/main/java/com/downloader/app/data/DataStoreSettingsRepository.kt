package com.downloader.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.downloader.app.core.AppSettings
import com.downloader.app.core.Platform
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
)

class DataStoreSettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { cause ->
            if (cause is IOException) {
                emit(emptyPreferences())
            } else {
                throw cause
            }
        }
        .map { preferences -> preferences.toAppSettings() }

    override suspend fun setSaveToGallery(platform: Platform, enabled: Boolean) {
        dataStore.edit { preferences ->
            val current = preferences[Keys.DISABLED_GALLERY_PLATFORMS].orEmpty()
            preferences[Keys.DISABLED_GALLERY_PLATFORMS] = if (enabled) {
                current - platform.name
            } else {
                current + platform.name
            }
        }
    }

    override suspend fun setPreferredHeight(height: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.PREFERRED_HEIGHT] = height
        }
    }

    override suspend fun setWifiOnly(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.WIFI_ONLY] = enabled
        }
    }

    override suspend fun setTheme(theme: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[Keys.THEME] = theme.name
        }
    }

    override suspend fun setDownloadFolder(folder: String?) {
        dataStore.edit { preferences ->
            preferences[Keys.DOWNLOAD_FOLDER] = folder.orEmpty()
        }
    }

    private fun Preferences.toAppSettings(): AppSettings {
        // Store disabled platforms so newly added Platform entries default to enabled.
        val disabledPlatforms = this[Keys.DISABLED_GALLERY_PLATFORMS]
            .orEmpty()
            .mapNotNull { name -> Platform.entries.firstOrNull { it.name == name } }
            .toSet()

        val theme = this[Keys.THEME]
            ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
            ?: DEFAULT_SETTINGS.theme

        return AppSettings(
            galleryPlatforms = Platform.entries.filterNotTo(mutableSetOf()) { it in disabledPlatforms },
            preferredHeight = this[Keys.PREFERRED_HEIGHT]?.takeIf { it > 0 }
                ?: DEFAULT_SETTINGS.preferredHeight,
            wifiOnly = this[Keys.WIFI_ONLY] ?: DEFAULT_SETTINGS.wifiOnly,
            theme = theme,
            downloadFolder = this[Keys.DOWNLOAD_FOLDER]?.ifEmpty { null },
            isFolderAsked = Keys.DOWNLOAD_FOLDER in this,
        )
    }

    private object Keys {
        val DISABLED_GALLERY_PLATFORMS = stringSetPreferencesKey("disabled_gallery_platforms")
        val PREFERRED_HEIGHT = intPreferencesKey("preferred_height")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val THEME = stringPreferencesKey("theme")

        /** Empty when the user turned the folder question down. */
        val DOWNLOAD_FOLDER = stringPreferencesKey("download_folder")
    }

    private companion object {
        val DEFAULT_SETTINGS = AppSettings()
    }
}
