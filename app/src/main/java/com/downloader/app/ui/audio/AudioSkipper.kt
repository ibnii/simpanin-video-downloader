package com.downloader.app.ui.audio

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Goes on with the next item when one cannot be played. Never goes on to an item that already failed, so a queue of
 * broken files comes to an end even while it repeats.
 */
internal class AudioSkipper(
    private val player: Player,
    /** Ids of the items that failed and did not play since. */
    private val unplayable: MutableStateFlow<Set<String>>,
    /** The item with the address its file has now, or null if that did not change. */
    private val moved: (MediaItem) -> MediaItem? = { null },
    /** Where an item continues. Going to its start first could make that be remembered instead. */
    private val resumeAt: (MediaItem) -> Long = { 0 },
    /** Asked once when an item ends by an error. True if nothing may play after it. */
    private val stopsHere: () -> Boolean = { false },
    private val tell: (String) -> Unit,
) : Player.Listener {
    override fun onPlayerError(error: PlaybackException) {
        val item = player.currentMediaItem ?: return
        val index = player.currentMediaItemIndex
        moved(item)?.let {
            val position = player.currentPosition
            player.replaceMediaItem(index, it)
            player.seekTo(index, position)
            player.prepare()
            return
        }
        val isItsOwn = following(index) < 0 || !isFromNextItem(player.currentPosition, player.duration)
        if (isItsOwn) unplayable.update { it + item.mediaId }

        val next = nextPlayable(index, player.mediaItemCount, ::following) {
            player.getMediaItemAt(it).mediaId in unplayable.value
        }
        // Before the next item is loaded, or it would be heard.
        if (stopsHere() || next == null) player.pause()
        if (next != null) {
            player.seekTo(next, resumeAt(player.getMediaItemAt(next)))
            player.prepare()
        }
        if (isItsOwn) {
            val title = item.mediaMetadata.title
            tell(
                if (next != null) {
                    "\"$title\" tidak bisa diputar, jadi dilewati"
                } else {
                    "File rusak atau hilang: \"$title\""
                },
            )
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (!events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION) || !player.isPlaying) return
        val id = player.currentMediaItem?.mediaId ?: return
        unplayable.update { it - id }
    }

    /** Repeating one item would only bring back the broken one. */
    private fun following(index: Int): Int {
        val repeat = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
        return player.currentTimeline.getNextWindowIndex(index, repeat, player.shuffleModeEnabled)
    }
}
