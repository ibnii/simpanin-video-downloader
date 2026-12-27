package com.downloader.app.ui.collection

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** [before] and everything from [from] to [to], in either direction. */
internal fun selectAcross(order: List<Long>, before: Set<Long>, from: Long, to: Long): Set<Long> {
    val start = order.indexOf(from)
    val end = order.indexOf(to)
    if (start < 0 || end < 0) return before
    return before + order.subList(minOf(start, end), maxOf(start, end) + 1)
}

private class Drag(val startY: Float, val y: Float)

/**
 * Holding a row down and then moving over others. [onStart] gets the row and says whether it can be selected; [onReach]
 * gets the row nearest to the finger. Near [topEdge] and [bottomEdge], which other things cover, the list scrolls along.
 */
@Composable
internal fun Modifier.dragToSelect(
    list: LazyListState,
    ids: Map<Any, Long>,
    topEdge: Dp,
    bottomEdge: Dp,
    onStart: (Long) -> Boolean,
    onReach: (Long) -> Unit,
): Modifier {
    val currentIds by rememberUpdatedState(ids)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnReach by rememberUpdatedState(onReach)
    val density = LocalDensity.current
    var drag by remember { mutableStateOf<Drag?>(null) }

    fun reach(y: Float) {
        list.layoutInfo.visibleItemsInfo.filter { it.key in currentIds }
            .minByOrNull { maxOf(it.offset - y, y - (it.offset + it.size), 0f) }
            ?.let { currentOnReach(currentIds.getValue(it.key)) }
    }

    LaunchedEffect(drag != null) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val finger = drag ?: break
            val speed = with(density) {
                val slop = 16.dp.toPx()
                val above = topEdge.toPx() - finger.y
                val below = finger.y - (list.layoutInfo.viewportSize.height - bottomEdge.toPx())
                // A row that is held down near an edge must not run away before the finger moves.
                val depth = when {
                    above > 0 && finger.y < finger.startY - slop -> -above
                    below > 0 && finger.y > finger.startY + slop -> below
                    else -> 0f
                }
                (depth * 8).coerceIn(-1200.dp.toPx(), 1200.dp.toPx())
            }
            if (speed != 0f) {
                list.scrollBy(speed * (now - last) / 1_000_000_000f)
                reach(finger.y)
            }
            last = now
        }
    }

    return pointerInput(list) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val startY = held.position.y
            val id = list.layoutInfo.visibleItemsInfo
                .firstOrNull { startY >= it.offset && startY < it.offset + it.size }
                ?.let { currentIds[it.key] }
            if (id == null || !currentOnStart(id)) return@awaitEachGesture
            drag = Drag(startY, startY)
            try {
                while (true) {
                    // Before the rows and the list see it: letting go is not a tap, and moving does not scroll.
                    val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                    changes.forEach { it.consume() }
                    val finger = changes.firstOrNull { it.id == held.id } ?: break
                    if (!finger.pressed) break
                    drag = Drag(startY, finger.position.y)
                    reach(finger.position.y)
                }
            } finally {
                drag = null
            }
        }
    }
}
