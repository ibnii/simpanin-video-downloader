package com.downloader.app.ui.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * What happens between two items. Normally the player goes on without a gap. It only stops there when [sleep] wants
 * that, or when the next item continues somewhere in the middle: its start would be heard for a moment otherwise.
 */
@OptIn(UnstableApi::class)
internal class AudioTurns(
    private val player: ExoPlayer,
    private val positions: AudioPositions,
    private val sleep: SleepTimer,
) : Player.Listener {
    fun update() {
        val next = following()
        val resumesNext = next != C.INDEX_UNSET && resumeAt(next) > 0
        player.pauseAtEndOfMediaItems = sleep.stopsAfterTrack || resumesNext
    }

    override fun onEvents(player: Player, events: Player.Events) = update()

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady || reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) return
        val stops = sleep.onTrackEnd()
        // Also when it stops, so that Play does not first finish the item that has already ended.
        val next = following()
        if (next != C.INDEX_UNSET) player.seekTo(next, resumeAt(next))
        if (!stops && next != C.INDEX_UNSET) player.play()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) sleep.onTrackEnd()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) sleep.onPlay()
    }

    /** [Player.getNextMediaItemIndex] is for the button, which leaves an item that repeats. */
    private fun following(): Int =
        if (player.repeatMode == Player.REPEAT_MODE_ONE) player.currentMediaItemIndex else player.nextMediaItemIndex

    /** An item that follows itself starts over. */
    private fun resumeAt(index: Int): Long =
        if (index == player.currentMediaItemIndex) 0 else positions.of(player.getMediaItemAt(index))
}
