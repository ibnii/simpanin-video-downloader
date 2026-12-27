package com.downloader.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.downloader.app.core.AppSettings
import com.downloader.app.core.Platform
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalBottomBarSpace

private enum class FreeReelsSheet { QUALITY, SUBTITLES }

/** The only platform with more to set than its quality, because it is the only one that comes with subtitles. */
@Composable
internal fun FreeReelsScreen(
    settings: AppSettings,
    onPreferredHeightChange: (Int) -> Unit,
    onUseHeightEverywhere: (Int) -> Unit,
    onSubtitlesWithDubChange: (Boolean?) -> Unit,
    onOpenSubtitles: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    var sheet by rememberSaveable { mutableStateOf<FreeReelsSheet?>(null) }
    val platform = Platform.FREEREELS

    Column(modifier.fillMaxSize()) {
        BackTitle(platform.label, onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp + LocalBottomBarSpace.current),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PlatformLogo(platform, 60.dp)
                Text(platform.info.saves, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
            SettingsCard {
                LinkRow("Kualitas video", "${settings.preferredHeight(platform)}p", { sheet = FreeReelsSheet.QUALITY })
                HorizontalDivider()
                LinkRow("Subtitle saat ada dubbing", subtitleLabel(settings.subtitlesWithDub), { sheet = FreeReelsSheet.SUBTITLES })
                HorizontalDivider()
                LinkRow("Tampilan subtitle", "Posisi, ukuran, warna, dan font di pemutar", onOpenSubtitles)
            }
        }
    }

    when (sheet) {
        FreeReelsSheet.QUALITY ->
            QualitySettingSheet(platform, settings, onPreferredHeightChange, onUseHeightEverywhere, { sheet = null })
        FreeReelsSheet.SUBTITLES -> OptionSheet(
            title = "Subtitle saat ada dubbing",
            options = listOf(null, true, false),
            selected = settings.subtitlesWithDub,
            label = ::subtitleLabel,
            detail = { null },
            onSelect = onSubtitlesWithDubChange,
            onDismiss = { sheet = null },
        )
        null -> Unit
    }
}

internal fun subtitleLabel(withSubtitles: Boolean?): String = when (withSubtitles) {
    null -> "Selalu tanya"
    true -> "Dengan subtitle"
    false -> "Tanpa subtitle"
}

@Composable
private fun PreviewFreeReels(mode: ThemeMode) = DownloaderTheme(mode) {
    Surface { FreeReelsScreen(AppSettings(), {}, {}, {}, {}, {}) }
}

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun LightPreview() = PreviewFreeReels(ThemeMode.LIGHT)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkPreview() = PreviewFreeReels(ThemeMode.DARK)
