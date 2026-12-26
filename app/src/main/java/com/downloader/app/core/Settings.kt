package com.downloader.app.core

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    /** Platforms whose downloads go to the phone gallery. Default: all of them. */
    val galleryPlatforms: Set<Platform> = Platform.entries.toSet(),
    /** Preferred video height, such as 1080. */
    val preferredHeight: Int = 1080,
    val wifiOnly: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setSaveToGallery(platform: Platform, enabled: Boolean)
    suspend fun setPreferredHeight(height: Int)
    suspend fun setWifiOnly(enabled: Boolean)
    suspend fun setTheme(theme: ThemeMode)
}
