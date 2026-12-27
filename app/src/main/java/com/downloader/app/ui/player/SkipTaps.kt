package com.downloader.app.ui.player

enum class Side(val sign: Int) { BACK(-1), FORWARD(1) }

sealed interface TapResult {
    /** Counts as a single tap unless another one follows within [SkipTaps.DOUBLE_TAP_MS]. */
    data object Wait : TapResult

    /** Skip one more step. [totalSeconds] is the sum of this series of taps. */
    data class Skip(val side: Side, val totalSeconds: Int) : TapResult
}

/** Tells single taps from double taps, where every further tap on the same side skips another step. */
class SkipTaps {
    private var lastSide: Side? = null
    private var lastTime = 0L
    private var total = 0

    fun tap(side: Side, timeMs: Long): TapResult {
        val window = if (total > 0) SERIES_MS else DOUBLE_TAP_MS
        val continues = side == lastSide && timeMs - lastTime <= window
        lastSide = side
        lastTime = timeMs
        total = if (continues) total + STEP_SECONDS else 0
        return if (continues) TapResult.Skip(side, total) else TapResult.Wait
    }

    companion object {
        const val STEP_SECONDS = 5
        const val DOUBLE_TAP_MS = 300L
        const val SERIES_MS = 800L
    }
}
