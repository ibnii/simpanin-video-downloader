package com.downloader.app.ui.common

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private class Drag(val startY: Float, val position: Offset)

/**
 * Holding an item down and then moving over others. [itemAt] finds the item under the finger and [nearest] the one closest
 * to it. [onStart] gets the held item and says whether it can be selected, [onReach] gets each item the finger comes to,
 * and [onEnd] follows when the finger lifts. Near [topEdge] and [bottomEdge] the items scroll along.
 */
@Composable
internal fun <T : Any> Modifier.dragToSelect(
    scroll: ScrollableState,
    viewportHeight: () -> Int,
    itemAt: (Offset) -> T?,
    nearest: (Offset) -> T?,
    topEdge: Dp,
    bottomEdge: Dp,
    onStart: (T) -> Boolean,
    onReach: (T) -> Unit,
    onEnd: () -> Unit = {},
): Modifier {
    val currentItemAt by rememberUpdatedState(itemAt)
    val currentNearest by rememberUpdatedState(nearest)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnReach by rememberUpdatedState(onReach)
    val currentOnEnd by rememberUpdatedState(onEnd)
    val density = LocalDensity.current
    var drag by remember { mutableStateOf<Drag?>(null) }
    // Reading the drag itself here would compose the caller again for every move of the finger.
    val isDragging by remember { derivedStateOf { drag != null } }

    fun reach(position: Offset) {
        currentNearest(position)?.let(currentOnReach)
    }

    LaunchedEffect(isDragging) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val finger = drag ?: break
            val y = finger.position.y
            val speed = with(density) {
                val slop = 16.dp.toPx()
                val above = topEdge.toPx() - y
                val below = y - (viewportHeight() - bottomEdge.toPx())
                // An item that is held down near an edge must not run away before the finger moves.
                val depth = when {
                    above > 0 && y < finger.startY - slop -> -above
                    below > 0 && y > finger.startY + slop -> below
                    else -> 0f
                }
                (depth * 8).coerceIn(-1200.dp.toPx(), 1200.dp.toPx())
            }
            if (speed != 0f) {
                scroll.scrollBy(speed * (now - last) / 1_000_000_000f)
                reach(finger.position)
            }
            last = now
        }
    }

    return pointerInput(scroll) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val startY = held.position.y
            val item = currentItemAt(held.position)
            if (item == null || !currentOnStart(item)) return@awaitEachGesture
            drag = Drag(startY, held.position)
            try {
                while (true) {
                    // Before the items and the list see it: letting go is not a tap, and moving does not scroll.
                    val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                    changes.forEach { it.consume() }
                    val finger = changes.firstOrNull { it.id == held.id } ?: break
                    if (!finger.pressed) break
                    drag = Drag(startY, finger.position)
                    reach(finger.position)
                }
            } finally {
                drag = null
            }
            currentOnEnd()
        }
    }
}
