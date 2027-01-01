package com.downloader.app.ui.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.downloader.app.AppContainer
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.Episode
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.WaitReason
import com.downloader.app.core.WatchProgress
import com.downloader.app.core.hasEpisodes
import com.downloader.app.ui.common.message
import com.downloader.app.ui.common.SPEEDS
import com.downloader.app.ui.downloads.canRetry
import com.downloader.app.ui.downloads.extractEpisodeNumber
import com.downloader.app.ui.episodes.wantsSubtitles
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface VideoSource {
    /** A file from the user's own downloads. */
    data class Download(val uri: String) : VideoSource

    /** A file another app, such as a file manager, asked to play. */
    data class Outside(val uri: String, val mimeType: String) : VideoSource
}

sealed interface PlayerScreen {
    data object Loading : PlayerScreen
    data object Missing : PlayerScreen
    data class Video(val title: String, val uri: String) : PlayerScreen
    data class Drama(
        val platform: Platform,
        val title: String,
        val pages: List<DramaPage>,
        val startKey: String,
    ) : PlayerScreen
}

/** Why a video does not play: its file cannot be read, its content is broken, or this phone cannot play its format. */
enum class PlayFailure { FILE, DAMAGED, FORMAT }

data class Playback(
    /** The download that is loaded, [OUTSIDE_ID] for a file from another app, or null on a page without a video. */
    val recordId: Long? = null,
    /** What the user asked for, also while the video is still loading. False while a phone call holds the video. */
    val wantsToPlay: Boolean = false,
    /** False until the first picture is on the screen. */
    val hasPicture: Boolean = false,
    val ended: Boolean = false,
    /** The sleep timer ended together with this episode, so the next one does not open by itself. */
    val staysHere: Boolean = false,
    val failure: PlayFailure? = null,
    /** Width over height. */
    val aspect: Float? = null,
    val speed: Float = 1f,
    /** While a finger holds the picture. It then plays at [fastSpeed]. */
    val isFast: Boolean = false,
    /** While a finger slides through the video. */
    val isSliding: Boolean = false,
    /** While a finger drags the timeline. */
    val isDragging: Boolean = false,
    /** What is being said right now. */
    val subtitle: String? = null,
    /** Whether this video has subtitles that can be shown. */
    val hasSubtitles: Boolean = false,
    val subtitlesOn: Boolean = true,
) {
    val failed: Boolean get() = failure != null

    /** More than the speed that was chosen, unless that is the highest already. */
    val fastSpeed: Float get() = if (speed < 2f) 2f else SPEEDS.last()

    /** The state for another video, or for a page without one. What the user chose for all videos stays. */
    fun forNext(recordId: Long? = null) =
        Playback(recordId, wantsToPlay = recordId != null, speed = speed, subtitlesOn = subtitlesOn)
}

/** Where the loaded video is. Apart from [Playback], because it changes several times a second. */
data class PlayTime(
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** Only while [Playback.isSliding]. */
    val slide: Slide? = null,
) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** What is known about the missing episodes of the open drama. */
data class SeriesInfo(
    val isBusy: Boolean = false,
    val lastEpisode: Int? = null,
    /** The episode the user just asked for, until its download shows up in the pages. */
    val requested: Int? = null,
)

/** What the player has loaded. */
data class Clip(val id: Long, val uri: String, val mimeType: String, val episode: DramaEpisode? = null)

data class DramaEpisode(val platform: Platform, val folder: String, val number: Int)

/** Room never hands out a negative id. */
const val OUTSIDE_ID = -1L

@OptIn(UnstableApi::class)
class PlayerViewModel(
    context: Context,
    private val container: AppContainer,
    source: VideoSource,
    measure: suspend (uri: String) -> Float? = { readLoudness(context.applicationContext, it.toUri()) },
    /** Outlives the process, unlike the positions of downloads in the settings it is forgotten when the player closes. */
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel(), Player.Listener {
    private val appContext = context.applicationContext
    private val volume = BoostProcessor()

    val player: ExoPlayer = ExoPlayer.Builder(appContext, BoostRenderersFactory(appContext, volume))
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        // By default a phone call of ten minutes ends in an error instead of going on afterwards.
        .setStuckSuppressedDetectionTimeoutMs(Int.MAX_VALUE)
        .build()

    /** What the buttons of earphones control. Their play means the same as a tap, also after an error. */
    private val remote = object : ForwardingPlayer(player) {
        override fun play() {
            if (isStarted) resume()
        }

        override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) play() else pause()

        // Called before play, which prepares the video itself where needed.
        override fun prepare() = Unit

        // A stopped player would not go on with the next tap.
        override fun stop() = pause()
    }

    /** Only while the player is on the screen, so that no button ever plays in the background. */
    private var session: MediaSession? = null

    private val _screen = MutableStateFlow<PlayerScreen>(PlayerScreen.Loading)
    val screen: StateFlow<PlayerScreen> = _screen.asStateFlow()

    private val _playback = MutableStateFlow(Playback())
    val playback: StateFlow<Playback> = _playback.asStateFlow()

    private val _playTime = MutableStateFlow(PlayTime())
    val playTime: StateFlow<PlayTime> = _playTime.asStateFlow()

    private val _series = MutableStateFlow(SeriesInfo())
    val series: StateFlow<SeriesInfo> = _series.asStateFlow()

    /** Null until the saved settings are read, so the subtitles never jump. */
    val subtitleStyle: StateFlow<SubtitleStyle?> = container.settings.settings.map { it.subtitleStyle }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Why queued episodes are not downloading yet. */
    val networkWait: StateFlow<WaitReason> = container.networkWait

    private val _sleepTimer = MutableStateFlow<SleepTimer?>(null)
    val sleepTimer: StateFlow<SleepTimer?> = _sleepTimer.asStateFlow()

    private val _guide = MutableStateFlow(GuideState.UNKNOWN)
    val guide: StateFlow<GuideState> = _guide.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val _keyPresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Keys of a keyboard or remote control, which bring up the controls. */
    val keyPresses: SharedFlow<Unit> = _keyPresses.asSharedFlow()

    private var current: Clip? = null
    private var loading: Job? = null
    private var resolved: ResolvedMedia.Series? = null

    /** The queue does not filter duplicates, so looking up what is missing and adding it happen as one step. */
    private val adding = Mutex()

    /** Runs until the open episode has been open long enough to download ahead of it. */
    private var settling: Job? = null
    private var resumeOnStart = false

    /** Whether the video was playing when the guide opened. */
    private var resumeAfterGuide = false
    private var isStarted = false
    private var hadHeadset = false

    /** The video whose decoder error was already answered with another try. */
    private var decoderRetried: Clip? = null

    // Saving takes a moment, so a video that is opened again right away reads its position from here.
    private val positions = mutableMapOf<Long, Long>()
    private val watched = mutableSetOf<DramaEpisode>()

    private val loudness = LoudnessKeeper(
        viewModelScope,
        measure,
        load = container.playback::loudness,
        save = { id, lufs -> container.scope.launch { container.playback.setLoudness(id, lufs) } },
    )

    init {
        player.addListener(this)
        player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon().setPreferredTextLanguage(SUBTITLE_LANGUAGE).build()
        viewModelScope.launch { container.playback.subtitlesOn.collect(::showSubtitles) }
        viewModelScope.launch {
            val answer = if (container.playback.guideSeen.first()) GuideState.SEEN else GuideState.NEW
            _guide.compareAndSet(GuideState.UNKNOWN, answer)
        }
        viewModelScope.launch {
            when (source) {
                is VideoSource.Download -> open(source.uri)
                is VideoSource.Outside -> open(source)
            }
        }
        viewModelScope.launch { followPosition() }
    }

    private suspend fun open(file: VideoSource.Outside) {
        _screen.value = PlayerScreen.Video(fileName(file.uri), file.uri)
        play(Clip(OUTSIDE_ID, file.uri, file.mimeType))
    }

    private suspend fun fileName(uri: String): String = withContext(Dispatchers.IO) {
        try {
            appContext.contentResolver.query(uri.toUri(), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (_: Exception) {
            // The other app decides what it answers; the video may still play without a name.
            null
        } ?: "Video"
    }

    private suspend fun open(uri: String) {
        // Also those without a file: it may come back from the trash, and then continues where it was.
        val records = container.downloads.getAll()
        container.scope.launch { container.playback.keepOnly(records.mapTo(mutableSetOf()) { it.id }) }
        val record = records.firstOrNull { it.media?.uri == uri } ?: return showMissing()
        val folder = record.spec.folder?.trim()?.takeIf { it.isNotEmpty() && record.spec.platform.hasEpisodes }
        if (folder == null) {
            if (container.library.isGone(record)) return showMissing()
            _screen.value = PlayerScreen.Video(record.spec.title, uri)
            play(record)
            return
        }
        // The place the player returns to after Android stopped the app counts only the pages of files that exist.
        container.library.check(records.filter { it.spec.platform == record.spec.platform && it.spec.folder?.trim() == folder })
        // The opened file may be an older copy of an episode that was downloaded twice.
        val number = extractEpisodeNumber(record.spec)
        var startKey: String? = null
        container.library.records
            .map { buildDramaPages(it, record.spec.platform, folder) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .collect { pages ->
                // Only the first pages decide where to start. An open drama keeps its own place.
                val key = startKey ?: pageToOpen(pages, record.id, number)?.key
                startKey = key
                if (pages.isEmpty() || key == null) {
                    showMissing()
                } else {
                    _screen.value = PlayerScreen.Drama(record.spec.platform, folder, pages, key)
                    // The next episode may just have been downloaded.
                    measureNeighbours()
                }
            }
    }

    private fun showMissing() {
        settling?.cancel()
        unload()
        _screen.value = PlayerScreen.Missing
    }

    private fun unload() {
        leave()
        player.stop()
        player.clearMediaItems()
        _playTime.value = PlayTime()
        _playback.update { it.forNext() }
    }

    /** Called when a page of a drama comes to rest. */
    fun show(key: String) {
        val drama = _screen.value as? PlayerScreen.Drama ?: return
        settling?.cancel()
        when (val page = drama.pages.firstOrNull { it.key == key }) {
            is DramaPage.Watch -> {
                page.number?.let {
                    rememberEpisode(drama, it)
                    settling = viewModelScope.launch {
                        // An episode opened by accident or swiped past should not download anything.
                        delay(AHEAD_DELAY_MS)
                        // Runs on its own, so moving on only cancels the wait and never a half-finished download request.
                        downloadAhead(drama, it)
                    }
                }
                if (page.record.id != current?.id) play(page.record)
            }
            is DramaPage.Gap -> {
                rememberEpisode(drama, page.first)
                unload()
                if (page.last == null) checkEnd(drama)
            }
            null -> Unit
        }
    }

    private fun play(record: DownloadRecord) {
        clipOf(record)?.let(::play)
    }

    private fun clipOf(record: DownloadRecord): Clip? {
        val media = record.media ?: return null
        val folder = record.spec.folder?.trim()?.takeIf { it.isNotEmpty() }
        val number = extractEpisodeNumber(record.spec)
        val episode = if (folder != null && number != null) DramaEpisode(record.spec.platform, folder, number) else null
        return Clip(record.id, media.uri, media.mimeType, episode)
    }

    /** Only the first video can still be paused from before Android stopped the app. */
    private fun play(clip: Clip, plays: Boolean = saved.remove<Boolean>(SAVED_PAUSED) != true) {
        leave()
        current = clip
        // Otherwise the previous video would report its own position for this one.
        player.stop()
        player.clearMediaItems()
        // First, so the new video is never shown at the time of the previous one.
        _playTime.value = PlayTime()
        _playback.update { it.forNext(clip.id).copy(wantsToPlay = plays) }
        // Already before loading, so that a pause in the meantime counts. Audio focus is only requested by prepare().
        if (isStarted) player.playWhenReady = plays else resumeOnStart = plays
        loading = viewModelScope.launch {
            volume.setBoost(0f)
            // Ends with this job when the video is left, so only the open video ever sets the volume.
            val boosting = launch { volume.setBoost(boostDb(loudness.of(clip))) }
            // Before loading, because the player prepares the first second of sound right away.
            // Rather a short wait than sound that swells at the start, but never a long one.
            withTimeoutOrNull(MEASURE_WAIT_MS) { boosting.join() }
            val start = if (clip.id == OUTSIDE_ID) {
                saved[SAVED_POSITION] ?: 0L
            } else {
                positions[clip.id] ?: container.playback.position(clip.id)
            }
            player.trackSelectionParameters =
                player.trackSelectionParameters.buildUpon().setSelectTextByDefault(clip.id != OUTSIDE_ID).build()
            player.setMediaItem(MediaItem.fromUri(clip.uri), start)
            player.prepare()
        }
    }

    /** Ahead of a swipe, which then does not have to wait for it. */
    private fun measureNeighbours() {
        val drama = _screen.value as? PlayerScreen.Drama ?: return
        val clip = current ?: return
        // Until its first picture, the open video needs the phone for itself.
        if (!isStarted || !_playback.value.hasPicture) return
        loudness.measureAhead(neighbours(drama.pages, clip.id).mapNotNull(::clipOf))
    }

    private fun leave() {
        interruptGuide()
        loading?.cancel()
        player.isScrubbingModeEnabled = false
        savePosition()
        current = null
    }

    private fun rememberEpisode(drama: PlayerScreen.Drama, number: Int) {
        container.scope.launch { container.playback.setLastEpisode(drama.platform, drama.title, number) }
    }

    private fun savePosition() {
        val clip = current ?: return
        val id = clip.id
        // Positions are kept per download.
        if (id == OUTSIDE_ID) return
        val duration = player.duration
        // Not loaded yet, so the player does not know where it is.
        if (duration == C.TIME_UNSET || _playback.value.recordId != id || player.currentMediaItem == null) return
        // A swipe may only look at the ending.
        val isLooking = _playback.value.isSliding || _playback.value.isDragging
        if (!isLooking && WatchProgress(player.currentPosition, duration).isNearEnd) rememberWatched(clip)
        val position = if (player.playbackState == Player.STATE_ENDED) 0 else positionToKeep(player.currentPosition, duration)
        if (positions.put(id, position) == position) return
        container.scope.launch { container.playback.setPosition(id, position, duration) }
    }

    private fun rememberWatched(clip: Clip) {
        val episode = clip.episode ?: return
        if (!watched.add(episode)) return
        container.scope.launch { container.playback.addWatched(episode.platform, episode.folder, episode.number) }
    }

    private suspend fun followPosition() {
        var ticks = 0
        while (true) {
            sleepWhenDue()
            if (player.isPlaying) {
                updatePosition()
                if (++ticks % SAVE_EVERY_TICKS == 0) savePosition()
            }
            delay(TICK_MS)
        }
    }

    private fun updatePosition() = _playTime.update {
        it.copy(positionMs = player.currentPosition, durationMs = player.duration.coerceAtLeast(0))
    }

    fun togglePlay() {
        val isPlaying = _playback.value.wantsToPlay && !_playback.value.failed && player.playbackState != Player.STATE_ENDED
        if (isPlaying) player.pause() else resume()
    }

    private fun resume() {
        if (current == null) return
        // A key or the button of an earphone answers the guide as well.
        resumeAfterGuide = false
        closeGuide()
        saved.remove<Boolean>(SAVED_PAUSED)
        if (_playback.value.failed) return retry()
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        // During a phone call this asks for the audio focus again.
        player.play()
    }

    /** Tries a video that failed again, from where it was. */
    fun retry() {
        if (current == null) return
        _playback.update { it.copy(failure = null) }
        // Without a picture the player is still prepared, and would only go on with the sound.
        player.stop()
        player.prepare()
        player.play()
    }

    fun setSleepTimer(timer: SleepTimer?) {
        _sleepTimer.value = timer
    }

    private fun sleepWhenDue() {
        val timer = _sleepTimer.value as? SleepTimer.InMinutes ?: return
        if (!timer.isDue(SystemClock.elapsedRealtime())) return
        _sleepTimer.value = null
        resumeOnStart = false
        resumeAfterGuide = false
        player.pause()
        // Here it is the next episode that would begin by itself, or this one after a restart of the app.
        if (current == null || !isStarted || player.playbackState == Player.STATE_ENDED) saved[SAVED_PAUSED] = true
    }

    /** Holds the video until the guide is closed. */
    fun openGuide() {
        if (current == null || _playback.value.failed || _guide.value == GuideState.OPEN) return
        _guide.value = GuideState.OPEN
        resumeAfterGuide = player.playWhenReady || resumeOnStart
        resumeOnStart = false
        player.pause()
    }

    fun closeGuide() {
        if (_guide.value != GuideState.OPEN) return
        _guide.value = GuideState.SEEN
        container.scope.launch { container.playback.setGuideSeen() }
        if (resumeAfterGuide) {
            if (isStarted) player.play() else resumeOnStart = true
        }
        resumeAfterGuide = false
    }

    /** Without a video there is nothing to explain. The guide comes back with the next one. */
    private fun interruptGuide() {
        if (_guide.compareAndSet(GuideState.OPEN, GuideState.NEW)) resumeAfterGuide = false
    }

    private fun fail(failure: PlayFailure) {
        interruptGuide()
        _playback.update { it.copy(failure = failure) }
    }

    fun onKey() {
        _keyPresses.tryEmit(Unit)
    }

    fun seekTo(positionMs: Long) {
        val duration = player.duration
        if (duration == C.TIME_UNSET) return
        player.seekTo(positionMs.coerceIn(0, duration))
        updatePosition()
    }

    fun skip(seconds: Int) = seekTo(player.currentPosition + seconds * 1_000L)

    /** Moves the picture along with the finger. [fraction] counts from where the swipe began. */
    fun slide(fraction: Float) {
        val duration = player.duration
        if (duration == C.TIME_UNSET || _playback.value.failed) return
        val from = _playTime.value.slide?.fromMs ?: player.currentPosition
        val target = slideTarget(from, fraction, duration)
        // Holds the video without pausing it, so it goes on by itself afterwards if it was playing.
        player.isScrubbingModeEnabled = true
        _playTime.update { it.copy(slide = Slide(from, target)) }
        _playback.update { it.copy(isSliding = true) }
        seekTo(target)
    }

    /** A swipe that the system took over, such as the back gesture, leaves the video where it was. */
    fun endSlide(isCancelled: Boolean) {
        val slide = _playTime.value.slide ?: return
        if (isCancelled) seekTo(slide.fromMs)
        player.isScrubbingModeEnabled = false
        _playback.update { it.copy(isSliding = false) }
        _playTime.update { it.copy(slide = null) }
    }

    /** Moves the picture along with a finger on the timeline. */
    fun drag(positionMs: Long) {
        val duration = player.duration
        if (duration == C.TIME_UNSET || _playback.value.failed) return
        player.isScrubbingModeEnabled = true
        _playback.update { it.copy(isDragging = true) }
        seekTo(positionMs.coerceAtMost(duration - END_GAP_MS))
    }

    fun endDrag() {
        if (!_playback.value.isDragging) return
        player.isScrubbingModeEnabled = false
        _playback.update { it.copy(isDragging = false) }
    }

    fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        _playback.update { it.copy(speed = speed) }
    }

    fun setFast(fast: Boolean) {
        if (fast && !player.isPlaying) return
        player.setPlaybackSpeed(_playback.value.run { if (fast) fastSpeed else speed })
        _playback.update { it.copy(isFast = fast) }
    }

    /** Remembered for every video. */
    fun setSubtitlesOn(on: Boolean) {
        showSubtitles(on)
        container.scope.launch { container.playback.setSubtitlesOn(on) }
    }

    private fun showSubtitles(on: Boolean) {
        player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !on).build()
        _playback.update { it.copy(subtitlesOn = on, subtitle = if (on) it.subtitle else null) }
    }

    fun onStart() {
        // First, because the timer may have ended while the app was left.
        sleepWhenDue()
        isStarted = true
        // The open video is still here, so the note for a restart of the app would pause the next one instead.
        if (current != null) saved.remove<Boolean>(SAVED_PAUSED)
        // Two players can be open at once, and two sessions of one app may not share an id.
        session = MediaSession.Builder(appContext, remote).setId(UUID.randomUUID().toString()).build()
        // Without the headset that was there before, the sound would suddenly come from the speaker.
        val isUnplugged = hadHeadset && !hasHeadset()
        if (resumeOnStart && !isUnplugged && !_playback.value.failed) player.play() else updateWantsToPlay()
        resumeOnStart = false
        measureNeighbours()
    }

    fun onStop() {
        isStarted = false
        session?.release()
        session = null
        hadHeadset = hasHeadset()
        loudness.stopAhead(current)
        resumeOnStart = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        player.pause()
        savePosition()
        // A video held by the guide was not paused by the user.
        saved[SAVED_PAUSED] = current != null && !resumeOnStart && !resumeAfterGuide
        // While still loading, the position saved before remains the right one.
        if (current?.id == OUTSIDE_ID && player.currentMediaItem != null) {
            saved[SAVED_POSITION] = if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition
        }
    }

    private fun hasHeadset() = appContext.getSystemService(AudioManager::class.java)
        .getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADSETS }

    /** Pauses here, because the other app plays the same video. */
    fun clipForOtherApp(): Clip? {
        player.pause()
        return current
    }

    /** Downloads the first episode of [gap]. */
    fun download(gap: DramaPage.Gap) {
        val drama = _screen.value as? PlayerScreen.Drama ?: return
        if (_series.value.isBusy) return
        _series.update { it.copy(requested = gap.first) }
        withSeries(reportErrors = true, prepare = {
            val record = gap.record
            if (record != null && record.canRetry()) {
                container.manager.retry(listOf(record.id))
                awaitDownload(gap.first)
                false
            } else {
                true
            }
        }) { series ->
            val episode = series.episodes.firstOrNull { it.number == gap.first }
            when {
                episode == null && gap.first > series.lastEpisode() -> Unit // The page now says that the drama is over.
                episode == null -> _messages.send(DownloadError.NOT_FOUND.message())
                !episode.isDownloadable -> _messages.send(DownloadError.EPISODE_LOCKED.message())
                else -> {
                    add(drama, series) { downloads -> listOf(episode).filter { downloads[it.number]?.isComing != true } }
                    awaitDownload(gap.first)
                }
            }
        }
    }

    /** Fetches the next episodes in the background, as chosen in Pengaturan, once few are left after [number]. */
    private fun downloadAhead(drama: PlayerScreen.Drama, number: Int) {
        viewModelScope.launch {
            try {
                val count = container.settings.settings.first().episodesAhead
                if (count == 0 || episodesReady(downloadsOf(drama), number) >= count) return@launch
                val series = resolved ?: loadSeries().also { resolved = it }
                _series.update { it.copy(lastEpisode = series.lastEpisode()) }
                add(drama, series) { downloads -> episodesToAdd(downloads, series.episodes, number, count) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nobody asked for this right now, so it stays quiet. The next episode tries again.
            }
        }
    }

    private suspend fun downloadsOf(drama: PlayerScreen.Drama): Map<Int, DownloadRecord> {
        val records = container.library.current()
        return withContext(Dispatchers.Default) { newestByEpisode(records, drama.platform, drama.title) }
    }

    /** Downloads the episodes that [choose] picks from what is known about the drama's downloads by number. */
    private suspend fun add(
        drama: PlayerScreen.Drama,
        series: ResolvedMedia.Series,
        choose: (Map<Int, DownloadRecord>) -> List<Episode>,
    ) = adding.withLock {
        val downloads = downloadsOf(drama)
        val (again, new) = choose(downloads).partition { downloads[it.number]?.canRetry() == true }
        if (again.isNotEmpty()) container.manager.retry(again.map { downloads.getValue(it.number).id })
        val settings = container.settings.settings.first()
        val toGallery = drama.platform in settings.galleryPlatforms
        val withSubtitles = wantsSubtitles(series, settings.subtitlesWithDub)
        // Keeps the episodes in this drama even if its title changed since.
        val titled = series.copy(title = drama.title)
        container.manager.enqueue(DownloadSpecs.series(titled, new, toGallery, withSubtitles))
    }

    /** Otherwise the page would offer the download again for a moment. */
    private suspend fun awaitDownload(number: Int) {
        withTimeoutOrNull(DOWNLOAD_SHOWN_WAIT_MS) {
            _screen.first { screen ->
                (screen as? PlayerScreen.Drama)?.pages.orEmpty().any {
                    it is DramaPage.Watch && it.number == number ||
                        it is DramaPage.Gap && it.first == number && waitStage(it.record, isRequested = false) != null
                }
            }
        }
    }

    fun cancelDownload(id: Long) {
        container.scope.launch { container.manager.cancel(listOf(id)) }
    }

    /** Finds out whether the drama is over. Without internet the page just keeps offering the next episode. */
    private fun checkEnd(drama: PlayerScreen.Drama) {
        if (resolved == null && !_series.value.isBusy && drama.pages.isNotEmpty()) withSeries(reportErrors = false) {}
    }

    private fun withSeries(
        reportErrors: Boolean,
        prepare: suspend () -> Boolean = { true },
        use: suspend (ResolvedMedia.Series) -> Unit,
    ) {
        viewModelScope.launch {
            _series.update { it.copy(isBusy = true) }
            try {
                if (!prepare()) return@launch
                val series = resolved ?: loadSeries().also { resolved = it }
                _series.update { it.copy(lastEpisode = series.lastEpisode()) }
                use(series)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                if (reportErrors) _messages.send(e.error.message())
            } catch (_: Exception) {
                if (reportErrors) _messages.send(DownloadError.UNKNOWN.message())
            } finally {
                _series.update { it.copy(isBusy = false, requested = null) }
            }
        }
    }

    private suspend fun loadSeries(): ResolvedMedia.Series {
        val drama = _screen.value as? PlayerScreen.Drama
        val source = drama?.pages?.filterIsInstance<DramaPage.Watch>()?.maxByOrNull { it.record.createdAt }?.record?.spec
            ?: throw DownloadException(DownloadError.NOT_FOUND, "No episode to start from")
        return container.resolve(ParsedLink(source.sourceUrl, source.platform)) as? ResolvedMedia.Series
            ?: throw DownloadException(DownloadError.NOT_FOUND, "Not a drama: ${source.sourceUrl}")
    }

    private fun ResolvedMedia.Series.lastEpisode() = episodes.maxOf { it.number }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        updateWantsToPlay()
        if (!playWhenReady) savePosition()
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) = updateWantsToPlay()

    private fun updateWantsToPlay() {
        // Scrubbing also suppresses playback, but there the user still wants it to go on.
        val isHeld = player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
        _playback.update { it.copy(wantsToPlay = current != null && player.playWhenReady && !isHeld) }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        val ended = playbackState == Player.STATE_ENDED && player.currentMediaItem != null
        if (playbackState == Player.STATE_READY || ended) updatePosition()
        val staysHere = ended && _sleepTimer.value == SleepTimer.AfterEpisode
        if (staysHere) _sleepTimer.value = null
        _playback.update { it.copy(ended = ended, staysHere = staysHere) }
        if (ended) savePosition()
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width == 0 || videoSize.height == 0) return
        val aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        _playback.update { it.copy(aspect = aspect) }
    }

    override fun onCues(cueGroup: CueGroup) =
        _playback.update { it.copy(subtitle = subtitleText(cueGroup.cues.map { cue -> cue.text })) }

    override fun onTracksChanged(tracks: Tracks) {
        val hasSubtitles = tracks.groups.any { group ->
            group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { index ->
                group.isTrackSupported(index) && isOfferedSubtitle(group.getTrackFormat(index), isChosen = current?.id != OUTSIDE_ID)
            }
        }
        _playback.update { it.copy(hasSubtitles = hasSubtitles) }
        // The player also tries formats beyond what the decoder promises, so only the others are hopeless.
        if (tracks.containsType(C.TRACK_TYPE_VIDEO) && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO, true)) {
            // It would play the sound alone.
            player.pause()
            fail(PlayFailure.FORMAT)
        }
    }

    override fun onRenderedFirstFrame() {
        _playback.update { it.copy(hasPicture = true) }
        measureNeighbours()
    }

    override fun onPlayerError(error: PlaybackException) {
        val clip = current ?: return
        // Often only because another app held the decoder for a moment.
        if (error.errorCode in DECODER_ERRORS && decoderRetried !== clip) {
            decoderRetried = clip
            player.prepare()
            return
        }
        viewModelScope.launch {
            val record = if (clip.id == OUTSIDE_ID) null else container.downloads.get(clip.id)
            val media = record?.media
            val isGone = clip.id != OUTSIDE_ID && (record == null || container.library.isGone(record))
            // The user may have moved on during the check, even to the same video again.
            if (current !== clip) return@launch
            when {
                // Moved to another folder while it was open.
                !isGone && media != null && media.uri != clip.uri -> play(clip.copy(uri = media.uri, mimeType = media.mimeType), _playback.value.wantsToPlay)
                !isGone -> fail(playFailure(error.errorCode))
                _screen.value is PlayerScreen.Video -> showMissing()
                else -> Unit // The page of a drama now offers the download again.
            }
        }
    }

    override fun onCleared() {
        savePosition()
        session?.release()
        player.release()
    }

    private companion object {
        const val TICK_MS = 200L
        const val SAVE_EVERY_TICKS = 25
        const val MEASURE_WAIT_MS = 1_500L
        const val DOWNLOAD_SHOWN_WAIT_MS = 2_000L
        const val AHEAD_DELAY_MS = 10_000L
        const val SAVED_POSITION = "position"
        const val SAVED_PAUSED = "paused"
        val DECODER_ERRORS =
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED

        /** The outputs whose loss Android announces with ACTION_AUDIO_BECOMING_NOISY, which needs sound to be playing. */
        val HEADSETS = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )
    }
}

/** A file that no extractor recognizes counts as an unsupported container, not as a malformed one. */
internal fun playFailure(errorCode: Int): PlayFailure = when (errorCode) {
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> PlayFailure.DAMAGED
    in PlaybackException.ERROR_CODE_IO_UNSPECIFIED..<PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> PlayFailure.FILE
    else -> PlayFailure.FORMAT
}
