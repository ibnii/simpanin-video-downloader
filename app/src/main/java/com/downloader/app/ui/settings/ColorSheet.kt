package com.downloader.app.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.downloader.app.core.SubtitleColor
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.player.SubtitleText
import kotlin.math.roundToInt

internal val HUES = List(7) { Color.hsv(it * 60f, 1f, 1f) }

/** Any colour, by eye or by its code. [sample] is the subtitle with the colour that is being considered. */
@Composable
internal fun ColorSheet(
    title: String,
    initial: SubtitleColor,
    sample: (SubtitleColor) -> SubtitleStyle,
    onPick: (SubtitleColor) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = remember { initial.toHsv() }
    // The hue is kept apart from the colour, because white, gray and black have none to go back to.
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(start[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(start[2]) }
    var code by rememberSaveable { mutableStateOf(initial.code) }
    val typed = SubtitleColor.ofCode(code)
    val color = typed ?: hsvColor(hue, saturation, brightness)

    fun move(newHue: Float = hue, newSaturation: Float = saturation, newBrightness: Float = brightness) {
        hue = newHue
        saturation = newSaturation.coerceIn(0f, 1f)
        brightness = newBrightness.coerceIn(0f, 1f)
        code = hsvColor(hue, saturation, brightness).code
    }

    TitledSheet(title, onDismiss) { close ->
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Brush.horizontalGradient(listOf(Color(0xFFF2C9A1), Color(0xFFB98A93), Color(0xFF1F2436))))
                    .clearAndSetSemantics { contentDescription = "Contoh subtitle" },
            ) {
                val bottom = with(LocalDensity.current) { 20.dp.roundToPx() }
                SubtitleText("Kamu dari mana saja?", sample(color).copy(position = 0), controlsHeight = bottom)
            }
            ShadePanel(hue, saturation, brightness) { x, y -> move(newSaturation = x, newBrightness = y) }
            HueSlider(hue) { move(newHue = it) }
            OutlinedTextField(
                value = code,
                onValueChange = { text ->
                    code = text.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6)
                    SubtitleColor.ofCode(code)?.toHsv()?.let { (newHue, newSaturation, newBrightness) ->
                        if (newSaturation > 0f) hue = newHue
                        saturation = newSaturation
                        brightness = newBrightness
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Kode warna") },
                prefix = { Text("#") },
                supportingText = if (typed == null) ({ Text("Isi 6 angka atau huruf A sampai F") }) else null,
                isError = typed == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(close) { Text("Batal") }
                Button(
                    {
                        onPick(color)
                        close()
                    },
                    enabled = typed != null,
                ) { Text("Pakai") }
            }
        }
    }
}

/** Paler to the left, darker to the bottom. */
@Composable
private fun ShadePanel(hue: Float, saturation: Float, brightness: Float, onMove: (Float, Float) -> Unit) {
    val currentOnMove by rememberUpdatedState(onMove)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(MaterialTheme.shapes.medium)
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun report(at: Offset) = currentOnMove(at.x / size.width, 1 - at.y / size.height)
                    val down = awaitFirstDown()
                    // Taken at once, or the sheet would scroll along.
                    down.consume()
                    report(down.position)
                    drag(down.id) {
                        it.consume()
                        report(it.position)
                    }
                }
            }
            .semantics {
                contentDescription = "Kepekatan dan kecerahan"
                stateDescription = "Pekat ${percent(saturation)}, cerah ${percent(brightness)}"
                fun action(label: String, x: Float, y: Float) = CustomAccessibilityAction(label) {
                    currentOnMove(saturation + x, brightness + y)
                    true
                }
                customActions = listOf(
                    action("Lebih pekat", 0.1f, 0f),
                    action("Lebih pucat", -0.1f, 0f),
                    action("Lebih cerah", 0f, 0.1f),
                    action("Lebih gelap", 0f, -0.1f),
                )
            },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val radius = 11.dp.toPx()
        val center = Offset(
            (saturation * size.width).coerceIn(radius, size.width - radius),
            ((1 - brightness) * size.height).coerceIn(radius, size.height - radius),
        )
        drawCircle(Color.hsv(hue, saturation, brightness), radius, center)
        drawCircle(Color.Black, radius, center, style = Stroke(4.dp.toPx()))
        drawCircle(Color.White, radius, center, style = Stroke(2.dp.toPx()))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HueSlider(hue: Float, onChange: (Float) -> Unit) {
    val state = remember { SliderState(value = hue, trackRange = 0f..360f) }
    SideEffect { state.value = hue }
    Slider(
        state = state,
        onValueChange = onChange,
        modifier = Modifier.semantics { contentDescription = "Rona warna" },
        thumb = {
            Box(
                Modifier
                    .size(28.dp)
                    .background(Color.hsv(hue, 1f, 1f), CircleShape)
                    .border(4.dp, Color.Black, CircleShape)
                    .padding(1.dp)
                    .border(2.dp, Color.White, CircleShape),
            )
        },
        track = { Box(Modifier.fillMaxWidth().height(20.dp).background(Brush.horizontalGradient(HUES), CircleShape)) },
    )
}

private fun percent(part: Float) = "${(part * 100).roundToInt()}%"

private fun hsvColor(hue: Float, saturation: Float, brightness: Float) =
    SubtitleColor(Color.hsv(hue, saturation, brightness).toArgb().toLong() and 0xFFFFFFFF)

private fun SubtitleColor.toHsv() = FloatArray(3).also { android.graphics.Color.colorToHSV(argb.toInt(), it) }
