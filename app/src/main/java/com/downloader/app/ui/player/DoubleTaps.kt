package com.downloader.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Runs single taps once no second one followed, and remembers what the skip overlay shows. */
internal class DoubleTaps(private val scope: CoroutineScope) {
    private val taps = SkipTaps()
    private var single: Job? = null
    private var hiding: Job? = null

    /** Kept after the series ended, for the overlay that is still fading out. */
    var last by mutableStateOf<ShownSkip?>(null)
        private set
    var isShown by mutableStateOf(false)
        private set

    fun tap(side: Side, position: Offset, timeMs: Long, onSingle: () -> Unit, onSkip: (seconds: Int) -> Unit) {
        cancelSingle()
        when (val result = taps.tap(side, timeMs)) {
            TapResult.Wait -> single = scope.launch {
                delay(SkipTaps.DOUBLE_TAP_MS)
                onSingle()
            }
            is TapResult.Skip -> {
                onSkip(side.sign * SkipTaps.STEP_SECONDS)
                last = ShownSkip(side, result.totalSeconds, position)
                isShown = true
                hiding?.cancel()
                hiding = scope.launch {
                    delay(SkipTaps.SERIES_MS)
                    isShown = false
                }
            }
        }
    }

    fun cancelSingle() {
        single?.cancel()
    }
}

internal data class ShownSkip(val side: Side, val totalSeconds: Int, val position: Offset)

@Composable
internal fun rememberDoubleTaps(): DoubleTaps {
    val scope = rememberCoroutineScope()
    return remember { DoubleTaps(scope) }
}

internal fun sideOf(x: Float, width: Int): Side = if (x < width / 2f) Side.BACK else Side.FORWARD

internal fun skipActions(skip: (Int) -> Unit): List<CustomAccessibilityAction> = Side.entries.map { side ->
    CustomAccessibilityAction("${if (side == Side.BACK) "Mundur" else "Maju"} ${SkipTaps.STEP_SECONDS} detik") {
        skip(side.sign * SkipTaps.STEP_SECONDS)
        true
    }
}

/** Like YouTube: a half oval on the tapped side, a ripple from the finger, and arrows that light up in turn. */
@Composable
internal fun SkipOverlay(taps: DoubleTaps) {
    AnimatedVisibility(taps.isShown, Modifier.fillMaxSize(), enter = fadeIn(tween(100)), exit = fadeOut(tween(250))) {
        val skip = taps.last ?: return@AnimatedVisibility
        val ripple = remember { Animatable(0f) }
        LaunchedEffect(skip) {
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(RIPPLE_MS, easing = LinearOutSlowInEasing))
        }
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                clipPath(halfOval(size, skip.side)) {
                    drawRect(Color.Black.copy(alpha = 0.2f))
                    drawRect(Color.White.copy(alpha = 0.14f))
                    drawCircle(
                        Color.White.copy(alpha = 0.18f * (1f - ripple.value)),
                        radius = hypot(size.width * OVAL_WIDTH, size.height) * ripple.value,
                        center = skip.position,
                    )
                }
            }
            Column(
                Modifier
                    .align(if (skip.side == Side.BACK) Alignment.CenterStart else Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(OVAL_WIDTH),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SkipArrows(skip.side)
                Text("${skip.totalSeconds} detik", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SkipArrows(side: Side) {
    val step by rememberInfiniteTransition(label = "arrows").animateFloat(
        initialValue = 0f,
        targetValue = ARROWS.toFloat(),
        animationSpec = infiniteRepeatable(tween(ARROWS_MS, easing = LinearEasing)),
        label = "step",
    )
    Canvas(Modifier.size(width = 48.dp, height = 18.dp)) {
        val width = size.width / ARROWS
        repeat(ARROWS) { index ->
            val left = if (side == Side.FORWARD) index * width else size.width - (index + 1) * width
            drawArrow(left, width, side, alpha = arrowAlpha(index, step))
        }
    }
}

private fun DrawScope.drawArrow(left: Float, width: Float, side: Side, alpha: Float) {
    val (base, tip) = if (side == Side.FORWARD) left to left + width else left + width to left
    val arrow = Path().apply {
        moveTo(base, 0f)
        lineTo(tip, size.height / 2)
        lineTo(base, size.height)
        close()
    }
    drawPath(arrow, Color.White, alpha)
}

/** The brightest arrow is the one that [step] is at, and the light wraps around to the first one. */
internal fun arrowAlpha(index: Int, step: Float): Float {
    val distance = abs(step - index)
    return 0.3f + 0.7f * (1f - minOf(distance, ARROWS - distance)).coerceAtLeast(0f)
}

/** An oval around the middle of the screen's edge. It is taller than the screen, so its ends are cut off. */
private fun halfOval(size: Size, side: Side): Path {
    val center = Offset(if (side == Side.BACK) 0f else size.width, size.height / 2)
    val radius = Size(size.width * OVAL_WIDTH, size.height * OVAL_REACH)
    return Path().apply {
        addOval(Rect(center.x - radius.width, center.y - radius.height, center.x + radius.width, center.y + radius.height))
    }
}

/** The part of the screen width that the oval covers, and half its height as a part of the screen height. */
private const val OVAL_WIDTH = 0.44f
private const val OVAL_REACH = 0.6f
private const val RIPPLE_MS = 500
private const val ARROWS = 3
private const val ARROWS_MS = 750
