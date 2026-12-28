package com.downloader.app

import com.downloader.app.core.AppSettings
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSettings(initial: AppSettings = AppSettings()) : SettingsRepository {
    override val settings = MutableStateFlow(initial)

    override suspend fun setSaveToGallery(platform: Platform, enabled: Boolean) = settings.update {
        it.copy(galleryPlatforms = if (enabled) it.galleryPlatforms + platform else it.galleryPlatforms - platform)
    }
    override suspend fun setAskQuality(enabled: Boolean) = settings.update { it.copy(askQuality = enabled) }
    override suspend fun setPreferredHeight(platforms: Set<Platform>, height: Int) = settings.update {
        it.copy(preferredHeights = it.preferredHeights + platforms.associateWith { height })
    }
    override suspend fun setWifiOnly(enabled: Boolean) = settings.update { it.copy(wifiOnly = enabled) }
    override suspend fun setTheme(theme: ThemeMode) = settings.update { it.copy(theme = theme) }
    override suspend fun setDownloadFolder(folder: String?) = settings.update { it.copy(downloadFolder = folder, isFolderAsked = true) }
    override suspend fun setSubtitlesWithDub(value: Boolean?) = settings.update { it.copy(subtitlesWithDub = value) }
    override suspend fun setSubtitleStyle(style: SubtitleStyle) = settings.update { it.copy(subtitleStyle = style) }
    override suspend fun setEpisodesAhead(count: Int) = settings.update { it.copy(episodesAhead = count) }
}

fun sampleVideo(link: ParsedLink) = ResolvedMedia.Single(
    platform = link.platform,
    sourceUrl = link.url,
    title = "Judul uji",
    thumbnailUrl = null,
    author = "Pembuat",
    durationSeconds = 95,
    options = listOf(
        QualityOption("video:1080", "1080p", MediaKind.VIDEO, 1080),
        QualityOption("video:720", "720p", MediaKind.VIDEO, 720),
        QualityOption("audio:mp3", "Audio MP3", MediaKind.AUDIO, null),
    ),
)
