package com.downloader.app.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * Measures how loud videos are, one at a time, and remembers it. Measuring runs in [scope] and not in the coroutine that
 * asks for it, so leaving a page does not throw the work away. [scope] must stay on a single thread.
 */
internal class LoudnessKeeper(
    private val scope: CoroutineScope,
    /** LUFS of the file at an address, or null if it cannot be measured. */
    private val measure: suspend (uri: String) -> Float?,
    private val load: suspend (id: Long) -> Float?,
    private val save: (id: Long, lufs: Float) -> Unit,
) {
    private class Measuring(val clip: Clip, val result: Deferred<Float?>)

    private val known = mutableMapOf<Long, Float>()

    /** Addresses instead of ids, because a file that was moved while the player was open deserves another try. */
    private val failed = mutableSetOf<String>()
    private var running: Measuring? = null
    private var waiting = emptyList<Clip>()
    private var ahead: Job? = null

    /** For the video that is opened now, so it goes before all others. Null if it cannot be measured. */
    suspend fun of(clip: Clip): Float? {
        waiting = emptyList()
        recall(clip)?.let { return it }
        if (clip.uri in failed) return null
        val measuring = running?.takeIf { it.result.isActive && it.clip.id == clip.id && it.clip.uri == clip.uri } ?: start(clip)
        return measuring.result.await()
    }

    /** Measures [clips] in the background, in this order, instead of those that still wait. */
    fun measureAhead(clips: List<Clip>) {
        waiting = clips
        if (ahead?.isActive == true) return
        ahead = scope.launch {
            while (true) {
                running?.result?.join()
                val clip = waiting.firstOrNull() ?: break
                val isSettled = recall(clip) != null || clip.uri in failed
                // A video may have been opened during the look, and that one goes first.
                if (clip !in waiting || running?.result?.isActive == true) continue
                waiting = waiting - clip
                if (!isSettled) start(clip)
            }
        }
    }

    /** Stops all measuring except for the video that is [opened]. */
    fun stopAhead(opened: Clip?) {
        ahead?.cancel()
        waiting = emptyList()
        running?.takeIf { it.clip.id != opened?.id }?.result?.cancel()
    }

    private suspend fun recall(clip: Clip): Float? {
        if (clip.id !in known && clip.id != OUTSIDE_ID) load(clip.id)?.let { known[clip.id] = it }
        // Read again, because a measurement may have ended in the meantime.
        return known[clip.id]
    }

    private fun start(clip: Clip): Measuring {
        running?.result?.cancel()
        val result = scope.async {
            measure(clip.uri).also { lufs ->
                when {
                    lufs == null -> failed += clip.uri
                    else -> {
                        known[clip.id] = lufs
                        // Files of other apps have no id of their own.
                        if (clip.id != OUTSIDE_ID) save(clip.id, lufs)
                    }
                }
            }
        }
        return Measuring(clip, result).also { running = it }
    }
}
