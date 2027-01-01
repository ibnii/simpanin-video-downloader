package com.downloader.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.SubtitleOption
import com.downloader.app.core.hasRoomFor
import com.downloader.app.core.spaceNeeded
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.common.formatDuration
import com.downloader.app.ui.common.formatSize

/** Asks for the quality of a video before it downloads. */
@Composable
internal fun DownloadSheet(
    media: ResolvedMedia.Single,
    suggested: QualityOption,
    freeBytes: Long?,
    known: List<KnownFile>,
    onDownload: (QualityOption, SubtitleOption?) -> Unit,
    onOpen: (StoredMedia) -> Unit,
    onDismiss: () -> Unit,
) = TitledSheet("Pilih kualitas", onDismiss) { close ->
    // The sheet takes a moment to close, long enough for a second tap. Until then it keeps
    // showing what was known before, not the download that was just started.
    var atDownload by remember { mutableStateOf<List<KnownFile>?>(null) }
    val files = atDownload ?: known
    var subtitleSelector by rememberSaveable { mutableStateOf<String?>(null) }
    val subtitle = media.subtitles.firstOrNull { it.selector == subtitleSelector }
    QualityOptions(
        media, suggested, note = null, freeBytes,
        notice = { selected ->
            val file = files.firstOrNull { it.kind == selected.kind } ?: files.firstOrNull()
            if (file != null) KnownNotice(file.note(selected.kind), file.media?.let { { onOpen(it) } })
        },
    ) { selected ->
        if (media.subtitles.isNotEmpty() && selected.kind == MediaKind.VIDEO) {
            SubtitleChoice(media.subtitles, subtitle) { subtitleSelector = it?.selector }
        }
        val size = selected.sizeBytes?.let { " · ± ${formatSize(it)}" }.orEmpty()
        val verb = when {
            !hasRoomFor(selected.sizeBytes, freeBytes ?: Long.MAX_VALUE) -> "Tetap unduh"
            files.any { it.kind == selected.kind } -> "Unduh lagi"
            else -> "Unduh"
        }
        ActionButton(
            "$verb ${selected.label.replaceFirstChar(Char::lowercase)}$size",
            onClick = {
                atDownload = known
                onDownload(selected, subtitle)
                close()
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = atDownload == null,
        )
    }
}

/** Other qualities of a video that is already downloading. */
@Composable
internal fun QualitySheet(
    media: ResolvedMedia.Single,
    current: QualityOption,
    freeBytes: Long?,
    onChange: (QualityOption) -> Unit,
    onDismiss: () -> Unit,
) = TitledSheet("Ganti kualitas", onDismiss) { close ->
    val note = "Sedang mengunduh ${current.shortLabel}. Jika diganti, unduhan dimulai dari awal."
    QualityOptions(media, current, note, freeBytes) { selected ->
        if (selected.selector == current.selector) {
            FilledTonalButton(close, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Tetap ${current.shortLabel}") }
        } else {
            ActionButton(
                "Ganti ke ${selected.shortLabel}",
                onClick = {
                    onChange(selected)
                    close()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Everything a video is offered in. [notice] and [button] are about the selected option. */
@Composable
private fun QualityOptions(
    media: ResolvedMedia.Single,
    initial: QualityOption,
    note: String?,
    freeBytes: Long?,
    notice: @Composable (QualityOption) -> Unit = {},
    button: @Composable (QualityOption) -> Unit,
) {
    var selector by rememberSaveable { mutableStateOf(initial.selector) }
    val selected = media.options.firstOrNull { it.selector == selector } ?: initial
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
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        notice(selected)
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
        if (freeBytes != null && !hasRoomFor(selected.sizeBytes, freeBytes)) {
            Text(
                "Ruang di HP mungkin tidak cukup: butuh sekitar ${formatSize(spaceNeeded(selected.sizeBytes ?: 0))} selama mengunduh, " +
                    "tersisa ${formatSize(freeBytes)}. Pilih kualitas lebih rendah, atau kosongkan ruang dulu.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        button(selected)
    }
}

/** A row that opens the list of languages in place, because a sheet over this sheet would hide the quality. */
@Composable
private fun SubtitleChoice(options: List<SubtitleOption>, selected: SubtitleOption?, onSelect: (SubtitleOption?) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClickLabel = if (isOpen) "Tutup daftar bahasa" else "Pilih bahasa") { isOpen = !isOpen }
                .semantics { stateDescription = if (isOpen) "Terbuka" else "Tertutup" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Subtitle", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(
                selected?.name ?: "Tanpa subtitle",
                Modifier.weight(2f).padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
            Icon(if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        if (isOpen) {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                (listOf(null) + options).forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(option == selected, role = Role.RadioButton) {
                                onSelect(option)
                                isOpen = false
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(option == selected, onClick = null)
                        Text(option?.name ?: "Tanpa subtitle", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

private val SubtitleOption.name: String get() = if (isAutomatic) "$label (otomatis)" else label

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
