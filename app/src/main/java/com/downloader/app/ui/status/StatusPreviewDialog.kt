package com.downloader.app.ui.status

import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.MediaKind
import com.downloader.app.core.StatusItem
import com.downloader.app.ui.common.ActionButton
import kotlinx.coroutines.launch

/** Shows [item] and lets the user swipe through [items], which may change while this is open. */
@Composable
internal fun StatusPreviewDialog(
    items: List<StatusItem>,
    item: StatusItem,
    saveState: SaveState,
    isSaving: Boolean,
    error: String?,
    onItemChange: (StatusItem) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val index = items.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
    val pager = rememberPagerState(index) { items.size }
    val scope = rememberCoroutineScope()
    val currentIndex by rememberUpdatedState(index)
    val currentOnItemChange by rememberUpdatedState(onItemChange)
    LaunchedEffect(pager, items) {
        // A status added or removed before this one moves it to another page.
        if (pager.currentPage != currentIndex) pager.requestScrollToPage(currentIndex)
        snapshotFlow { pager.currentPage }.collect { page -> items.getOrNull(page)?.let(currentOnItemChange) }
    }
    val isCompact = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP
    val position: @Composable () -> Unit = {
        PreviewPosition(
            index = index,
            count = items.size,
            onMove = { step -> scope.launch { pager.animateScrollToPage(pager.targetPage + step) } },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup pratinjau",
                        )
                    }
                    Text(
                        text = DownloadSpecs.statusTitle(item),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )
                    if (isCompact) position()
                    SaveAction(if (isSaving) SaveState.SAVING else saveState, onSave)
                }
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                HorizontalPager(
                    state = pager,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    key = { page -> items.getOrNull(page)?.uri ?: page },
                ) { page ->
                    items.getOrNull(page)?.let { PreviewPage(it, isActive = page == pager.settledPage) }
                }
                if (!isCompact) {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { position() }
                }
            }
        }
    }
}

/** Only the active page plays, the ones beside it show a picture of their video. */
@Composable
private fun PreviewPage(item: StatusItem, isActive: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (item.kind == MediaKind.VIDEO && isActive) {
            StatusVideoPlayer(uriString = item.uri)
        } else {
            AsyncImage(
                model = item.uri.toUri(),
                contentDescription = if (item.kind == MediaKind.VIDEO) "Pratinjau status video" else "Pratinjau status foto",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SaveAction(saveState: SaveState, onSave: () -> Unit) {
    if (saveState == SaveState.SAVED) {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Tersimpan", style = MaterialTheme.typography.labelLarge)
        }
    } else {
        val isSaving = saveState == SaveState.SAVING
        ActionButton(if (isSaving) "Menyimpan…" else "Simpan", onSave, Modifier.padding(end = 8.dp), enabled = !isSaving)
    }
}

/** The buttons do the same as swiping, for those who cannot swipe. */
@Composable
private fun PreviewPosition(index: Int, count: Int, onMove: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (count > 1) {
            IconButton({ onMove(-1) }, enabled = index > 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Status sebelumnya")
            }
        }
        Text(
            "${index + 1} dari $count",
            Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (count > 1) {
            IconButton({ onMove(1) }, enabled = index < count - 1) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Status berikutnya")
            }
        }
    }
}

@Composable
private fun StatusVideoPlayer(uriString: String) {
    var playbackFailed by remember(uriString) { mutableStateOf(false) }
    val holder = remember(uriString) { VideoViewHolder() }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        holder.view?.pause()
    }

    if (playbackFailed) {
        Text(
            text = "Video tidak bisa diputar. Anda tetap bisa menyimpannya.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
        )
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { context ->
                    VideoView(context).apply {
                        val controller = MediaController(context)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(uriString.toUri())
                        setOnPreparedListener { mediaPlayer ->
                            mediaPlayer.isLooping = true
                            start()
                        }
                        setOnErrorListener { _, _, _ ->
                            playbackFailed = true
                            true
                        }
                        holder.view = this
                        holder.controller = controller
                    }
                },
                onRelease = { view ->
                    holder.view = null
                    holder.controller = null
                    view.stopPlayback()
                    view.setMediaController(null)
                },
                modifier = Modifier.fillMaxSize(),
            )
            // The video view would show its controls as soon as a finger lands, also at the start of a swipe.
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = "Tampilkan atau sembunyikan kontrol",
                    role = Role.Button,
                ) { holder.toggleControls() }.semantics { contentDescription = "Pratinjau status video" },
            )
        }
    }
}

private class VideoViewHolder {
    var view: VideoView? = null
    var controller: MediaController? = null

    fun toggleControls() {
        val controls = controller ?: return
        if (controls.isShowing) controls.hide() else controls.show()
    }
}
