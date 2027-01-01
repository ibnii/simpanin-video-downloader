package com.downloader.app.ui.player

import android.os.SystemClock
import android.view.SurfaceView
import android.view.TextureView
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.downloader.app.R
import com.downloader.app.ui.common.SpeedMenu
import com.downloader.app.ui.common.speedLabel
import com.downloader.app.ui.common.formatDuration
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull

/**
 * The moving picture, with [poster] on top until the first frame is there.
 * [inPager] picks the kind of view that can move along with a swipe; the other one is easier on the battery.
 */
@Composable
internal fun VideoPicture(player: Player, playback: Playback, isActive: Boolean, poster: Any?, inPager: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isActive) {
            val size = playback.aspect?.let { Modifier.aspectRatio(it) } ?: Modifier.fillMaxSize()
            if (inPager) {
                AndroidView(
                    factory = { TextureView(it).also(player::setVideoTextureView) },
                    modifier = size,
                    onRelease = player::clearVideoTextureView,
                )
            } else {
                AndroidView(
                    factory = { SurfaceView(it).also(player::setVideoSurfaceView) },
                    modifier = size,
                    onRelease = player::clearVideoSurfaceView,
                )
            }
        }
        if (!isActive || !playback.hasPicture) {
            AsyncImage(poster, contentDescription = null, Modifier.fillMaxSize().background(Color.Black), contentScale = ContentScale.Fit)
        }
    }
}

/** For what stays on the screen in focus mode. */
internal const val FOCUS_ALPHA = 0.6f

/** Whether a picture of this shape gets larger by turning the screen. */
internal fun isWide(aspect: Float?): Boolean = aspect != null && aspect > 1f

/** Right below the picture of a wide video, while the screen is upright. [isDimmed] keeps it in the background of focus mode. */
@Composable
internal fun FullScreenButton(aspect: Float?, isDimmed: Boolean = false, onClick: () -> Unit) {
    if (aspect == null || !isWide(aspect)) return
    val alpha by animateFloatAsState(if (isDimmed) FOCUS_ALPHA else 1f, label = "full screen button")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= maxHeight) return@BoxWithConstraints
        val pictureBottom = (maxHeight + maxWidth / aspect) / 2
        TextButton(
            onClick,
            Modifier.align(Alignment.TopCenter).padding(top = pictureBottom + 8.dp).graphicsLayer { this.alpha = alpha },
            colors = ButtonDefaults.textButtonColors(containerColor = Color(0xFF262626), contentColor = Color.White),
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        ) {
            Icon(painterResource(R.drawable.ic_rotate), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
            Text("Layar penuh", Modifier.padding(start = ButtonDefaults.IconSpacing))
        }
    }
}

@Composable
internal fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

/** Where the back gesture begins. The system does not report its own width for it while the bars are hidden. */
private val BACK_EDGE = 40.dp

internal fun isAtEdge(x: Float, width: Int, edge: Float): Boolean = x < edge || x > width - edge

private sealed interface Press {
    data class Tap(val change: PointerInputChange) : Press
    data class Slide(val change: PointerInputChange) : Press
    data object Other : Press
}

/**
 * Taps, sideways swipes, and holding down for more speed. Swipes up and down are left to whatever is around it.
 * Sideways swipes from the edges are left to the back gesture.
 * [onSlide] gets the part of the width that was swiped so far.
 */
@Composable
internal fun Modifier.playerGestures(
    onTap: (PointerInputChange, IntSize) -> Unit,
    onHold: (Boolean) -> Unit,
    onSlide: (Float) -> Unit,
    onSlideEnd: (isCancelled: Boolean) -> Unit,
): Modifier {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnHold by rememberUpdatedState(onHold)
    val currentOnSlide by rememberUpdatedState(onSlide)
    val currentOnSlideEnd by rememberUpdatedState(onSlideEnd)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            when (val press = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitPress(down) }) {
                is Press.Tap -> currentOnTap(press.change, size)
                is Press.Slide -> {
                    var isCancelled = true
                    try {
                        isCancelled = !followSlide(press.change) { currentOnSlide(it / size.width) }
                    } finally {
                        currentOnSlideEnd(isCancelled)
                    }
                }
                Press.Other -> Unit
                null -> {
                    currentOnHold(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        currentOnHold(false)
                    }
                }
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitPress(down: PointerInputChange): Press {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change == null || change.isConsumed) return Press.Other
        val moved = change.position - down.position
        val slop = viewConfiguration.touchSlop
        when {
            change.changedToUp() -> {
                change.consume()
                return Press.Tap(change)
            }
            abs(moved.x) <= slop && abs(moved.y) <= slop -> Unit
            abs(moved.x) > abs(moved.y) -> {
                if (isAtEdge(down.position.x, size.width, BACK_EDGE.toPx())) return Press.Other
                change.consume()
                return Press.Slide(change)
            }
            else -> return Press.Other
        }
    }
}

/** False if the finger was taken away by the system instead of lifted. */
private suspend fun AwaitPointerEventScope.followSlide(start: PointerInputChange, onMove: (Float) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == start.id }
        if (change == null || change.isConsumed) return false
        if (change.positionChanged()) onMove(change.position.x - start.position.x)
        change.consume()
        if (!change.pressed) return true
    }
}

@Composable
internal fun PlayerTopBar(
    title: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color.White) }
        Text(
            title.orEmpty(),
            Modifier.weight(1f).padding(horizontal = 4.dp),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
internal fun VideoMenu(
    playback: Playback,
    onOpenInOtherApp: () -> Unit,
    onSubtitlesChange: (Boolean) -> Unit,
    sleepTimer: SleepTimer?,
    onSleepTimerChange: (SleepTimer?) -> Unit,
    onOpenGuide: () -> Unit,
    isDrama: Boolean,
    onOpenChange: (Boolean) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    // Takes the place of the menu instead of opening beside it.
    var choosesTimer by remember { mutableStateOf(false) }
    ReportOpen(menuOpen, onOpenChange)
    Box {
        IconButton({
            choosesTimer = false
            menuOpen = true
        }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu video", tint = Color.White) }
        DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
            if (choosesTimer) {
                SleepOptions(sleepTimer, isDrama) {
                    menuOpen = false
                    onSleepTimerChange(it)
                }
                return@DropdownMenu
            }
            if (playback.hasSubtitles) {
                DropdownMenuItem(
                    text = { Text(if (playback.subtitlesOn) "Sembunyikan subtitle" else "Tampilkan subtitle") },
                    onClick = {
                        menuOpen = false
                        onSubtitlesChange(!playback.subtitlesOn)
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Column {
                        Text("Timer tidur")
                        Text(
                            sleepStatus(sleepTimer),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                onClick = { choosesTimer = true },
            )
            // TalkBack has its own gestures, and a page without a video has none.
            if (!playback.failed && !isTouchExplorationOn()) {
                DropdownMenuItem(
                    text = { Text("Cara memakai") },
                    onClick = {
                        menuOpen = false
                        onOpenGuide()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Buka di aplikasi lain") },
                onClick = {
                    menuOpen = false
                    onOpenInOtherApp()
                },
            )
        }
    }
}

/** Counts down while it is shown. */
@Composable
private fun sleepStatus(timer: SleepTimer?): String {
    var now by remember(timer) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(timer) {
        while (timer is SleepTimer.InMinutes) {
            delay(1_000)
            now = SystemClock.elapsedRealtime()
        }
    }
    return timer.status(now)
}

/** A video that is not part of a drama stops at its end anyway. */
@Composable
private fun SleepOptions(timer: SleepTimer?, isDrama: Boolean, onSelect: (SleepTimer?) -> Unit) {
    SleepOption("Mati", isSelected = timer == null) { onSelect(null) }
    SleepTimer.MINUTES.forEach { minutes ->
        SleepOption("$minutes menit", isSelected = (timer as? SleepTimer.InMinutes)?.minutes == minutes) {
            onSelect(SleepTimer.inMinutes(minutes, SystemClock.elapsedRealtime()))
        }
    }
    if (isDrama) SleepOption(AFTER_EPISODE, isSelected = timer == SleepTimer.AfterEpisode) { onSelect(SleepTimer.AfterEpisode) }
}

@Composable
private fun SleepOption(label: String, isSelected: Boolean, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label) },
    onClick = onClick,
    modifier = Modifier.semantics { selected = isSelected },
    trailingIcon = if (isSelected) {
        { Icon(Icons.Default.Check, contentDescription = null) }
    } else {
        null
    },
)

@Composable
internal fun SpeedButton(speed: Float, onOpenChange: (Boolean) -> Unit, onSelect: (Float) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    ReportOpen(isOpen, onOpenChange)
    Box {
        TextButton({ isOpen = true }, Modifier.semantics { contentDescription = "Kecepatan ${speedLabel(speed)}" }) {
            Text(speedLabel(speed), color = Color.White)
        }
        SpeedMenu(isOpen, speed, onSelect, onDismiss = { isOpen = false })
    }
}

/** Also reports a menu as closed when it goes away together with the controls around it. */
@Composable
internal fun ReportOpen(isOpen: Boolean, onOpenChange: (Boolean) -> Unit) {
    val report by rememberUpdatedState(onOpenChange)
    DisposableEffect(isOpen) {
        report(isOpen)
        onDispose { report(false) }
    }
}

/**
 * Takes the controls away after a while, counted again from every change of [uses]. They stay for TalkBack, which
 * would lose the button it is reading.
 */
@Composable
internal fun HideControls(isAllowed: Boolean, isPlaying: Boolean, uses: Int, onHide: () -> Unit) {
    val accessibility = LocalAccessibilityManager.current
    val isExploring = isTouchExplorationOn()
    LaunchedEffect(isAllowed, isExploring, isPlaying, uses) {
        if (!isAllowed || isExploring) return@LaunchedEffect
        delay(accessibility?.calculateRecommendedTimeoutMillis(CONTROLS_MS, containsControls = true) ?: CONTROLS_MS)
        onHide()
    }
}

@Composable
internal fun isTouchExplorationOn(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var isOn by remember(manager) { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { isOn = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return isOn
}

/** The picture follows the finger through [onDrag]. The back gesture is kept away, because the line begins near the edge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeLine(playTime: State<PlayTime>, onDrag: (Long) -> Unit, onDragEnd: () -> Unit, modifier: Modifier = Modifier) {
    val slider = remember { SliderState() }
    var isDragging by remember { mutableStateOf(false) }
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    // The slider says nothing if it goes away under the finger.
    DisposableEffect(Unit) { onDispose { if (isDragging) currentOnDragEnd() } }
    // The time is not read while composing, because it changes several times a second.
    val isKnown by remember(playTime) { derivedStateOf { playTime.value.durationMs > 0 } }
    LaunchedEffect(playTime) {
        snapshotFlow { playTime.value.fraction.takeIf { !isDragging } }.filterNotNull().collect { slider.value = it }
    }
    Slider(
        state = slider,
        onValueChange = {
            isDragging = true
            slider.value = it
            onDrag((it * playTime.value.durationMs).toLong())
        },
        onValueChangeFinished = {
            isDragging = false
            onDragEnd()
        },
        enabled = isKnown,
        modifier = Modifier.systemGestureExclusion().then(modifier).semantics {
            val duration = playTime.value.durationMs
            contentDescription = "Posisi video"
            stateDescription = "${time((slider.value * duration).toLong())} dari ${time(duration)}"
        },
        // Its height is also what can be touched.
        thumb = { Box(Modifier.size(width = 20.dp, height = 48.dp), Alignment.Center) { Box(Modifier.size(12.dp).background(Color.White, CircleShape)) } },
        track = {
            Box(
                Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f))
                    .drawBehind { drawRect(Color.White, size = Size(size.width * slider.value, size.height)) },
            )
        },
    )
}

internal fun time(ms: Long) = formatDuration((ms / 1_000).toInt())

@Composable
internal fun FastBadge(speed: Float, modifier: Modifier = Modifier) = Text(
    "Kecepatan ${speedLabel(speed)}",
    modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
    color = Color.White,
    style = MaterialTheme.typography.labelLarge,
)

@Composable
internal fun PlayerNotice(title: String, body: String?, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier.padding(horizontal = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (body != null) {
            Text(body, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        action()
    }
}

@Composable
internal fun CannotPlay(failure: PlayFailure, onRetry: () -> Unit, onOpenInOtherApp: () -> Unit, modifier: Modifier = Modifier) = PlayerNotice(
    title = when (failure) {
        PlayFailure.FILE -> "File videonya tidak bisa dibuka"
        PlayFailure.DAMAGED -> "File videonya rusak"
        PlayFailure.FORMAT -> "Video ini tidak bisa diputar di sini"
    },
    body = when (failure) {
        PlayFailure.FILE -> "Periksa apakah file atau kartu SD-nya masih ada, lalu coba lagi."
        PlayFailure.DAMAGED -> "Mungkin filenya tidak lengkap. Coba unduh ulang videonya."
        PlayFailure.FORMAT -> "Formatnya mungkin tidak didukung HP ini, atau filenya rusak. Coba aplikasi pemutar lain."
    },
    modifier = modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (failure == PlayFailure.FILE) {
            Button(onRetry) { Text("Coba lagi") }
            TextButton(onOpenInOtherApp) { Text("Buka di aplikasi lain") }
        } else {
            Button(onOpenInOtherApp) { Text("Buka di aplikasi lain") }
            TextButton(onRetry) { Text("Coba lagi") }
        }
    }
}

@Composable
internal fun SlideLabel(playTime: State<PlayTime>, modifier: Modifier = Modifier) {
    val text by remember(playTime) { derivedStateOf { playTime.value.let { it.slide?.label(it.durationMs) } } }
    Text(
        text ?: return,
        modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
    )
}
