package com.downloader.app.ui.player

/** A sideways swipe that moves through the video, from where it began to where it is now. */
data class Slide(val fromMs: Long, val toMs: Long) {
    fun label(durationMs: Long): String {
        val seconds = toMs / 1_000 - fromMs / 1_000
        return "${if (seconds > 0) "+" else ""}$seconds detik · ${time(toMs)} / ${time(durationMs)}"
    }
}

/** [fraction] is the swiped part of the screen width, negative to the left. */
internal fun slideTarget(fromMs: Long, fraction: Float, durationMs: Long): Long {
    val widthMs = minOf(SLIDE_WIDTH_MS, durationMs)
    // Reaching the very end would open the next episode while the finger is still down.
    return (fromMs + (fraction * widthMs).toLong()).coerceIn(0, (durationMs - END_GAP_MS).coerceAtLeast(0))
}

private const val SLIDE_WIDTH_MS = 90_000L
internal const val END_GAP_MS = 500L
