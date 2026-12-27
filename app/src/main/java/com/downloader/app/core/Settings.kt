package com.downloader.app.core

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Stands for the Simpanin folder at the top of the phone's storage, which the app creates itself. */
const val HOME_FOLDER = "home"

data class AppSettings(
    /** Platforms whose downloads go to the phone gallery. Default: all of them. */
    val galleryPlatforms: Set<Platform> = Platform.entries.toSet(),
    /** Preferred video height, such as 1080. */
    val preferredHeight: Int = 1080,
    val wifiOnly: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** [HOME_FOLDER], the tree URI of a folder the user picked for shared files, or null for Download/Simpanin. */
    val downloadFolder: String? = null,
    /** Whether the user already picked a folder or turned the question down. */
    val isFolderAsked: Boolean = false,
    /** Whether a dubbed drama is saved with subtitles as well, or null to ask every time. */
    val subtitlesWithDub: Boolean? = null,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setSaveToGallery(platform: Platform, enabled: Boolean)
    suspend fun setPreferredHeight(height: Int)
    suspend fun setWifiOnly(enabled: Boolean)
    suspend fun setTheme(theme: ThemeMode)

    /** Null chooses Download/Simpanin. Either way the user is not asked again. */
    suspend fun setDownloadFolder(folder: String?)
    suspend fun setSubtitlesWithDub(value: Boolean?)
    suspend fun setSubtitleStyle(style: SubtitleStyle)
}
