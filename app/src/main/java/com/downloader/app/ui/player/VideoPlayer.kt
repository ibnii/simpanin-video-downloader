package com.downloader.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.downloader.app.R
import com.downloader.app.core.SubtitleStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

internal class VideoActions(
    val togglePlay: () -> Unit,
    val seek: (Long) -> Unit,
    val skip: (Int) -> Unit,
    val setSpeed: (Float) -> Unit,
    val hold: (Boolean) -> Unit,
    val slide: (Float) -> Unit,
    val endSlide: (isCancelled: Boolean) -> Unit,
    val turn: (landscape: Boolean) -> Unit,
    val back: () -> Unit,
    val openInOtherApp: () -> Unit,
    val setSubtitlesOn: (Boolean) -> Unit,
)

@Composable
internal fun VideoPlayer(
    title: String,
    poster: Any?,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onOpenInOtherApp: () -> Unit,
    onTurn: (landscape: Boolean) -> Unit,
) {
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    // Passed on unread, so only what shows the time follows it.
    val playTime = viewModel.playTime.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        VideoActions(
            togglePlay = viewModel::togglePlay,
            seek = viewModel::seekTo,
            skip = viewModel::skip,
            setSpeed = viewModel::setSpeed,
            hold = viewModel::setFast,
            slide = viewModel::slide,
            endSlide = viewModel::endSlide,
            turn = onTurn,
            back = onBack,
            openInOtherApp = onOpenInOtherApp,
            setSubtitlesOn = viewModel::setSubtitlesOn,
        )
    }
    val subtitleStyle by viewModel.subtitleStyle.collectAsStateWithLifecycle()
    VideoContent(title, poster, playback, playTime, subtitleStyle, viewModel.player, actions)
}

/**
 * Upright, a tap anywhere pauses and shows the controls. In landscape it only shows or hides them, and the button in the
 * middle pauses. Double taps skip.
 */
@Composable
internal fun VideoContent(
    title: String,
    poster: Any?,
    playback: Playback,
    playTime: State<PlayTime>,
    subtitleStyle: SubtitleStyle?,
    player: Player,
    actions: VideoActions,
) {
    var controls by remember { mutableStateOf(true) }
    // Counts touches on the controls, so they stay while in use.
    var uses by remember { mutableStateOf(0) }
    var landscape by rememberSaveable { mutableStateOf(false) }
    val taps = rememberDoubleTaps()
    val buttonReach = with(LocalDensity.current) { PLAY_BUTTON_REACH.toPx() }
    val accessibility = LocalAccessibilityManager.current
    val isPlaying = playback.wantsToPlay && !playback.ended && !playback.failed

    LaunchedEffect(landscape) {
        actions.turn(landscape)
        controls = true
    }
    BackHandler(landscape) { landscape = false }
    LaunchedEffect(playback.ended) { if (playback.ended) controls = true }
    val isSliding = playback.isSliding
    val hides = controls && hidesControls(isPlaying, playback, landscape) && !isSliding
    LaunchedEffect(hides, isPlaying, landscape) {
        // Not a key of the effect: dragging the time line counts many uses, and each would compose the whole player again.
        if (hides) snapshotFlow { uses }.collectLatest {
            delay(accessibility?.calculateRecommendedTimeoutMillis(CONTROLS_MS, containsControls = true) ?: CONTROLS_MS)
            controls = false
        }
    }
    KeepScreenOn(isPlaying)

    fun onSingleTap() {
        actions.togglePlay()
        controls = true
        uses++
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(
                    onTap = { tap, size ->
                        val (x, y) = tap.position
                        if (!landscape && isOnPlayButton(x, y, size.width, size.height, buttonReach)) {
                            taps.cancelSingle()
                            onSingleTap()
                        } else {
                            taps.tap(
                                sideOf(x, size.width), tap.position, tap.uptimeMillis,
                                onSingle = { if (landscape) controls = !controls else onSingleTap() },
                                onSkip = actions.skip,
                            )
                        }
                    },
                    onHold = actions.hold,
                    onSlide = actions.slide,
                    onSlideEnd = actions.endSlide,
                )
                .semantics {
                    contentDescription = "Video $title"
                    onClick(if (isPlaying) "Jeda" else "Putar") { onSingleTap(); true }
                    customActions = listOf(
                        CustomAccessibilityAction(if (controls) "Sembunyikan kontrol" else "Tampilkan kontrol") { controls = !controls; true },
                    ) + skipActions(actions.skip)
                },
        ) {
            VideoPicture(player, playback, isActive = playback.recordId != null, poster, inPager = false)
        }
        val subtitle = playback.subtitle
        if (subtitle != null && subtitleStyle != null) {
            SubtitleText(subtitle, subtitleStyle, playback.aspect)
        }
        if (!landscape && !playback.failed) FullScreenButton(playback.aspect) { landscape = true }
        SkipOverlay(taps)
        if (playback.failed) CannotPlay(actions.openInOtherApp, Modifier.align(Alignment.Center))
        val isFullScreen = landscape && !playback.failed
        LandscapeControls(
            visible = controls && isFullScreen,
            title = title,
            playback = playback,
            playTime = playTime,
            isPlaying = isPlaying,
            showPlay = !taps.isShown && !isSliding,
            onTogglePlay = actions.togglePlay,
            onSeek = actions.seek,
            onBack = { landscape = false },
            onUse = { uses++ },
            menu = { VideoMenu(playback, actions.openInOtherApp, actions.setSubtitlesOn, onOpen = { uses++ }) },
            speed = { SpeedMenu(playback.speed, onOpen = { uses++ }) { actions.setSpeed(it); uses++ } },
        )
        AnimatedVisibility((controls || playback.failed) && !isFullScreen, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Controls(
                title = title,
                playback = playback,
                playTime = playTime,
                isPlaying = isPlaying,
                // The labels of a swipe or a series of taps take the place of the middle button.
                showPlay = !taps.isShown && !isSliding && !playback.failed,
                actions = actions,
                onBack = { if (landscape) landscape = false else actions.back() },
                onTurn = { landscape = !landscape },
                onUse = { uses++ },
            )
        }
        if (isSliding) SlideLabel(playTime, Modifier.align(Alignment.Center))
        if (playback.isFast) FastBadge(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 12.dp))
    }
}

@Composable
private fun Controls(
    title: String,
    playback: Playback,
    playTime: State<PlayTime>,
    isPlaying: Boolean,
    showPlay: Boolean,
    actions: VideoActions,
    onBack: () -> Unit,
    onTurn: () -> Unit,
    onUse: () -> Unit,
) {
    val draggedTo = remember { mutableStateOf<Long?>(null) }
    Box(Modifier.fillMaxSize()) {
        PlayerTopBar(
            title,
            playback,
            onBack,
            actions.openInOtherApp,
            actions.setSubtitlesOn,
            Modifier.background(Color.Black.copy(alpha = 0.55f)).windowInsetsPadding(WindowInsets.safeDrawing),
        )
        if (showPlay) {
            val label = if (playback.ended) "Putar ulang" else if (isPlaying) "Jeda" else "Putar"
            IconButton(
                { actions.togglePlay(); onUse() },
                Modifier.align(Alignment.Center).size(64.dp).semantics { contentDescription = label },
            ) {
                PlayButtonFace(isPlaying, isEnded = playback.ended)
            }
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Times(playTime, draggedTo)
            TimeLine(playTime, actions.seek, Modifier.weight(1f).padding(horizontal = 12.dp), onDrag = {
                draggedTo.value = it
                onUse()
            })
            SpeedMenu(playback.speed, onOpen = onUse) { actions.setSpeed(it); onUse() }
            IconButton({ onTurn(); onUse() }) {
                Icon(painterResource(R.drawable.ic_rotate), contentDescription = "Putar layar", tint = Color.White)
            }
        }
    }
}

@Composable
private fun Times(playTime: State<PlayTime>, draggedTo: State<Long?>) {
    val text by remember(playTime, draggedTo) {
        derivedStateOf { playTime.value.let { "${time(draggedTo.value ?: it.positionMs)} / ${time(it.durationMs)}" } }
    }
    Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun SpeedMenu(speed: Float, onOpen: () -> Unit, onSelect: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true; onOpen() }, Modifier.semantics { contentDescription = "Kecepatan ${speedLabel(speed)}" }) {
            Text(speedLabel(speed), color = Color.White)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            SPEEDS.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            if (option == 1f) "Normal" else speedLabel(option),
                            color = if (option == speed) MaterialTheme.colorScheme.primary else Color.Unspecified,
                        )
                    },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

/** In landscape the controls leave a paused picture alone too. At the end they stay, to offer playing it again. */
internal fun hidesControls(isPlaying: Boolean, playback: Playback, landscape: Boolean): Boolean =
    isPlaying || landscape && !playback.ended && !playback.failed

private fun speedLabel(speed: Float) = "${speed.toString().removeSuffix(".0").replace('.', ',')}x"

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
internal const val CONTROLS_MS = 3_000L
