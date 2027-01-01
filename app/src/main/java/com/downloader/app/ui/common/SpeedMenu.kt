package com.downloader.app.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** From 1x to 2x in steps of 0.1, and on to 3x in steps of 0.2. Whole numbers first, so that 1.1 is exactly 1.1. */
internal val SPEEDS: List<Float> = ((10..20) + (22..30 step 2)).map { it / 10f }

private val QUICK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.5f, 2f, 3f)

internal fun speedLabel(speed: Float) = "${speed.toString().removeSuffix(".0").replace('.', ',')}x"

/** The next of [SPEEDS] in one direction, or null at the end. Works from a speed between or below them too. */
internal fun nextSpeed(speed: Float, faster: Boolean): Float? =
    if (faster) SPEEDS.firstOrNull { it > speed } else SPEEDS.lastOrNull { it < speed }

/** Stays open, so the user can hear a speed and still change it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedMenu(isOpen: Boolean, speed: Float, onSelect: (Float) -> Unit, onDismiss: () -> Unit) {
    DropdownMenu(isOpen, onDismiss) {
        val slider = remember { SliderState(steps = SPEEDS.size - 2, trackRange = 0f..SPEEDS.lastIndex.toFloat()) }
        LaunchedEffect(speed) { slider.value = SPEEDS.indices.minBy { abs(SPEEDS[it] - speed) }.toFloat() }
        Column(Modifier.width(300.dp).padding(horizontal = 4.dp, vertical = 4.dp)) {
            Text(
                "Kecepatan ${speedLabel(speed)}",
                // The buttons below say what they do, not what came of it.
                Modifier.padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton("−", "Lebih lambat", nextSpeed(speed, faster = false), onSelect)
                Slider(
                    state = slider,
                    onValueChange = { position ->
                        slider.value = position
                        val chosen = SPEEDS[position.roundToInt()]
                        if (chosen != speed) onSelect(chosen)
                    },
                    modifier = Modifier.weight(1f).semantics {
                        contentDescription = "Kecepatan"
                        stateDescription = speedLabel(speed)
                    },
                )
                StepButton("+", "Lebih cepat", nextSpeed(speed, faster = true), onSelect)
            }
            // In a large font they need a second line.
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                QUICK_SPEEDS.forEach { option ->
                    val isSelected = option == speed
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onSelect(option) }
                            .semantics { selected = isSelected }
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            speedLabel(option),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (isSelected) FontWeight.Bold else null,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepButton(sign: String, label: String, target: Float?, onSelect: (Float) -> Unit) {
    IconButton({ target?.let(onSelect) }, Modifier.semantics { contentDescription = label }, enabled = target != null) {
        Text(sign, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
    }
}
