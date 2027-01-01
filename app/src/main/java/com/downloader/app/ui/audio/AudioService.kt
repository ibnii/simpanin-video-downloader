package com.downloader.app.ui.audio

import android.content.Intent
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.downloader.app.DownloaderApp
import com.downloader.app.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the tabs show of the open audio. */
internal data class NowPlaying(val title: String, val platform: String, val artworkUrl: String?, val isPlaying: Boolean)

/**
 * Plays audio while the screen is off or another app is open. When the app is swiped away, [MediaSessionService] stops
 * it by itself unless something is playing.
 */
@OptIn(UnstableApi::class)
class AudioService : MediaSessionService() {
    private var session: MediaSession? = null
    private var toast: Toast? = null
    private val scope = MainScope()
    private lateinit var positions: AudioPositions
    private lateinit var sleep: SleepTimer
    private lateinit var turns: AudioTurns

    /** Every audio download by id, to find a file again after it was moved. */
    private var tracks = emptyMap<String, AudioTrack>()

    private val publisher = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            _nowPlaying.value = player.currentMediaItem?.toTrack()?.let {
                NowPlaying(it.title, it.platform, it.artworkUrl, isPlaying = !Util.shouldShowPlayButton(player))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_music) })
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(SKIP_MS)
            .setSeekForwardIncrementMs(SKIP_MS)
            // By default a phone call of ten minutes ends in an error instead of going on afterwards.
            .setStuckSuppressedDetectionTimeoutMs(Int.MAX_VALUE)
            .build()
        val container = (application as DownloaderApp).container
        positions = AudioPositions(player, scope) { id, position, duration ->
            // Not in the scope of this service, which may end right after this.
            container.scope.launch { container.playback.setPosition(id, position, duration) }
        }
        sleep = SleepTimer(_sleeping, scope, setVolume = { player.volume = it }, pause = player::pause)
        turns = AudioTurns(player, positions, sleep)
        player.addListener(AudioSkipper(player, _unplayable, { it.movedTo(tracks) }, positions::of, sleep::onTrackEnd, ::tell))
        player.addListener(publisher)
        player.addListener(positions)
        player.addListener(turns)
        scope.launch {
            positions.load(container.playback.progress.first().mapValues { it.value.positionMs })
            turns.update()
        }
        scope.launch {
            container.library.records.collect { records ->
                tracks = audioQueue(records).associateBy { it.id }
                player.followMoves(tracks)
            }
        }
        current = this
        session = MediaSession.Builder(this, player)
            // The video player has a session in this process too, and two with the same id crash.
            .setId("audio")
            .setSessionActivity(AudioActivity.sessionIntent(this))
            .setCallback(OwnItemsOnly())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        positions.keepCurrent()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        positions.keepCurrent()
        sleep.set(null)
        scope.cancel()
        current = null
        _nowPlaying.value = null
        session?.run {
            player.release()
            release()
        }
        session = null
        _unplayable.value = emptySet()
        super.onDestroy()
    }

    /** From here and not from the screen, which may not be open when an item is skipped. */
    private fun tell(text: String) {
        toast?.cancel()
        toast = Toast.makeText(this, text, Toast.LENGTH_LONG).also { it.show() }
    }

    /** The system's controls may steer what plays, but only the app itself chooses the files. */
    private inner class OwnItemsOnly : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            if (controller.packageName != packageName) return Futures.immediateFailedFuture(UnsupportedOperationException())
            // The address for the player may get lost on the way through the session.
            return Futures.immediateFuture(mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() })
        }
    }

    companion object {
        private const val SKIP_MS = 10_000L

        /** Only touched on the main thread. The tabs run in the same process, so they need no connection of their own. */
        private var current: AudioService? = null
        private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)

        /** Null while nothing is open. */
        internal val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

        internal fun fraction(): Float {
            val player = current?.session?.player ?: return 0f
            return if (player.duration > 0) (player.currentPosition.toFloat() / player.duration).coerceIn(0f, 1f) else 0f
        }

        internal fun togglePlay() {
            current?.session?.player?.let(Util::handlePlayPauseButtonAction)
        }

        /** Without anything to play, Media3 takes the notification away. */
        internal fun close() {
            current?.run {
                positions.keepCurrent()
                sleep.set(null)
                session?.player?.run {
                    stop()
                    clearMediaItems()
                }
                stopSelf()
            }
        }

        private val _sleeping = MutableStateFlow<Sleep?>(null)

        /** Null while no sleep timer is set. */
        internal val sleeping: StateFlow<Sleep?> = _sleeping.asStateFlow()

        internal fun setSleep(sleep: Sleep?) {
            current?.run {
                this.sleep.set(sleep)
                turns.update()
            }
        }

        private val _unplayable = MutableStateFlow<Set<String>>(emptySet())

        /** Ids of the tracks that could not be played. The screen always runs in the same process. */
        internal val unplayable: StateFlow<Set<String>> = _unplayable.asStateFlow()
    }
}
