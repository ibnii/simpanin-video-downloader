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
import com.downloader.app.core.SubtitleColor
import com.downloader.app.core.SubtitleFont
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = startOverWhenCorrupt,
)

class DataStoreSettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    override val settings: Flow<AppSettings> = dataStore.data
        .retryWhen { cause, _ ->
            // The defaults for now. Whoever keeps watching gets the saved settings once they can be read.
            (cause is IOException).also { isPassing ->
                if (isPassing) {
                    emit(emptyPreferences())
                    delay(RETRY_MS)
                }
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

    override suspend fun setAskQuality(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.ASK_QUALITY] = enabled
        }
    }

    override suspend fun setPreferredHeight(platforms: Set<Platform>, height: Int) {
        dataStore.edit { preferences ->
            platforms.forEach { preferences[Keys.preferredHeight(it)] = height }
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

    override suspend fun setSubtitlesWithDub(value: Boolean?) {
        dataStore.edit { preferences ->
            if (value == null) preferences.remove(Keys.SUBTITLES_WITH_DUB) else preferences[Keys.SUBTITLES_WITH_DUB] = value
        }
    }

    override suspend fun setSubtitleStyle(style: SubtitleStyle) {
        dataStore.edit { preferences ->
            preferences[Keys.SUBTITLE_POSITION] = style.position
            preferences[Keys.SUBTITLE_SIZE] = style.textSize
            preferences[Keys.SUBTITLE_COLOR] = style.textColor.savedName
            preferences[Keys.SUBTITLE_BACKGROUND] = style.background?.savedName.orEmpty()
            preferences[Keys.SUBTITLE_FONT] = style.font.name
        }
    }

    override suspend fun setEpisodesAhead(count: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.EPISODES_AHEAD] = count
        }
    }

    private fun Preferences.toSubtitleStyle(): SubtitleStyle {
        val default = SubtitleStyle()
        fun color(name: String?) = name?.let { COLOR_NAMES[it] ?: SubtitleColor.ofCode(it.removePrefix("#")) }
        val background = this[Keys.SUBTITLE_BACKGROUND]
        return SubtitleStyle(
            position = this[Keys.SUBTITLE_POSITION]?.coerceIn(SubtitleStyle.POSITIONS) ?: default.position,
            textSize = this[Keys.SUBTITLE_SIZE]?.coerceIn(SubtitleStyle.SIZES) ?: default.textSize,
            textColor = color(this[Keys.SUBTITLE_COLOR]) ?: default.textColor,
            background = if (background == "") null else color(background) ?: default.background,
            font = SubtitleFont.entries.firstOrNull { it.name == this[Keys.SUBTITLE_FONT] } ?: default.font,
        )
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
            askQuality = this[Keys.ASK_QUALITY] ?: DEFAULT_SETTINGS.askQuality,
            preferredHeights = Platform.entries.associateWith { platform ->
                listOf(Keys.preferredHeight(platform), Keys.SHARED_PREFERRED_HEIGHT)
                    .firstNotNullOfOrNull { key -> this[key]?.takeIf { it > 0 } }
                    ?: AppSettings.DEFAULT_HEIGHT
            },
            wifiOnly = this[Keys.WIFI_ONLY] ?: DEFAULT_SETTINGS.wifiOnly,
            theme = theme,
            downloadFolder = this[Keys.DOWNLOAD_FOLDER]?.ifEmpty { null },
            isFolderAsked = Keys.DOWNLOAD_FOLDER in this,
            subtitlesWithDub = this[Keys.SUBTITLES_WITH_DUB],
            subtitleStyle = toSubtitleStyle(),
            episodesAhead = this[Keys.EPISODES_AHEAD]?.coerceAtLeast(0) ?: DEFAULT_SETTINGS.episodesAhead,
        )
    }

    private object Keys {
        val DISABLED_GALLERY_PLATFORMS = stringSetPreferencesKey("disabled_gallery_platforms")
        val ASK_QUALITY = booleanPreferencesKey("ask_quality")

        /** Up to 1.6.3 one quality counted for every platform. Still used by platforms without their own. */
        val SHARED_PREFERRED_HEIGHT = intPreferencesKey("preferred_height")
        fun preferredHeight(platform: Platform) = intPreferencesKey("preferred_height_${platform.name}")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val THEME = stringPreferencesKey("theme")

        /** Empty when the user turned the folder question down. */
        val DOWNLOAD_FOLDER = stringPreferencesKey("download_folder")

        /** Absent while the user wants to be asked. */
        val SUBTITLES_WITH_DUB = booleanPreferencesKey("subtitles_with_dub")
        val SUBTITLE_POSITION = intPreferencesKey("subtitle_position")
        val SUBTITLE_SIZE = intPreferencesKey("subtitle_size")
        val SUBTITLE_COLOR = stringPreferencesKey("subtitle_color")

        /** Empty for text without a background. */
        val SUBTITLE_BACKGROUND = stringPreferencesKey("subtitle_background")
        val SUBTITLE_FONT = stringPreferencesKey("subtitle_font")
        val EPISODES_AHEAD = intPreferencesKey("episodes_ahead")
    }

    private companion object {
        val DEFAULT_SETTINGS = AppSettings()
        const val RETRY_MS = 1_000L

        /** Presets are saved by name, so their exact colour can still change. Others are saved as #RRGGBB. */
        val COLOR_NAMES = with(SubtitleColor) {
            mapOf(
                "WHITE" to WHITE, "YELLOW" to YELLOW, "GREEN" to GREEN, "CYAN" to CYAN, "PINK" to PINK,
                "RED" to RED, "BLUE" to BLUE, "GRAY" to GRAY, "BLACK" to BLACK,
            )
        }
        val SubtitleColor.savedName: String
            get() = COLOR_NAMES.entries.firstOrNull { it.value == this }?.key ?: "#$code"
    }
}
