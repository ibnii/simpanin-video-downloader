package com.downloader.app.ui.audio

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.downloader.app.AppContainer
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

sealed interface AudioScreen {
    data object Loading : AudioScreen

    /** There is nothing to show, for the reason in [message] if the user does not know it. */
    data class Closed(val message: String?) : AudioScreen
    data class Ready(
        val queue: List<AudioTrack>,
        val index: Int,
        /** What the user asked for, also while the audio is still loading. */
        val isPlaying: Boolean,
        val hasNext: Boolean,
        /** What plays after this one by itself, or null if that is nothing else. */
        val upNext: AudioTrack? = null,
        /** One of [Player.REPEAT_MODE_OFF], [Player.REPEAT_MODE_ALL] and [Player.REPEAT_MODE_ONE]. */
        val repeatMode: Int = Player.REPEAT_MODE_OFF,
        val isShuffled: Boolean = false,
        val speed: Float = 1f,
    ) : AudioScreen {
        val track: AudioTrack get() = queue[index]
    }
}

/** Apart from [AudioScreen.Ready], because it changes several times a second. */
data class AudioTime(val positionMs: Long = 0, val durationMs: Long = 0)

/** Steers the player of [AudioService], which goes on without it. */
@OptIn(UnstableApi::class)
class AudioViewModel(
    context: Context,
    private val container: AppContainer,
    /** The tapped download, or null to show what is already playing. */
    uri: String?,
    private val saved: SavedStateHandle = SavedStateHandle(),
    val unplayable: StateFlow<Set<String>> = AudioService.unplayable,
    connect: suspend (onLost: () -> Unit) -> Player? = { onLost -> connectToService(context.applicationContext, onLost) },
) : ViewModel(), Player.Listener {
    private val _screen = MutableStateFlow<AudioScreen>(AudioScreen.Loading)
    val screen: StateFlow<AudioScreen> = _screen.asStateFlow()

    private val _time = MutableStateFlow(AudioTime())
    val time: StateFlow<AudioTime> = _time.asStateFlow()

    private var player: Player? = null
    private val connected = viewModelScope.async { connect(::onLost).also { player = it } }
    private var opening: Job? = null
    private var queue: List<AudioTrack> = emptyList()

    init {
        // After Android stopped the app, the tap that opened this screen must not start the music again.
        if (uri != null && saved.get<Boolean>(SAVED_OPENED) != true) open(uri) else restore()
        viewModelScope.launch {
            // Nobody looks at the time while the screen is off.
            _time.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { isShown ->
                while (isShown) {
                    updateTime()
                    delay(TICK_MS)
                }
            }
        }
    }

    /** Plays the download at [uri]. One that is already playing goes on where it is. */
    fun open(uri: String) = connectThen { player -> load(player, uri, plays = true) }

    private fun restore() = connectThen { player ->
        val last = saved.get<String>(SAVED_URI)
        when {
            player.mediaItemCount > 0 -> follow(player)
            last != null -> load(player, last, plays = false)
            else -> close(null)
        }
    }

    private fun connectThen(action: suspend (Player) -> Unit) {
        opening?.cancel()
        opening = viewModelScope.launch {
            val player = connected.await()
            if (player == null) close("Pemutar audio tidak bisa dibuka") else action(player)
        }
    }

    private suspend fun load(player: Player, uri: String, plays: Boolean) {
        val records = container.library.current()
        val record = records.firstOrNull { it.media?.uri == uri }
        val tracks = audioQueue(records)
        val index = tracks.indexOfFirst { it.uri == uri }
        if (record == null || index < 0 || container.library.isGone(record)) return close("File sudah tidak ada di HP ini")
        val items = tracks.map(AudioTrack::toMediaItem)
        val position = container.playback.position(record.id)
        val current = player.currentMediaItem?.toTrack()
        if (current?.id != tracks[index].id) {
            player.setMediaItems(items, index, position)
        } else if (current.uri != uri) {
            // Moved to another folder while it was open.
            player.setMediaItems(items, index, player.currentPosition)
        } else if (player.tracks() != tracks) {
            // Only what is around the current item, which would start over otherwise.
            val at = player.currentMediaItemIndex
            player.removeMediaItems(at + 1, player.mediaItemCount)
            player.removeMediaItems(0, at)
            player.addMediaItems(items.drop(index + 1))
            player.addMediaItems(0, items.take(index))
        }
        if (plays) Util.handlePlayButtonAction(player) else player.prepare()
        saved[SAVED_OPENED] = true
        follow(player)
    }

    /** From here on the screen shows what the player does. Not earlier, or it would show the previous track first. */
    private fun follow(player: Player) {
        player.removeListener(this)
        player.addListener(this)
        queue = player.tracks()
        publish(player)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_TIMELINE_CHANGED)) queue = player.tracks()
        publish(player)
    }

    private fun publish(player: Player) {
        if (_screen.value is AudioScreen.Closed) return
        val index = player.currentMediaItemIndex
        val track = queue.getOrNull(index) ?: return
        saved[SAVED_URI] = track.uri
        _screen.value = AudioScreen.Ready(
            queue = queue,
            index = index,
            isPlaying = !Util.shouldShowPlayButton(player),
            hasNext = player.hasNextMediaItem(),
            upNext = player.nextMediaItemIndex.takeIf { it != index && player.repeatMode != Player.REPEAT_MODE_ONE }?.let { queue.getOrNull(it) },
            repeatMode = player.repeatMode,
            isShuffled = player.shuffleModeEnabled,
            speed = player.playbackParameters.speed,
        )
        updateTime()
    }

    private fun updateTime() {
        val player = player ?: return
        _time.value = AudioTime(player.currentPosition.coerceAtLeast(0), player.duration.coerceAtLeast(0))
    }

    private fun close(message: String?) {
        _screen.value = AudioScreen.Closed(message)
    }

    private fun onLost() {
        player = null
        close(null)
    }

    private inline fun steer(action: Player.() -> Unit) {
        player?.action()
        updateTime()
    }

    fun togglePlay() = steer { Util.handlePlayPauseButtonAction(this) }

    fun seekTo(positionMs: Long) = steer { seekTo(positionMs) }

    /** As far as the session is set up for, which is also what the system's controls do. */
    fun skip(forward: Boolean) = steer { if (forward) seekForward() else seekBack() }

    fun previous() = steer {
        seekToPrevious()
        recover()
    }

    /** Unlike [previous], never just starts the current track over. */
    fun previousTrack() = steer {
        seekToPreviousMediaItem()
        recover()
    }

    fun next() = steer {
        seekToNext()
        recover()
    }

    /** The open one goes on where it is. A jump would start it over and forget where it was. */
    fun jumpTo(index: Int) = steer {
        if (index != currentMediaItemIndex) seekToDefaultPosition(index)
        Util.handlePlayButtonAction(this)
    }

    /** After an error the player waits to be prepared again. */
    private fun Player.recover() {
        if (playbackState == Player.STATE_IDLE) prepare()
    }

    fun setShuffled(isShuffled: Boolean) = steer { shuffleModeEnabled = isShuffled }

    fun changeRepeat() = steer { repeatMode = nextRepeatMode(repeatMode) }

    fun setSpeed(speed: Float) = steer { setPlaybackSpeed(speed) }

    /** The open track where its file is now. The player goes on with the old address after the file was moved. */
    suspend fun trackToShare(): AudioTrack? {
        val track = (_screen.value as? AudioScreen.Ready)?.track ?: return null
        return audioQueue(container.library.current()).firstOrNull { it.id == track.id } ?: track
    }

    /** Pauses here, because the other app plays the same file. */
    suspend fun trackForOtherApp(): AudioTrack? {
        player?.pause()
        return trackToShare()
    }

    override fun onCleared() {
        player?.run {
            removeListener(this@AudioViewModel)
            release()
        }
        player = null
    }

    private companion object {
        const val TICK_MS = 250L
        const val SAVED_OPENED = "opened"
        const val SAVED_URI = "uri"
    }
}

private fun Player.tracks(): List<AudioTrack> = List(mediaItemCount) { getMediaItemAt(it).toTrack() }

internal fun nextRepeatMode(mode: Int): Int = when (mode) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}

/** Null if the service refuses or fails to start. Releasing the result lets go of the service without stopping it. */
private suspend fun connectToService(context: Context, onLost: () -> Unit): Player? {
    val listener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) = onLost()
    }
    val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, AudioService::class.java)))
        .setListener(listener)
        .buildAsync()
    return try {
        suspendCancellableCoroutine { continuation ->
            future.addListener(
                {
                    if (!future.isCancelled) {
                        continuation.resume(
                            try {
                                future.get()
                            } catch (e: ExecutionException) {
                                Log.w("AudioViewModel", "Could not connect to the player", e)
                                null
                            },
                        )
                    }
                },
                context.mainExecutor,
            )
        }
    } catch (e: CancellationException) {
        MediaController.releaseFuture(future)
        throw e
    }
}
