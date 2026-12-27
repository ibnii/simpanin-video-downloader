package com.downloader.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.downloader.app.core.SubtitleColor
import com.downloader.app.core.SubtitleFont
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.player.SubtitleText
import com.downloader.app.ui.player.family
import kotlin.math.roundToInt

@Composable
internal fun SubtitleScreen(
    saved: SubtitleStyle,
    onChange: (SubtitleStyle) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    // Follows the finger right away; a slider is only saved when it is let go.
    var style by remember { mutableStateOf(saved) }
    val change = { next: SubtitleStyle ->
        style = next
        onChange(next)
    }
    Column(modifier.fillMaxSize()) {
        BackTitle("Subtitle", onBack) {
            TextButton({ change(SubtitleStyle()) }, enabled = style != SubtitleStyle()) { Text("Kembalikan") }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val options = @Composable { optionsModifier: Modifier ->
                SubtitleOptions(style, onDrag = { style = it }, onDragEnd = { onChange(style) }, change, optionsModifier)
            }
            val height = maxHeight
            // The preview stays in view while the options scroll.
            if (maxWidth > height) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitlePreview(style, Modifier.weight(1f).height(height - 16.dp).padding(start = 12.dp))
                    options(Modifier.weight(1f))
                }
            } else {
                Column {
                    SubtitlePreview(style, Modifier.fillMaxWidth().height(minOf(240.dp, height * 0.35f)).padding(horizontal = 12.dp))
                    options(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Shows the text in its real size, on a picture that is bright at the top and dark at the bottom. */
@Composable
private fun SubtitlePreview(style: SubtitleStyle, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(Brush.verticalGradient(listOf(Color(0xFFBFD3E6), Color(0xFF7D8FA3), Color(0xFF2B3440))))
            .clearAndSetSemantics { contentDescription = "Contoh subtitle" },
    ) {
        // The box is wider than an upright screen, so the height below the text is given as if controls took it.
        SubtitleText("Contoh subtitle", style, controlsHeight = constraints.maxHeight * style.position / 100)
    }
}

@Composable
private fun SubtitleOptions(
    style: SubtitleStyle,
    onDrag: (SubtitleStyle) -> Unit,
    onDragEnd: () -> Unit,
    onChange: (SubtitleStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp + LocalBottomBarSpace.current)) {
        SettingsGroup("Posisi") {
            ValueSlider(
                "Posisi subtitle", style.position, SubtitleStyle.POSITIONS, step = 5, low = "Bawah", high = "Atas",
                describe = { "$it% dari bawah" }, onDrag = { onDrag(style.copy(position = it)) }, onDragEnd,
            )
        }
        SettingsGroup("Ukuran teks") {
            ValueSlider(
                "Ukuran teks", style.textSize, SubtitleStyle.SIZES, step = 2, low = "Kecil", high = "Besar",
                describe = { "$it" }, onDrag = { onDrag(style.copy(textSize = it)) }, onDragEnd,
            )
        }
        SettingsGroup("Warna teks") {
            Swatches(SubtitleColor.entries, style.textColor) { color -> color?.let { onChange(style.copy(textColor = it)) } }
        }
        SettingsGroup("Latar teks") {
            Swatches(listOf(null) + SubtitleColor.entries, style.background) { onChange(style.copy(background = it)) }
        }
        SettingsGroup("Font") {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubtitleFont.entries.forEach { font ->
                    ChoiceChip(font.label, font == style.font, { onChange(style.copy(font = font)) }, fontFamily = font.family)
                }
            }
        }
    }
}

@Composable
private fun ValueSlider(
    label: String,
    value: Int,
    range: IntRange,
    step: Int,
    low: String,
    high: String,
    describe: (Int) -> String,
    onDrag: (Int) -> Unit,
    onDragEnd: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(describe(value), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = value.toFloat(),
            onValueChange = { onDrag(it.roundToInt()) },
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = describe(value)
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
            onValueChangeFinished = onDragEnd,
        )
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
            for (end in listOf(low, high)) {
                Text(end, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Null stands for no colour at all. */
@Composable
private fun Swatches(colors: List<SubtitleColor?>, selected: SubtitleColor?, onSelect: (SubtitleColor?) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).selectableGroup()) {
        colors.forEach { color ->
            val isSelected = color == selected
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .selectable(isSelected, role = Role.RadioButton, onClick = { onSelect(color) })
                    .semantics { contentDescription = color?.label ?: "Tanpa latar" },
                contentAlignment = Alignment.Center,
            ) {
                val fill = color?.let { Color(it.argb) } ?: Color.Transparent
                val outline = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                Box(
                    Modifier
                        .size(40.dp)
                        .background(fill, CircleShape)
                        .border(if (isSelected) 3.dp else 1.dp, outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        color == null -> Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                        isSelected -> Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = if (fill.luminance() > 0.4f) Color.Black else Color.White,
                        )
                    }
                }
            }
        }
    }
}

private val SubtitleColor.label: String
    get() = when (this) {
        SubtitleColor.WHITE -> "Putih"
        SubtitleColor.YELLOW -> "Kuning"
        SubtitleColor.GREEN -> "Hijau"
        SubtitleColor.CYAN -> "Biru muda"
        SubtitleColor.PINK -> "Merah muda"
        SubtitleColor.RED -> "Merah"
        SubtitleColor.BLUE -> "Biru"
        SubtitleColor.GRAY -> "Abu-abu"
        SubtitleColor.BLACK -> "Hitam"
    }

private val SubtitleFont.label: String
    get() = when (this) {
        SubtitleFont.STANDARD -> "Standar"
        SubtitleFont.CONDENSED -> "Ramping"
        SubtitleFont.SERIF -> "Serif"
        SubtitleFont.MONOSPACE -> "Mesin tik"
        SubtitleFont.CASUAL -> "Santai"
        SubtitleFont.HANDWRITING -> "Tulisan tangan"
    }

@Composable
private fun PreviewSubtitles(mode: ThemeMode) =
    DownloaderTheme(mode) { Surface { SubtitleScreen(SubtitleStyle(), {}, {}) } }

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 720, heightDp = 360)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun LightPreview() = PreviewSubtitles(ThemeMode.LIGHT)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkPreview() = PreviewSubtitles(ThemeMode.DARK)
