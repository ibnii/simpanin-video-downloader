package com.downloader.app.ui.audio

import android.os.SystemClock
import com.downloader.app.ui.common.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal sealed interface Sleep {
    /** [endsAtMs] on the clock of [SystemClock.elapsedRealtime], which nobody can set to another time. */
    data class At(val endsAtMs: Long, val minutes: Int) : Sleep
    data object AfterTrack : Sleep
}

internal val SLEEP_MINUTES = listOf(15, 30, 60)

internal fun sleepIn(minutes: Int, nowMs: Long = SystemClock.elapsedRealtime()) = Sleep.At(nowMs + minutes * 60_000L, minutes)

internal fun sleepLabel(sleep: Sleep?, nowMs: Long): String = when (sleep) {
    null -> "Timer"
    Sleep.AfterTrack -> "Timer: setelah audio ini"
    is Sleep.At -> "Timer ${formatDuration(((sleep.endsAtMs - nowMs).coerceAtLeast(0) + 999).div(1_000).toInt())}"
}

/** Quieter and quieter over the last [FADE_MS]. */
internal fun sleepVolume(leftMs: Long): Float = (leftMs.toFloat() / FADE_MS).coerceIn(0f, 1f)

/** Pauses at the chosen time. Lives as long as the service, whether or not a screen is open. */
internal class SleepTimer(
    private val state: MutableStateFlow<Sleep?>,
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val setVolume: (Float) -> Unit,
    private val pause: () -> Unit,
) {
    private var waiting: Job? = null
    private var isFading = false

    val stopsAfterTrack: Boolean get() = state.value == Sleep.AfterTrack

    fun set(sleep: Sleep?) {
        waiting?.cancel()
        waiting = null
        if (isFading) setVolume(1f)
        isFading = false
        state.value = sleep
        if (sleep is Sleep.At) waiting = scope.launch { waitFor(sleep) }
    }

    private suspend fun waitFor(sleep: Sleep.At) {
        while (true) {
            val left = sleep.endsAtMs - now()
            if (left <= 0) break
            if (left > FADE_MS) {
                // In pieces, because a delay stands still while the phone sleeps with the audio paused.
                delay(minOf(left - FADE_MS, CHECK_MS))
            } else {
                isFading = true
                setVolume(sleepVolume(left))
                delay(FADE_STEP_MS)
            }
        }
        pause()
        set(null)
    }

    /** True if the audio has to stop here. */
    fun onTrackEnd(): Boolean {
        if (!stopsAfterTrack) return false
        set(null)
        return true
    }

    /** A timer that ran out long ago, while the audio was paused, must not stop what the user starts now. */
    fun onPlay() {
        val sleep = state.value as? Sleep.At ?: return
        if (now() - sleep.endsAtMs > OVERDUE_MS) set(null)
    }

    private companion object {
        const val CHECK_MS = 10_000L
        const val FADE_STEP_MS = 100L
        const val OVERDUE_MS = 1_000L
    }
}

private const val FADE_MS = 5_000L
