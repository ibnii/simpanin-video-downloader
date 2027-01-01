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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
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
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.common.message
import com.downloader.app.ui.downloads.canRetry
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

internal class DramaActions(
    val show: (String) -> Unit,
    val togglePlay: () -> Unit,
    val seek: (Long) -> Unit,
    val skip: (Int) -> Unit,
    val hold: (Boolean) -> Unit,
    val slide: (Float) -> Unit,
    val endSlide: (isCancelled: Boolean) -> Unit,
    val download: (DramaPage.Gap) -> Unit,
    val cancelDownload: (Long) -> Unit,
    val back: () -> Unit,
    val openInOtherApp: () -> Unit,
    val setSubtitlesOn: (Boolean) -> Unit,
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
    val series by viewModel.series.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        DramaActions(
            show = viewModel::show,
            togglePlay = viewModel::togglePlay,
            seek = viewModel::seekTo,
            skip = viewModel::skip,
            hold = viewModel::setFast,
            slide = viewModel::slide,
            endSlide = viewModel::endSlide,
            download = viewModel::download,
            cancelDownload = viewModel::cancelDownload,
            back = onBack,
            openInOtherApp = onOpenInOtherApp,
            setSubtitlesOn = viewModel::setSubtitlesOn,
            turn = onTurn,
        )
    }
    val subtitleStyle by viewModel.subtitleStyle.collectAsStateWithLifecycle()
    DramaContent(drama, playback, subtitleStyle, series, viewModel.player, actions)
}

/** One episode per screen. Swiping up or down changes the episode, and so does reaching the end. */
@Composable
internal fun DramaContent(
    drama: PlayerScreen.Drama,
    playback: Playback,
    subtitleStyle: SubtitleStyle?,
    series: SeriesInfo,
    player: Player,
    actions: DramaActions,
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
    LaunchedEffect(landscape) { actions.turn(landscape) }
    BackHandler(landscape) { wantsLandscape = false }
    LaunchedEffect(pager) {
        // Asks the layout for the key: a download that finishes moves the pages, and the index alone may lag behind.
        snapshotFlow {
            if (pager.isScrollInProgress) null
            else pager.layoutInfo.visiblePagesInfo.firstOrNull { it.index == pager.currentPage }?.key as? String
        }.filterNotNull().distinctUntilChanged().collect(actions.show)
    }
    LaunchedEffect(playback.recordId, playback.ended) {
        if (playback.ended && pager.currentPage < pages.lastIndex) pager.animateScrollToPage(pager.currentPage + 1)
    }
    val isDownloading = (pages.getOrNull(pager.currentPage) as? DramaPage.Gap)?.record?.status == DownloadStatus.RUNNING
    KeepScreenOn(isDownloading || playback.recordId != null && playback.wantsToPlay && !playback.ended)
    val watchable = remember(pages) { pages.filterIsInstance<DramaPage.Watch>().map { it.record }.sortedByDescending { it.createdAt } }
    val frame = watchable.firstOrNull()?.media?.uri
    val poster = watchable.firstNotNullOfOrNull { it.spec.thumbnailUrl } ?: frame

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { pages[it].key }) { index ->
            when (val page = pages[index]) {
                is DramaPage.Watch -> WatchPage(
                    drama.title, page, playback.takeIf { it.recordId == page.record.id }, subtitleStyle, player, actions,
                    isFocused = isFocused,
                    onToggleFocus = { isFocused = !isFocused },
                    onOpenList = { listOpen = true },
                    onFullScreen = { wantsLandscape = true }.takeIf { !landscape && !isFocused },
                )
                is DramaPage.Gap -> GapPage(
                    page, series, actions,
                    poster = poster,
                    frame = frame,
                    previous = (pages.getOrNull(index - 1) as? DramaPage.Watch)?.number,
                )
            }
        }
        // Pages without a picture have nothing to focus on, and no place to tap to leave focus mode.
        val hasPicture = pages.getOrNull(pager.currentPage) is DramaPage.Watch && !playback.failed
        AnimatedVisibility(!isFocused || !hasPicture, enter = fadeIn(), exit = fadeOut()) {
            PlayerTopBar(
                title = null,
                playback = playback,
                onSubtitlesChange = actions.setSubtitlesOn,
                onBack = { if (landscape) wantsLandscape = false else actions.back() },
                onOpenInOtherApp = actions.openInOtherApp,
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                if (landscape) {
                    IconButton({ wantsLandscape = false }) {
                        Icon(painterResource(R.drawable.ic_rotate), contentDescription = "Putar layar", tint = Color.White)
                    }
                }
            }
        }
        if (playback.isFast) FastBadge(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 12.dp))
    }

    if (listOpen) {
        EpisodeList(drama, pages.getOrNull(pager.currentPage)?.key, onDismiss = { listOpen = false }) { index ->
            scope.launch { pager.scrollToPage(index) }
        }
    }
}

/** [playback] is null while another page is playing. */
@Composable
private fun WatchPage(
    title: String,
    page: DramaPage.Watch,
    playback: Playback?,
    subtitleStyle: SubtitleStyle?,
    player: Player,
    actions: DramaActions,
    isFocused: Boolean,
    onToggleFocus: () -> Unit,
    onOpenList: () -> Unit,
    onFullScreen: (() -> Unit)?,
) {
    val label = page.number?.let { "Episode $it" } ?: page.record.spec.title
    val isPaused = playback != null && !playback.wantsToPlay
    var draggedTo by remember { mutableStateOf<Long?>(null) }
    val taps = rememberDoubleTaps()
    val buttonReach = with(LocalDensity.current) { PLAY_BUTTON_REACH.toPx() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(
                    onTap = { tap, size ->
                        val (x, y) = tap.position
                        val isCenter = isCenterTap(x, y, size.width, size.height)
                        val onSingle = { if (pausesOnTap(isFocused, isCenter)) actions.togglePlay() else onToggleFocus() }
                        val canSkip = playback != null && !playback.failed
                        if (!canSkip || isOnPlayButton(x, y, size.width, size.height, buttonReach)) {
                            taps.cancelSingle()
                            onSingle()
                        } else {
                            taps.tap(sideOf(x, size.width), tap.position, tap.uptimeMillis, onSingle, actions.skip)
                        }
                    },
                    onHold = actions.hold,
                    onSlide = { if (playback != null) actions.slide(it) },
                    onSlideEnd = actions.endSlide,
                )
                .semantics {
                    contentDescription = "Video $label"
                    onClick(if (isPaused) "Putar" else "Jeda") { actions.togglePlay(); true }
                    customActions = listOf(
                        CustomAccessibilityAction(if (isFocused) "Tampilkan kontrol" else "Sembunyikan kontrol") { onToggleFocus(); true },
                    ) + skipActions(actions.skip)
                },
        ) {
            VideoPicture(player, playback ?: Playback(), isActive = playback != null, page.record.media?.uri, inPager = true)
        }
        if (playback?.failed == true) {
            CannotPlay(actions.openInOtherApp, Modifier.align(Alignment.Center))
        } else if (playback?.slide != null) {
            SlideLabel(playback.slide, playback.durationMs, Modifier.align(Alignment.Center))
        }
        AnimatedVisibility(
            isPaused && !playback.failed && playback.slide == null && !taps.isShown,
            Modifier.align(Alignment.Center),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PlayButtonFace(isPlaying = !isPaused)
        }
        val subtitle = playback?.subtitle
        if (subtitle != null && subtitleStyle != null) {
            SubtitleText(subtitle, subtitleStyle, playback.aspect)
        }
        AnimatedVisibility(!isFocused, Modifier.align(Alignment.BottomStart), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 48.dp, bottom = 8.dp),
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
                    draggedTo?.let {
                        Text(
                            "${time(it)} / ${time(playback?.durationMs ?: 0)}",
                            Modifier.padding(start = 12.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                TimeLine(playback ?: Playback(), actions.seek, Modifier.padding(horizontal = 16.dp), onDrag = { draggedTo = it })
            }
        }
        SkipOverlay(taps)
        if (onFullScreen != null && playback?.failed != true) FullScreenButton(playback?.aspect, onFullScreen)
    }
}

/** Unknown while the next episode loads, so the screen does not turn back and forth between two wide episodes. */
internal fun staysLandscape(wanted: Boolean, aspect: Float?): Boolean = wanted && (aspect == null || isWide(aspect))

@Composable
private fun GapPage(gap: DramaPage.Gap, series: SeriesInfo, actions: DramaActions, poster: Any?, frame: Any?, previous: Int?) {
    val record = gap.record
    val lastEpisode = series.lastEpisode
    val stage = waitStage(record, isRequested = series.requested == gap.first)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            stage != null -> DownloadWait(
                gap.first, stage, record?.progress ?: 0, poster, frame, previous,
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
