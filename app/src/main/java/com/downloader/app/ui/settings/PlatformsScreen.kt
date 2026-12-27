package com.downloader.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.Platform
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalBottomBarSpace

/** What can be saved from a platform. [hosts] is empty when it does not work with links. */
internal class PlatformInfo(@param:DrawableRes val logo: Int, val saves: String, val hosts: List<String>)

internal val Platform.info: PlatformInfo
    get() = when (this) {
        Platform.YOUTUBE -> PlatformInfo(
            R.drawable.logo_youtube,
            "Video, Shorts, dan audio",
            listOf("youtube.com", "youtu.be"),
        )
        Platform.TIKTOK -> PlatformInfo(
            R.drawable.logo_tiktok,
            "Video dan postingan foto",
            listOf("tiktok.com", "vt.tiktok.com", "vm.tiktok.com"),
        )
        Platform.PINEDRAMA -> PlatformInfo(
            R.drawable.logo_pinedrama,
            "Episode drama yang tidak terkunci",
            listOf("shortdrama.tiktok.com"),
        )
        Platform.FREEREELS -> PlatformInfo(
            R.drawable.logo_freereels,
            "Episode drama yang tidak terkunci, dengan dubbing atau subtitle Indonesia",
            listOf("apiv2.free-reels.com", "m.mydramawave.com"),
        )
        Platform.INSTAGRAM -> PlatformInfo(
            R.drawable.logo_instagram,
            "Reel, foto, dan postingan berisi beberapa foto atau video",
            listOf("instagram.com"),
        )
        Platform.WHATSAPP -> PlatformInfo(
            R.drawable.logo_whatsapp,
            "Status foto dan video yang sudah Anda lihat. Buka lewat tab Status.",
            emptyList(),
        )
    }

@Composable
internal fun PlatformsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val (withLink, withoutLink) = Platform.entries.partition { it.info.hosts.isNotEmpty() }
    Column(modifier.fillMaxSize()) {
        BackTitle("Platform yang didukung", onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp + LocalBottomBarSpace.current),
        ) {
            PlatformGroup("Lewat link", withLink)
            PlatformGroup("Tanpa link", withoutLink)
            SettingsGroup("Belum bisa diunduh") {
                Text(
                    "Konten privat, Story Instagram, dan playlist YouTube.",
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun PlatformGroup(title: String, platforms: List<Platform>) {
    SettingsGroup(title) {
        platforms.forEachIndexed { index, platform ->
            if (index > 0) HorizontalDivider()
            PlatformRow(platform)
        }
    }
}

@Composable
private fun PlatformRow(platform: Platform) {
    val info = platform.info
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Image(
            painterResource(info.logo),
            contentDescription = null,
            modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.small),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(platform.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                info.saves,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info.hosts.isNotEmpty()) {
                Text(info.hosts.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PreviewPlatforms(mode: ThemeMode) = DownloaderTheme(mode) { Surface { PlatformsScreen({}) } }

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun LightPreview() = PreviewPlatforms(ThemeMode.LIGHT)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkPreview() = PreviewPlatforms(ThemeMode.DARK)
