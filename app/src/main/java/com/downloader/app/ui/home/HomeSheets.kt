package com.downloader.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.core.AppSettings
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.download.DownloadWorker
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.common.VIDEO_HEIGHTS
import com.downloader.app.ui.common.formatDuration
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.folder.privateFilesHint

/** What happens to the links pasted from now on. */
@Composable
internal fun DefaultsSheet(
    settings: AppSettings,
    onHeightChange: (Int) -> Unit,
    onGalleryChange: (Platform, Boolean) -> Unit,
    onDismiss: () -> Unit,
) = TitledSheet("Unduhan berikutnya", onDismiss) { close ->
    DefaultsContent(settings, onHeightChange, onGalleryChange, close)
}

@Composable
internal fun DefaultsContent(
    settings: AppSettings,
    onHeightChange: (Int) -> Unit,
    onGalleryChange: (Platform, Boolean) -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Dipakai otomatis setiap kali Anda menempel link.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Tiles(VIDEO_HEIGHTS) { height, modifier ->
            ChoiceTile("${height}p", null, height == settings.preferredHeight, { onHeightChange(height) }, modifier)
        }
        Column {
            Text("Simpan ke galeri", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            Text(
                "Yang tidak dipilih: ${privateFilesHint(settings.downloadFolder).replaceFirstChar(Char::lowercase)}.",
                Modifier.padding(top = 2.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (Platform.entries - DownloadWorker.LOCAL_PLATFORMS).forEach { platform ->
                    val selected = platform in settings.galleryPlatforms
                    ChoiceChip(platform.label, selected, { onGalleryChange(platform, !selected) })
                }
            }
        }
        ActionButton("Selesai", onDone, Modifier.fillMaxWidth())
    }
}

/** Other qualities of a video that is already downloading. */
@Composable
internal fun QualitySheet(
    media: ResolvedMedia.Single,
    current: QualityOption,
    onChange: (QualityOption) -> Unit,
    onDismiss: () -> Unit,
) = TitledSheet("Ganti kualitas", onDismiss) { close ->
    QualityContent(media, current) { option ->
        if (option != current) onChange(option)
        close()
    }
}

@Composable
internal fun QualityContent(media: ResolvedMedia.Single, current: QualityOption, onDone: (QualityOption) -> Unit) {
    var selector by rememberSaveable { mutableStateOf(current.selector) }
    val selected = media.options.firstOrNull { it.selector == selector } ?: current
    val meta = listOfNotNull(
        media.author?.takeIf(String::isNotBlank),
        media.durationSeconds?.let(::formatDuration),
    ).joinToString(" · ")

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            // Follows the picture, so vertical videos are not cut down to a strip.
            var ratio by rememberSaveable { mutableFloatStateOf(if (media.platform == Platform.YOUTUBE) 16f / 9f else 3f / 4f) }
            MediaThumbnail(
                media.thumbnailUrl, MediaKind.VIDEO,
                Modifier.height(72.dp).width((72 * ratio).dp.coerceIn(40.dp, 128.dp)).clip(MaterialTheme.shapes.small),
                onAspectRatio = { ratio = it },
            )
            Column(Modifier.weight(1f)) {
                Text(media.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (meta.isNotEmpty()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(
            "Sedang mengunduh ${current.shortLabel}. Jika diganti, unduhan dimulai dari awal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        media.options.groupBy { it.kind }.forEach { (kind, options) ->
            if (kind == MediaKind.AUDIO) {
                Text("Audio saja", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            }
            Tiles(options) { option, modifier ->
                ChoiceTile(
                    option.shortLabel, option.sizeBytes?.let { "± ${formatSize(it)}" },
                    option.selector == selector, { selector = option.selector }, modifier,
                )
            }
        }
        if (selected.selector == current.selector) {
            FilledTonalButton({ onDone(current) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Tetap ${current.shortLabel}")
            }
        } else {
            ActionButton("Ganti ke ${selected.shortLabel}", { onDone(selected) }, Modifier.fillMaxWidth())
        }
    }
}

internal val QualityOption.shortLabel: String get() = label.removePrefix("Audio ")

/** Equal tiles in as many columns as the font size leaves room for. */
@Composable
private fun <T> Tiles(items: List<T>, tile: @Composable (T, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minWidth = 24.dp + 64.dp * LocalDensity.current.fontScale
        val columns = ((maxWidth + 8.dp) / (minWidth + 8.dp)).toInt().coerceIn(1, 6)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(columns).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ChoiceTile(label: String, detail: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val shape = MaterialTheme.shapes.small
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (selected) scheme.primary else colors.control)
            .border(1.dp, if (selected) scheme.primary else colors.controlBorder, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
        )
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            )
        }
    }
}
