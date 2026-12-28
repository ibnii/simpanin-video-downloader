package com.downloader.app.ui.collection

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.downloader.app.ui.common.dragToSelect

/** [before] and everything from [from] to [to], in either direction. */
internal fun selectAcross(order: List<Long>, before: Set<Long>, from: Long, to: Long): Set<Long> {
    val start = order.indexOf(from)
    val end = order.indexOf(to)
    if (start < 0 || end < 0) return before
    return before + order.subList(minOf(start, end), maxOf(start, end) + 1)
}

/** [ids] holds the rows that can be selected, by their key. */
@Composable
internal fun Modifier.dragToSelect(
    list: LazyListState,
    ids: Map<Any, Long>,
    topEdge: Dp,
    bottomEdge: Dp,
    onStart: (Long) -> Boolean,
    onReach: (Long) -> Unit,
): Modifier = dragToSelect(
    scroll = list,
    viewportHeight = { list.layoutInfo.viewportSize.height },
    itemAt = { finger ->
        list.layoutInfo.visibleItemsInfo
            .firstOrNull { finger.y >= it.offset && finger.y < it.offset + it.size }
            ?.let { ids[it.key] }
    },
    nearest = { finger ->
        list.layoutInfo.visibleItemsInfo.filter { it.key in ids }
            .minByOrNull { maxOf(it.offset - finger.y, finger.y - (it.offset + it.size), 0f) }
            ?.let { ids.getValue(it.key) }
    },
    topEdge = topEdge,
    bottomEdge = bottomEdge,
    onStart = onStart,
    onReach = onReach,
)
