package com.downloader.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.downloader.app.R
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.WaitReason
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.common.message
import com.downloader.app.ui.downloads.canRetry
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

internal class DramaActions(
    val show: (String) -> Unit,
    val togglePlay: () -> Unit,
    val drag: (Long) -> Unit,
    val endDrag: () -> Unit,
    val skip: (Int) -> Unit,
    val setSpeed: (Float) -> Unit,
    val hold: (Boolean) -> Unit,
    val slide: (Float) -> Unit,
    val endSlide: (isCancelled: Boolean) -> Unit,
    val download: (DramaPage.Gap) -> Unit,
    val cancelDownload: (Long) -> Unit,
    val retry: () -> Unit,
    val back: () -> Unit,
    val openInOtherApp: () -> Unit,
    val setSubtitlesOn: (Boolean) -> Unit,
    val setSleepTimer: (SleepTimer?) -> Unit,
    val openGuide: () -> Unit,
    val closeGuide: () -> Unit,
    val turn: (landscape: Boolean) -> Unit,
)

@Composable
internal fun DramaPlayer(
    drama: PlayerScreen.Drama,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onOpenInOtherApp: () -> Unit,
    onTurn: (landscape: Boolean) -> Unit,
) {
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    // Passed on unread, so only what shows the time follows it.
    val playTime = viewModel.playTime.collectAsStateWithLifecycle()
    val series by viewModel.series.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        DramaActions(
            show = viewModel::show,
            togglePlay = viewModel::togglePlay,
            drag = viewModel::drag,
            endDrag = viewModel::endDrag,
            skip = viewModel::skip,
            setSpeed = viewModel::setSpeed,
            hold = viewModel::setFast,
            slide = viewModel::slide,
            endSlide = viewModel::endSlide,
            download = viewModel::download,
            cancelDownload = viewModel::cancelDownload,
            retry = viewModel::retry,
            back = onBack,
            openInOtherApp = onOpenInOtherApp,
            setSubtitlesOn = viewModel::setSubtitlesOn,
            setSleepTimer = viewModel::setSleepTimer,
            openGuide = viewModel::openGuide,
            closeGuide = viewModel::closeGuide,
            turn = onTurn,
        )
    }
    val subtitleStyle by viewModel.subtitleStyle.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val guide by viewModel.guide.collectAsStateWithLifecycle()
    val network by viewModel.networkWait.collectAsStateWithLifecycle()
    DramaContent(
        drama, playback, playTime, subtitleStyle, sleepTimer, guide, series, network, viewModel.player, actions, viewModel.keyPresses,
    )
}

/** One episode per screen. Swiping up or down changes the episode, and so does reaching the end. */
@Composable
internal fun DramaContent(
    drama: PlayerScreen.Drama,
    playback: Playback,
    playTime: State<PlayTime>,
    subtitleStyle: SubtitleStyle?,
    sleepTimer: SleepTimer?,
    guide: GuideState,
    series: SeriesInfo,
    network: WaitReason,
    player: Player,
    actions: DramaActions,
    keyPresses: Flow<Unit> = emptyFlow(),
) {
    val pages = drama.pages
    val pager = rememberPagerState(pages.indexOfFirst { it.key == drama.startKey }.coerceAtLeast(0)) { pages.size }
    val scope = rememberCoroutineScope()
    var listOpen by remember { mutableStateOf(false) }
    // Focus mode: only the picture. Stays on from one episode to the next.
    var isFocused by rememberSaveable { mutableStateOf(false) }
    var wantsLandscape by rememberSaveable { mutableStateOf(false) }
    val landscape = staysLandscape(wantsLandscape, playback.aspect)

    val shown = remember { arrayOf(pages) }
    SideEffect {
        val previous = shown[0]
        if (previous !== pages) {
            shown[0] = pages
            // Files deleted outside the app join neighbouring pages, so the same index may be a later episode by now.
            val index = previous.getOrNull(pager.currentPage)?.let { indexInstead(pages, it) }
            if (index != null && index != pager.currentPage) pager.requestScrollToPage(index)
        }
    }
    val taps = rememberDoubleTaps()
    // Only for landscape, where they come and go with a tap.
    var controls by remember { mutableStateOf(true) }
    var uses by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    val isPlaying = playback.wantsToPlay && !playback.ended && !playback.failed
    val isSliding = playback.isSliding
    LaunchedEffect(landscape) {
        actions.turn(landscape)
        controls = true
        uses++
    }
    val isLastPage = pager.currentPage >= pages.lastIndex
    // Before another episode the picture stays alone, as the user left it.
    LaunchedEffect(playback.ended) { if (playback.ended && (isLastPage || playback.staysHere)) controls = true }
    val inUse = isSliding || playback.isDragging || menuOpen || listOpen
    HideControls(landscape && controls && !inUse && hidesControls(isPlaying, playback, landscape = true), isPlaying, uses) { controls = false }
    LaunchedEffect(keyPresses) {
        keyPresses.collect {
            controls = true
            uses++
        }
    }
    BackHandler(landscape) { wantsLandscape = false }
    // An upright episode ends it for good, also for the wide one after it.
    LaunchedEffect(playback.aspect) { if (playback.aspect?.let(::isWide) == false) wantsLandscape = false }
    LaunchedEffect(pager) {
        // Asks the layout for the key: a download that finishes moves the pages, and the index alone may lag behind.
        snapshotFlow {
            if (pager.isScrollInProgress) null
            else pager.layoutInfo.visiblePagesInfo.firstOrNull { it.index == pager.currentPage }?.key as? String
        }.filterNotNull().distinctUntilChanged().collect(actions.show)
    }
    val currentPages by rememberUpdatedState(pages)
    LaunchedEffect(playback.recordId, playback.ended) {
        if (!playback.ended || playback.staysHere) return@LaunchedEffect
        // Again after every swipe that ends on the same page: a finger on the screen stops the move to the next one.
        snapshotFlow { pager.isScrollInProgress }.filter { !it }.collect {
            val index = pager.currentPage
            val isHere = (currentPages.getOrNull(index) as? DramaPage.Watch)?.record?.id == playback.recordId
            if (isHere && index < currentPages.lastIndex) launch { pager.animateScrollToPage(index + 1) }
        }
    }
    val isDownloading = (pages.getOrNull(pager.currentPage) as? DramaPage.Gap)?.record?.status == DownloadStatus.RUNNING
    KeepScreenOn(isDownloading || playback.recordId != null && isPlaying)
    val watchable = remember(pages) { pages.filterIsInstance<DramaPage.Watch>().map { it.record }.sortedByDescending { it.createdAt } }
    val frame = watchable.firstOrNull()?.media?.uri
    val poster = watchable.firstNotNullOfOrNull { it.spec.thumbnailUrl } ?: frame

    val menu: @Composable () -> Unit = {
        VideoMenu(
            playback, actions.openInOtherApp, actions.setSubtitlesOn, sleepTimer, actions.setSleepTimer, actions.openGuide,
            isDrama = true,
            onOpenChange = { menuOpen = it },
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            pager,
            Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            // By default a slow swipe has to cross half the screen, or the episode springs back.
            flingBehavior = PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.2f),
            key = { pages[it].key },
        ) { index ->
            when (val page = pages[index]) {
                is DramaPage.Watch -> WatchPage(
                    drama.title, page,
                    playback.takeIf { it.recordId == page.record.id },
                    if (playback.recordId == page.record.id) playTime else NOT_PLAYING,
                    subtitleStyle, player, actions, taps,
                    isFocused = isFocused,
                    landscape = landscape,
                    controlsShown = if (landscape) controls else !isFocused,
                    isLast = index == pages.lastIndex,
                    onToggleFocus = { if (landscape) controls = !controls else isFocused = !isFocused },
                    onOpenList = { listOpen = true },
                    onFullScreen = { wantsLandscape = true }.takeIf { !landscape },
                )
                is DramaPage.Gap -> {
                    // The neighbours of the open page are kept ready outside the screen.
                    val isVisible by remember(pager, index) {
                        derivedStateOf { abs(index - pager.currentPage - pager.currentPageOffsetFraction) < 1f }
                    }
                    GapPage(
                        page, series, network, actions,
                        poster = poster,
                        frame = frame,
                        previous = (pages.getOrNull(index - 1) as? DramaPage.Watch)?.number,
                        isVisible = isVisible,
                    )
                }
            }
        }
        // Pages without a picture have nothing to focus on, so the controls stay.
        val hasPicture = pages.getOrNull(pager.currentPage) is DramaPage.Watch && !playback.failed
        val isFullScreen = landscape && hasPicture
        AnimatedVisibility(!isFullScreen && (!isFocused || !hasPicture), enter = fadeIn(), exit = fadeOut()) {
            PlayerTopBar(
                title = null,
                onBack = { if (landscape) wantsLandscape = false else actions.back() },
                modifier = Modifier
                    .textShade { height -> shadeStops(height, top = height - TOP_FADE.toPx(), bottom = 0f, TOP_FADE.toPx(), middle = 0f) }
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = TOP_FADE),
            ) {
                if (landscape) {
                    IconButton({ wantsLandscape = false }) {
                        Icon(painterResource(R.drawable.ic_rotate), contentDescription = "Putar layar", tint = Color.White)
                    }
                }
                if (hasPicture) {
                    SpeedButton(playback.speed, onOpenChange = {}, actions.setSpeed)
                    Spacer(Modifier.size(FOCUS_BUTTON))
                }
                if (pages.getOrNull(pager.currentPage) is DramaPage.Watch) {
                    menu()
                } else {
                    TextButton({ listOpen = true }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Daftar episode") }
                }
            }
        }
        if (hasPicture && !landscape) {
            // On its own, because it is the only way out of focus mode. Sits in the gap that the bar leaves for it.
            FocusButton(
                isFocused,
                onClick = { isFocused = !isFocused },
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 4.dp, end = 4.dp + FOCUS_BUTTON),
            )
        }
        val page = pages.getOrNull(pager.currentPage) as? DramaPage.Watch
        LandscapeControls(
            visible = controls && isFullScreen,
            title = drama.title,
            playback = playback,
            playTime = playTime,
            isPlaying = isPlaying,
            showPlay = !taps.isShown && !isSliding && !playback.isDragging,
            onTogglePlay = actions.togglePlay,
            onDrag = actions.drag,
            onDragEnd = actions.endDrag,
            onBack = { wantsLandscape = false },
            onUse = { uses++ },
            menu = menu,
            episode = page?.label,
            onOpenEpisodes = { listOpen = true },
            speed = { SpeedButton(playback.speed, onOpenChange = { menuOpen = it }, actions.setSpeed) },
        )
        if (playback.isFast) FastBadge(playback.fastSpeed, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 12.dp))
        GestureGuide(
            guide,
            canShow = hasPicture && playback.recordId != null,
            isDrama = true,
            landscape = landscape,
            fastSpeed = playback.fastSpeed,
            onOpen = actions.openGuide,
            onClose = actions.closeGuide,
        )
    }

    if (listOpen) {
        EpisodeList(drama, pages.getOrNull(pager.currentPage)?.key, onDismiss = { listOpen = false }) { index ->
            scope.launch { pager.scrollToPage(index) }
        }
    }
}

private val FOCUS_BUTTON = 48.dp

/** The shade behind the white text and buttons ends within this space, which has no text. */
private val TOP_FADE = 24.dp
private val BOTTOM_FADE = 48.dp

/** For the pages beside the one that plays. */
private val NOT_PLAYING: State<PlayTime> = mutableStateOf(PlayTime())

@Composable
private fun FocusButton(isFocused: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier.size(FOCUS_BUTTON)) {
        // In focus mode there is no shade behind it.
        Box(
            Modifier.size(36.dp).background(if (isFocused) Color.Black.copy(alpha = 0.6f) else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (isFocused) R.drawable.ic_controls_show else R.drawable.ic_controls_hide),
                contentDescription = if (isFocused) "Tampilkan kontrol" else "Sembunyikan kontrol",
                tint = Color.White.copy(alpha = if (isFocused) FOCUS_ALPHA else 1f),
            )
        }
    }
}

private val DramaPage.Watch.label get() = number?.let { "Episode $it" } ?: record.spec.title

/** [playback] is null while another page is playing. In landscape the controls are not part of the page. */
@Composable
private fun WatchPage(
    title: String,
    page: DramaPage.Watch,
    playback: Playback?,
    playTime: State<PlayTime>,
    subtitleStyle: SubtitleStyle?,
    player: Player,
    actions: DramaActions,
    taps: DoubleTaps,
    isFocused: Boolean,
    landscape: Boolean,
    controlsShown: Boolean,
    isLast: Boolean,
    onToggleFocus: () -> Unit,
    onOpenList: () -> Unit,
    onFullScreen: (() -> Unit)?,
) {
    val label = page.label
    val isPaused = playback != null && !playback.wantsToPlay
    val isEnded = playback?.ended == true
    val buttonReach = with(LocalDensity.current) { PLAY_BUTTON_REACH.toPx() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(
                    onTap = { tap, size ->
                        val (x, y) = tap.position
                        val canSkip = playback != null && !playback.failed
                        if (landscape && canSkip) {
                            taps.tap(sideOf(x, size.width), tap.position, tap.uptimeMillis, onToggleFocus, actions.skip)
                        } else if (!canSkip || isOnPlayButton(x, y, size.width, size.height, buttonReach)) {
                            taps.cancelSingle()
                            actions.togglePlay()
                        } else {
                            taps.tap(sideOf(x, size.width), tap.position, tap.uptimeMillis, actions.togglePlay, actions.skip)
                        }
                    },
                    onHold = actions.hold,
                    onSlide = { if (playback != null) actions.slide(it) },
                    onSlideEnd = actions.endSlide,
                )
                .semantics {
                    contentDescription = "Video $label"
                    onClick(if (isEnded) "Putar ulang" else if (isPaused) "Putar" else "Jeda") { actions.togglePlay(); true }
                    customActions = listOf(
                        CustomAccessibilityAction(if (controlsShown) "Sembunyikan kontrol" else "Tampilkan kontrol") { onToggleFocus(); true },
                    ) + skipActions(actions.skip)
                },
        ) {
            VideoPicture(player, playback ?: Playback(), isActive = playback != null, page.record.media?.uri, inPager = true)
        }
        val failure = playback?.failure
        if (failure != null) {
            CannotPlay(failure, actions.retry, actions.openInOtherApp, Modifier.align(Alignment.Center))
        } else if (playback?.isSliding == true) {
            SlideLabel(playTime, Modifier.align(Alignment.Center))
        }
        AnimatedVisibility(
            playback != null && (isPaused || isEnded && (isLast || playback.staysHere)) && !landscape && !playback.failed &&
                !playback.isSliding && !playback.isDragging && !taps.isShown,
            Modifier.align(Alignment.Center),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PlayButtonFace(isPlaying = !isPaused, isEnded = isEnded)
        }
        val subtitle = playback?.subtitle
        if (subtitle != null && subtitleStyle != null) {
            SubtitleText(subtitle, subtitleStyle, playback.aspect)
        }
        AnimatedVisibility(!isFocused && !landscape, Modifier.align(Alignment.BottomStart), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .textShade { height -> shadeStops(height, top = 0f, bottom = height - BOTTOM_FADE.toPx(), BOTTOM_FADE.toPx(), middle = 0f) }
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = BOTTOM_FADE, bottom = 8.dp),
            ) {
                Text(
                    title,
                    Modifier.padding(horizontal = 16.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    Modifier
                        .clickable(role = Role.Button, onClickLabel = "Buka daftar episode", onClick = onOpenList)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Color.White)
                    if (playback?.isDragging == true) TimeLabel(playTime)
                }
                TimeLine(playTime, actions.drag, actions.endDrag, Modifier.padding(horizontal = 16.dp))
            }
        }
        if (playback != null) SkipOverlay(taps)
        if (onFullScreen != null && playback?.failed != true) FullScreenButton(playback?.aspect, isDimmed = isFocused, onFullScreen)
    }
}

@Composable
private fun TimeLabel(playTime: State<PlayTime>) {
    val text by remember(playTime) { derivedStateOf { playTime.value.let { "${time(it.positionMs)} / ${time(it.durationMs)}" } } }
    Text(
        text,
        Modifier.padding(start = 12.dp),
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
    )
}

/** Unknown while the next episode loads, so the screen does not turn back and forth between two wide episodes. */
internal fun staysLandscape(wanted: Boolean, aspect: Float?): Boolean = wanted && (aspect == null || isWide(aspect))

@Composable
private fun GapPage(
    gap: DramaPage.Gap,
    series: SeriesInfo,
    network: WaitReason,
    actions: DramaActions,
    poster: Any?,
    frame: Any?,
    previous: Int?,
    isVisible: Boolean,
) {
    val record = gap.record
    val lastEpisode = series.lastEpisode
    val stage = waitStage(record, isRequested = series.requested == gap.first, network)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            stage != null -> DownloadWait(
                gap.first, stage, record?.progress ?: 0, poster, frame, previous, isVisible,
                onCancel = record?.takeIf { stage != WaitStage.PREPARING || it.status == DownloadStatus.RUNNING }
                    ?.let { { actions.cancelDownload(it.id) } },
            )
            gap.last == null && lastEpisode != null && gap.first > lastEpisode -> PlayerNotice(
                title = "Sudah episode terakhir",
                body = "Drama ini selesai di episode $lastEpisode.",
            )
            record?.status == DownloadStatus.FAILED && !record.canRetry() -> PlayerNotice(
                title = "Episode ${gap.first} belum bisa diunduh",
                body = (record.error ?: DownloadError.UNKNOWN).message(),
            )
            else -> PlayerNotice(
                title = if (gap.last == null || gap.last == gap.first) {
                    "Episode ${gap.first} belum diunduh"
                } else {
                    "Episode ${gap.first} sampai ${gap.last} belum diunduh"
                },
                body = if (record?.status == DownloadStatus.FAILED) (record.error ?: DownloadError.UNKNOWN).message() else null,
            ) {
                Button({ actions.download(gap) }, enabled = !series.isBusy) {
                    Text(if (series.isBusy) "Memeriksa..." else "Unduh Episode ${gap.first}")
                }
            }
        }
    }
}

@Composable
private fun EpisodeList(drama: PlayerScreen.Drama, currentKey: String?, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    TitledSheet(drama.title, onDismiss) { close ->
        FlowRow(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            drama.pages.forEachIndexed { index, page ->
                val number = (page as? DramaPage.Watch)?.number ?: return@forEachIndexed
                val isCurrent = page.key == currentKey
                val scheme = MaterialTheme.colorScheme
                Box(
                    Modifier
                        .size(width = 56.dp, height = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(if (isCurrent) scheme.primary else scheme.surfaceContainerHighest)
                        .clickable(role = Role.Button) {
                            onSelect(index)
                            close()
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Episode $number"
                            selected = isCurrent
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$number",
                        color = if (isCurrent) scheme.onPrimary else scheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
