package com.downloader.app.ui.audio

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** From this length on, audio is something one comes back to, like a podcast, and not a song. */
internal const val LONG_AUDIO_MS = 10 * 60_000L

/** Where to continue audio that was left at [positionMs], or 0 to start over: short audio, or hardly anything left. */
internal fun positionToResume(positionMs: Long, durationMs: Long): Long {
    val isNearEnd = durationMs - positionMs < 15_000 || positionMs >= durationMs * 0.95
    return if (durationMs < LONG_AUDIO_MS || isNearEnd) 0 else positionMs.coerceAtLeast(0)
}

/** Remembers where long audio was left, and continues there whenever it is opened from its start. */
@OptIn(UnstableApi::class)
internal class AudioPositions(
    private val player: Player,
    private val scope: CoroutineScope,
    /** Gets position 0 when there is nothing to remember any more. */
    private val save: (id: Long, positionMs: Long, durationMs: Long) -> Unit,
) : Player.Listener {
    /** By download id. Null until [load], because what is not known yet must not be overwritten. */
    private var positions: MutableMap<Long, Long>? = null

    /** The last item whose length was known. It is needed when the player is already at the next one. */
    private var measured: Pair<Long, Long>? = null
    private var ticking: Job? = null

    fun load(saved: Map<Long, Long>) {
        positions = saved.toMutableMap()
    }

    fun of(item: MediaItem): Long = item.mediaId.toLongOrNull()?.let { positions?.get(it) } ?: 0L

    fun keepCurrent() {
        val item = player.currentMediaItem ?: return
        measure(item)
        keep(item, player.currentPosition)
    }

    private fun measure(item: MediaItem) {
        val id = item.mediaId.toLongOrNull() ?: return
        if (player.duration > 0) measured = id to player.duration
    }

    private fun keep(item: MediaItem, positionMs: Long) {
        val positions = positions ?: return
        val (id, duration) = measured?.takeIf { it.first == item.mediaId.toLongOrNull() } ?: return
        val position = positionToResume(positionMs, duration)
        if ((positions[id] ?: 0L) == position) return
        if (position > 0) positions[id] = position else positions.remove(id)
        save(id, position, duration)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        player.currentMediaItem?.let(::measure)
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        val old = oldPosition.mediaItem ?: return
        if (old.mediaId != newPosition.mediaItem?.mediaId || reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
            keep(old, oldPosition.positionMs)
        } else if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            keepCurrent()
        }
    }

    /** Nothing is heard yet after a jump. When the player went on by itself it is, so [AudioTurns] comes before that. */
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val isJump = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK || reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
        if (!isJump || player.currentPosition > 0) return
        val position = player.currentMediaItem?.let(::of) ?: return
        if (position > 0) player.seekTo(position)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        ticking?.cancel()
        keepCurrent()
        // Another listener may have changed it again in the meantime.
        if (!player.isPlaying) return
        ticking = scope.launch {
            while (true) {
                delay(SAVE_EVERY_MS)
                keepCurrent()
            }
        }
    }

    private companion object {
        const val SAVE_EVERY_MS = 5_000L
    }
}
