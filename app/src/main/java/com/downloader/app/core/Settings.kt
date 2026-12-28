package com.downloader.app.core

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Stands for the Simpanin folder at the top of the phone's storage, which the app creates itself. */
const val HOME_FOLDER = "home"

data class AppSettings(
    /** Platforms whose downloads go to the phone gallery. Default: all of them. */
    val galleryPlatforms: Set<Platform> = Platform.entries.toSet(),
    /** Whether a single video waits for a choice of quality instead of downloading right away. */
    val askQuality: Boolean = true,
    /** Preferred video height of every platform, such as 1080. */
    val preferredHeights: Map<Platform, Int> = Platform.entries.associateWith { DEFAULT_HEIGHT },
    val wifiOnly: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** [HOME_FOLDER], the tree URI of a folder the user picked for shared files, or null for Download/Simpanin. */
    val downloadFolder: String? = null,
    /** Whether the user already picked a folder or turned the question down. */
    val isFolderAsked: Boolean = false,
    /** Whether a dubbed drama is saved with subtitles as well, or null to ask every time. */
    val subtitlesWithDub: Boolean? = null,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    /** Fetches this many more episodes when fewer than this are left after the one being watched. 0 turns it off. */
    val episodesAhead: Int = 0,
) {
    fun preferredHeight(platform: Platform): Int = preferredHeights[platform] ?: DEFAULT_HEIGHT

    companion object {
        const val DEFAULT_HEIGHT = 1080
    }
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setSaveToGallery(platform: Platform, enabled: Boolean)
    suspend fun setAskQuality(enabled: Boolean)
    suspend fun setPreferredHeight(platforms: Set<Platform>, height: Int)
    suspend fun setWifiOnly(enabled: Boolean)
    suspend fun setTheme(theme: ThemeMode)

    /** Null chooses Download/Simpanin. Either way the user is not asked again. */
    suspend fun setDownloadFolder(folder: String?)
    suspend fun setSubtitlesWithDub(value: Boolean?)
    suspend fun setSubtitleStyle(style: SubtitleStyle)
    suspend fun setEpisodesAhead(count: Int)
}
