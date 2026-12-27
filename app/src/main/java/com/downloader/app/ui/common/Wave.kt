package com.downloader.app.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.sin

/** Goes from 0 to 1 forever. With animations turned off in Android it rests at 1. */
@Composable
internal fun rememberLoop(millis: Int, label: String): State<Float> =
    rememberInfiniteTransition(label).animateFloat(0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing)), label)

/** Makes this path the water in a tank of this [size]: filled up to [level], with waves of [height] pixels. */
internal fun Path.fillWithWater(size: Size, level: Float, phase: Float, height: Float, step: Float) {
    val surface = size.height * (1f - level)
    rewind()
    // Reaches past the edges, so an outline of the water shows only its surface.
    moveTo(-step, size.height + step)
    var x = -step
    while (x < size.width + step) {
        lineTo(x, surface + height * sin(2 * PI * (x / size.width * 1.5 + phase)).toFloat())
        x += step
    }
    lineTo(x, size.height + step)
    close()
}
