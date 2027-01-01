package com.downloader.app.ui.status

import com.downloader.app.core.MediaKind
import com.downloader.app.core.StatusItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val CLOCK = DateTimeFormatter.ofPattern("HH.mm")

/** What TalkBack reads for a tile. [position] counts from 1. */
internal fun statusLabel(
    item: StatusItem,
    position: Int,
    saveState: SaveState,
    zone: ZoneId = ZoneId.systemDefault(),
): String = buildString {
    append(if (item.kind == MediaKind.VIDEO) "Status video " else "Status foto ").append(position)
    if (item.modifiedAt > 0) append(", ").append(Instant.ofEpochMilli(item.modifiedAt).atZone(zone).format(CLOCK))
    when (saveState) {
        SaveState.SAVED -> append(", tersimpan")
        SaveState.SAVING -> append(", sedang disimpan")
        SaveState.NONE -> Unit
    }
}
