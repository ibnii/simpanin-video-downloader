package com.downloader.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.layout.onSizeChanged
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class VideoActions(
    val togglePlay: () -> Unit,
    val seek: (Long) -> Unit,
    val skip: (Int) -> Unit,
    val setSpeed: (Float) -> Unit,
    val hold: (Boolean) -> Unit,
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
    val actions = remember(viewModel) {
        VideoActions(
            togglePlay = viewModel::togglePlay,
            seek = viewModel::seekTo,
            skip = viewModel::skip,
            setSpeed = viewModel::setSpeed,
            hold = viewModel::setFast,
            turn = onTurn,
            back = onBack,
            openInOtherApp = onOpenInOtherApp,
            setSubtitlesOn = viewModel::setSubtitlesOn,
        )
    }
    val subtitleStyle by viewModel.subtitleStyle.collectAsStateWithLifecycle()
    VideoContent(title, poster, playback, subtitleStyle, viewModel.player, actions)
}

/** Double taps on the left or right half skip, and a single tap shows the controls. */
@Composable
internal fun VideoContent(
    title: String,
    poster: Any?,
    playback: Playback,
    subtitleStyle: SubtitleStyle?,
    player: Player,
    actions: VideoActions,
) {
    var controls by remember { mutableStateOf(true) }
    var controlsHeight by remember { mutableStateOf(0) }
    // Counts touches on the controls, so they stay while in use.
    var uses by remember { mutableStateOf(0) }
    var skipped by remember { mutableStateOf<TapResult.Skip?>(null) }
    // Null follows the shape of the video.
    var chosenLandscape by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val landscape = chosenLandscape ?: playback.aspect?.let { it > 1f }
    val taps = remember { SkipTaps() }
    val scope = rememberCoroutineScope()
    val pending = remember { arrayOfNulls<Job>(2) }
    val accessibility = LocalAccessibilityManager.current
    val isPlaying = playback.wantsToPlay && !playback.ended && !playback.failed

    LaunchedEffect(landscape) { landscape?.let(actions.turn) }
    LaunchedEffect(playback.ended) { if (playback.ended) controls = true }
    LaunchedEffect(controls, isPlaying, uses) {
        if (controls && isPlaying) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(CONTROLS_MS, containsControls = true) ?: CONTROLS_MS)
            controls = false
        }
    }
    KeepScreenOn(isPlaying)

    fun onTap(side: Side, timeMs: Long) {
        pending[0]?.cancel()
        when (val result = taps.tap(side, timeMs)) {
            TapResult.Wait -> pending[0] = scope.launch {
                delay(SkipTaps.DOUBLE_TAP_MS)
                controls = !controls
            }
            is TapResult.Skip -> {
                actions.skip(side.sign * SkipTaps.STEP_SECONDS)
                skipped = result
                pending[1]?.cancel()
                pending[1] = scope.launch {
                    delay(SkipTaps.SERIES_MS)
                    skipped = null
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(
                    onTap = { tap, size ->
                        onTap(if (tap.position.x < size.width / 2) Side.BACK else Side.FORWARD, tap.uptimeMillis)
                    },
                    onHold = actions.hold,
                )
                .semantics {
                    contentDescription = "Video $title"
                    onClick(if (controls) "Sembunyikan kontrol" else "Tampilkan kontrol") { controls = !controls; true }
                    customActions = Side.entries.map { side ->
                        CustomAccessibilityAction(if (side == Side.BACK) "Mundur 5 detik" else "Maju 5 detik") {
                            actions.skip(side.sign * SkipTaps.STEP_SECONDS)
                            true
                        }
                    }
                },
        ) {
            VideoPicture(player, playback, isActive = playback.recordId != null, poster, inPager = false)
        }
        val subtitle = playback.subtitle
        if (subtitle != null && subtitleStyle != null) {
            SubtitleText(subtitle, subtitleStyle, controlsHeight = if (controls) controlsHeight else 0)
        }
        skipped?.let { SkipLabel(it) }
        if (playback.failed) CannotPlay(actions.openInOtherApp, Modifier.align(Alignment.Center))
        AnimatedVisibility(controls || playback.failed, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Controls(
                title = title,
                playback = playback,
                isPlaying = isPlaying,
                // The labels of a series of taps take the place of the middle button.
                showPlay = skipped == null && !playback.failed,
                actions = actions,
                onTurn = { chosenLandscape = !(landscape ?: false) },
                onUse = { uses++ },
                onBottomHeight = { controlsHeight = it },
            )
        }
        if (playback.isFast) FastBadge(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 12.dp))
    }
}

@Composable
private fun BoxScope.SkipLabel(skip: TapResult.Skip) {
    Box(
        Modifier
            .align(if (skip.side == Side.BACK) Alignment.CenterStart else Alignment.CenterEnd)
            .fillMaxHeight()
            .fillMaxWidth(0.4f)
            .background(Color.White.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "${if (skip.side == Side.BACK) "-" else "+"}${skip.totalSeconds} detik",
            Modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun Controls(
    title: String,
    playback: Playback,
    isPlaying: Boolean,
    showPlay: Boolean,
    actions: VideoActions,
    onTurn: () -> Unit,
    onUse: () -> Unit,
    onBottomHeight: (Int) -> Unit,
) {
    var draggedTo by remember { mutableStateOf<Long?>(null) }
    Box(Modifier.fillMaxSize()) {
        PlayerTopBar(
            title,
            playback,
            actions.back,
            actions.openInOtherApp,
            actions.setSubtitlesOn,
            Modifier.background(Color.Black.copy(alpha = 0.55f)).windowInsetsPadding(WindowInsets.safeDrawing),
        )
        if (showPlay) {
            IconButton(
                { actions.togglePlay(); onUse() },
                Modifier.align(Alignment.Center).size(72.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
            ) {
                val modifier = Modifier.size(44.dp)
                when {
                    playback.ended -> Icon(Icons.Default.Refresh, contentDescription = "Putar ulang", modifier, tint = Color.White)
                    isPlaying -> Icon(painterResource(R.drawable.ic_pause), contentDescription = "Jeda", modifier, tint = Color.White)
                    else -> Icon(Icons.Default.PlayArrow, contentDescription = "Putar", modifier, tint = Color.White)
                }
            }
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { onBottomHeight(it.height) }
                .background(Color.Black.copy(alpha = 0.55f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${time(draggedTo ?: playback.positionMs)} / ${time(playback.durationMs)}",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
            )
            TimeLine(playback, actions.seek, Modifier.weight(1f).padding(horizontal = 12.dp), onDrag = {
                draggedTo = it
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

private fun speedLabel(speed: Float) = "${speed.toString().removeSuffix(".0").replace('.', ',')}x"

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private const val CONTROLS_MS = 3_000L
