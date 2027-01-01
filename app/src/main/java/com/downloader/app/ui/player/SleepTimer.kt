package com.downloader.app.ui.player

/** When the player pauses by itself. */
sealed interface SleepTimer {
    /** [endsAtMs] is a time since the phone started, so setting its clock makes no difference. */
    data class InMinutes(val minutes: Int, val endsAtMs: Long) : SleepTimer {
        fun isDue(nowMs: Long): Boolean = nowMs >= endsAtMs
    }

    /** The next episode then does not open by itself. */
    data object AfterEpisode : SleepTimer

    companion object {
        val MINUTES = listOf(15, 30, 60)

        fun inMinutes(minutes: Int, nowMs: Long) = InMinutes(minutes, nowMs + minutes * MINUTE_MS)
    }
}

internal const val AFTER_EPISODE = "Setelah episode ini"

/** What is left of the timer. The last minute counts as a whole one. */
internal fun SleepTimer?.status(nowMs: Long): String = when (this) {
    null -> "Mati"
    SleepTimer.AfterEpisode -> AFTER_EPISODE
    is SleepTimer.InMinutes -> "Sisa ${((endsAtMs - nowMs + MINUTE_MS - 1) / MINUTE_MS).coerceIn(1L, minutes.toLong())} menit"
}

private const val MINUTE_MS = 60_000L
