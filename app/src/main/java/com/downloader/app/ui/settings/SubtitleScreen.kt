package com.downloader.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.downloader.app.core.SubtitleColor
import com.downloader.app.core.SubtitleFont
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.LocalMessages
import com.downloader.app.ui.player.SubtitleText
import com.downloader.app.ui.player.family
import kotlin.math.roundToInt

@Composable
internal fun SubtitleScreen(
    saved: SubtitleStyle,
    restored: SubtitleStyle?,
    onChange: (SubtitleStyle) -> Unit,
    onRestore: (SubtitleStyle) -> Unit,
    onRestoredShown: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    // Follows the finger right away; a slider is only saved when it is let go.
    var style by remember { mutableStateOf(saved) }
    // The undo may come from an earlier visit to this page. [saved] itself is not followed, because it lags behind the finger.
    LaunchedEffect(restored) {
        if (restored != null) {
            style = restored
            onRestoredShown()
        }
    }
    val messages = LocalMessages.current
    val change = { next: SubtitleStyle ->
        style = next
        onChange(next)
    }
    // Kept here because turning the screen moves the scene and its controls to another place.
    var tab by rememberSaveable { mutableStateOf(SubtitleTab.TEXT) }
    var wasDragged by rememberSaveable { mutableStateOf(false) }
    var mixing by rememberSaveable { mutableStateOf<ColorPart?>(null) }
    val controls = @Composable { controlsModifier: Modifier ->
        SubtitleControls(
            tab, { tab = it }, style, onDrag = { style = it }, onDragEnd = { onChange(style) }, change, { mixing = it }, controlsModifier,
        )
    }
    Column(modifier.fillMaxSize()) {
        BackTitle("Tampilan subtitle", onBack) {
            TextButton(
                onClick = {
                    val before = style
                    change(SubtitleStyle())
                    messages?.show("Tampilan subtitle kembali ke setelan awal", "Urungkan") { onRestore(before) }
                },
                enabled = style != SubtitleStyle(),
            ) { Text("Setelan awal") }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val height = maxHeight
            val scene = @Composable { sceneModifier: Modifier ->
                Box(sceneModifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    SubtitleScene(
                        style,
                        showHint = !wasDragged,
                        onDrag = {
                            wasDragged = true
                            style = style.copy(position = it)
                        },
                        onDragEnd = { onChange(style) },
                    )
                }
            }
            // The scene stays in view while the options scroll.
            if (maxWidth > height) {
                Row {
                    scene(Modifier.weight(1f).height(height - 16.dp))
                    controls(Modifier.weight(1f))
                }
            } else {
                Column {
                    scene(Modifier.fillMaxWidth().height(height * 0.5f))
                    controls(Modifier.weight(1f).padding(top = 16.dp))
                }
            }
        }
    }
    when (mixing) {
        ColorPart.TEXT -> ColorSheet(
            "Warna teks", style.textColor, { style.copy(textColor = it) },
            onPick = { change(style.copy(textColor = it)) }, onDismiss = { mixing = null },
        )
        ColorPart.BACKGROUND -> ColorSheet(
            "Warna latar", style.background ?: SubtitleColor.BLACK, { style.copy(background = it) },
            onPick = { change(style.copy(background = it)) }, onDismiss = { mixing = null },
        )
        null -> Unit
    }
}

private enum class ColorPart { TEXT, BACKGROUND }

/** The shape of nearly every drama. */
private const val DRAMA_ASPECT = 9f / 16

/** An upright screen in miniature, with the black bars a drama gets: everything in it, the text included, is as large as in the player times one scale. */
@Composable
private fun SubtitleScene(style: SubtitleStyle, showHint: Boolean, onDrag: (Int) -> Unit, onDragEnd: () -> Unit) {
    val screen = LocalWindowInfo.current.containerSize
    val shortSide = minOf(screen.width, screen.height).coerceAtLeast(1)
    val longSide = maxOf(screen.width, screen.height).coerceAtLeast(1)
    var exactPosition by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        Modifier
            .aspectRatio((shortSide.toFloat() / longSide).coerceIn(0.45f, 0.75f), matchHeightConstraintsFirst = true)
            .clip(MaterialTheme.shapes.large)
            .background(Color.Black)
            .clearAndSetSemantics { contentDescription = "Contoh subtitle" },
    ) {
        val pictureHeight = minOf(constraints.maxHeight.toFloat(), constraints.maxWidth / DRAMA_ASPECT)
        val density = LocalDensity.current
        val miniature = Density(density.density * constraints.maxWidth / shortSide, density.fontScale)
        Box(Modifier.align(Alignment.Center).aspectRatio(DRAMA_ASPECT).clipToBounds().drawBehind { drawScene() })
        Box(
            Modifier.fillMaxSize().draggable(
                state = rememberDraggableState { delta ->
                    val range = SubtitleStyle.POSITIONS
                    exactPosition = (exactPosition - delta * 100 / pictureHeight)
                        .coerceIn(range.first.toFloat(), range.last.toFloat())
                    onDrag(exactPosition.roundToInt())
                },
                orientation = Orientation.Vertical,
                onDragStarted = { exactPosition = style.position.toFloat() },
                onDragStopped = { onDragEnd() },
            ),
        ) {
            CompositionLocalProvider(LocalDensity provides miniature) {
                SubtitleText("Kamu dari mana saja?", style, DRAMA_ASPECT)
            }
        }
        if (showHint) {
            Text(
                "Geser teksnya",
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** Somebody at dusk. It is bright at the top and dark at the bottom, so the text can be judged on both. */
private fun DrawScope.drawScene() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF2C9A1), Color(0xFFB98A93), Color(0xFF4A4A6A), Color(0xFF1F2436))))
    drawCircle(Color(0xFFFFE9C9), size.width * 0.13f, Offset(size.width * 0.78f, size.height * 0.2f))
    val hair = Color(0xFF231F2E)
    val center = size.width * 0.46f
    drawOval(hair, Offset(center - size.width * 0.23f, size.height * 0.28f), Size(size.width * 0.46f, size.height * 0.31f))
    drawRoundRect(
        Color(0xFF3B4C74),
        Offset(center - size.width * 0.4f, size.height * 0.57f),
        Size(size.width * 0.8f, size.height * 0.6f),
        CornerRadius(size.width * 0.28f),
    )
    drawRect(Color(0xFFC98F78), Offset(center - size.width * 0.07f, size.height * 0.5f), Size(size.width * 0.14f, size.height * 0.09f))
    drawOval(Color(0xFFE0A98F), Offset(center - size.width * 0.16f, size.height * 0.32f), Size(size.width * 0.32f, size.height * 0.22f))
    drawArc(
        hair, startAngle = 180f, sweepAngle = 180f, useCenter = true,
        topLeft = Offset(center - size.width * 0.18f, size.height * 0.3f), size = Size(size.width * 0.36f, size.height * 0.15f),
    )
}

private enum class SubtitleTab(val label: String) { TEXT("Teks"), COLOR("Warna"), POSITION("Posisi") }

@Composable
private fun SubtitleControls(
    tab: SubtitleTab,
    onTabChange: (SubtitleTab) -> Unit,
    style: SubtitleStyle,
    onDrag: (SubtitleStyle) -> Unit,
    onDragEnd: () -> Unit,
    onChange: (SubtitleStyle) -> Unit,
    onMix: (ColorPart) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        TabPills(tab, onTabChange)
        // Each tab starts at its top.
        key(tab) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp + LocalBottomBarSpace.current),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (tab) {
                    SubtitleTab.TEXT -> {
                        ValueSlider(
                            "Ukuran", style.textSize, SubtitleStyle.SIZES, step = 2, describe = { "$it" },
                            onDrag = { onDrag(style.copy(textSize = it)) }, onDragEnd,
                            onStep = { onChange(style.copy(textSize = it)) },
                            less = { Text("A", fontSize = 14.sp) }, lessLabel = "Perkecil teks",
                            more = { Text("A", fontSize = 22.sp) }, moreLabel = "Perbesar teks",
                        )
                        OptionTitle("Font", style.font.label)
                        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SubtitleFont.entries.forEach { font ->
                                ChoiceChip(
                                    font.label, font == style.font, { onChange(style.copy(font = font)) }, fontFamily = font.family,
                                )
                            }
                        }
                    }
                    SubtitleTab.COLOR -> {
                        OptionTitle("Teks", style.textColor.label)
                        Swatches(
                            SubtitleColor.PRESETS, style.textColor, onMix = { onMix(ColorPart.TEXT) },
                        ) { color ->
                            color?.let { onChange(style.copy(textColor = it)) }
                        }
                        OptionTitle("Latar", style.background?.label ?: NO_BACKGROUND)
                        Swatches(
                            listOf(null) + SubtitleColor.PRESETS, style.background, onMix = { onMix(ColorPart.BACKGROUND) },
                        ) { onChange(style.copy(background = it)) }
                    }
                    SubtitleTab.POSITION -> {
                        ValueSlider(
                            "Jarak dari bawah", style.position, SubtitleStyle.POSITIONS, step = 5, describe = { "$it%" },
                            onDrag = { onDrag(style.copy(position = it)) }, onDragEnd,
                            onStep = { onChange(style.copy(position = it)) },
                            less = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null) }, lessLabel = "Turunkan teks",
                            more = { Icon(Icons.Default.KeyboardArrowUp, contentDescription = null) }, moreLabel = "Naikkan teks",
                        )
                        Text(
                            "Dihitung dari tepi bawah gambar video. Teksnya juga bisa digeser langsung di contoh. Saat layar mendatar, jaraknya setengah dari ini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPills(selected: SubtitleTab, onSelect: (SubtitleTab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        SubtitleTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .selectable(isSelected, role = Role.Tab, onClick = { onSelect(tab) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tab.label,
                    color = with(MaterialTheme.colorScheme) { if (isSelected) onPrimaryContainer else onSurfaceVariant },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Names the chosen [value], so no choice is shown by its colour or shape alone. */
@Composable
private fun OptionTitle(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ValueSlider(
    label: String,
    value: Int,
    range: IntRange,
    step: Int,
    describe: (Int) -> String,
    onDrag: (Int) -> Unit,
    onDragEnd: () -> Unit,
    onStep: (Int) -> Unit,
    less: @Composable () -> Unit,
    lessLabel: String,
    more: @Composable () -> Unit,
    moreLabel: String,
) {
    OptionTitle(label, describe(value))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(
            { onStep((value - step).coerceIn(range)) },
            Modifier.size(48.dp).semantics { contentDescription = lessLabel },
            enabled = value > range.first,
        ) { Box(Modifier.clearAndSetSemantics {}) { less() } }
        Slider(
            value = value.toFloat(),
            onValueChange = { onDrag(it.roundToInt()) },
            modifier = Modifier.weight(1f).semantics {
                contentDescription = label
                stateDescription = describe(value)
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChangeFinished = onDragEnd,
        )
        FilledTonalIconButton(
            { onStep((value + step).coerceIn(range)) },
            Modifier.size(48.dp).semantics { contentDescription = moreLabel },
            enabled = value < range.last,
        ) { Box(Modifier.clearAndSetSemantics {}) { more() } }
    }
}

private const val NO_BACKGROUND = "Tanpa latar"

/** Null stands for no colour at all. The last circle is for any other colour. */
@Composable
private fun Swatches(
    colors: List<SubtitleColor?>,
    selected: SubtitleColor?,
    onMix: () -> Unit,
    onSelect: (SubtitleColor?) -> Unit,
) {
    // Lines the circles up with the text above, not their larger touch areas.
    FlowRow(Modifier.fillMaxWidth().offset(x = (-6).dp).selectableGroup()) {
        colors.forEach { color ->
            val isSelected = color == selected
            val fill = color?.let { Color(it.argb) } ?: Color.Transparent
            Swatch(color?.label ?: NO_BACKGROUND, isSelected, SolidColor(fill), { onSelect(color) }) {
                when {
                    color == null -> Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                    isSelected -> Icon(Icons.Default.Check, contentDescription = null, tint = fill.contrasting)
                }
            }
        }
        val mixed = selected?.takeIf { it !in colors }?.let { Color(it.argb) }
        Swatch(
            "Warna lain", mixed != null, mixed?.let(::SolidColor) ?: Brush.sweepGradient(HUES), onMix,
        ) {
            if (mixed != null) {
                Icon(Icons.Default.Edit, contentDescription = null, Modifier.size(20.dp), tint = mixed.contrasting)
            } else {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    Modifier.size(24.dp).background(MaterialTheme.colorScheme.surface, CircleShape).padding(2.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun Swatch(label: String, selected: Boolean, fill: Brush, onClick: () -> Unit, mark: @Composable () -> Unit) {
    val outline = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .border(if (selected) 3.dp else 1.dp, outline, CircleShape)
                // The gap keeps the ring visible around a colour like its own.
                .padding(if (selected) 5.dp else 1.dp)
                .background(fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) { mark() }
    }
}

private val Color.contrasting: Color get() = if (luminance() > 0.4f) Color.Black else Color.White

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
        else -> "#$code"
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
    DownloaderTheme(mode) { Surface { SubtitleScreen(SubtitleStyle(), null, {}, {}, {}, {}) } }

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 720, heightDp = 360)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun LightPreview() = PreviewSubtitles(ThemeMode.LIGHT)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DarkPreview() = PreviewSubtitles(ThemeMode.DARK)
