package com.downloader.app.ui.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.downloader.app.R
import com.downloader.app.ui.common.formatDuration
import kotlinx.coroutines.flow.StateFlow

private val Faded = Color.White.copy(alpha = 0.7f)
private val Chip = Color.White.copy(alpha = 0.12f)
private val Dark = Color(0xFF0B0B0D)

/** In the color of the artwork, which fades to black. Always dark, whatever the theme of the app is. */
@Composable
internal fun AudioBackground(artworkUrl: String? = null, content: @Composable () -> Unit) {
    val color = rememberArtworkColor(artworkUrl)
    Box(Modifier.fillMaxSize().background(Dark).background(Brush.verticalGradient(0f to color, 0.75f to Dark))) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}

/** One screen without scrolling where it fits. In landscape the controls are beside the artwork. */
@Composable
internal fun AudioPlayer(
    state: AudioScreen.Ready,
    viewModel: AudioViewModel,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onOpenInOtherApp: () -> Unit,
) = AudioBackground(state.track.artworkUrl) {
    var showQueue by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        // There the height is needed for the controls, so the queue is opened from the row of buttons.
        val isWide = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            TopBar(state, onBack)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val width = maxWidth
                val height = maxHeight
                val controls: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier.padding(horizontal = 24.dp)) {
                        Title(state.track, maxLines = if (isWide) 1 else 2)
                        Actions(state.speed, viewModel::setSpeed, onShare, onOpenInOtherApp, onOpenQueue = { showQueue = true }.takeIf { isWide })
                        SeekBar(state.track.id, viewModel.time, viewModel::seekTo)
                        Controls(state, viewModel)
                    }
                }
                if (isWide) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Artwork(state, viewModel, min(height - 16.dp, width * 0.4f), Modifier.padding(start = 24.dp))
                        controls(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Artwork(state, viewModel, min(width - 48.dp, height * 0.5f).coerceIn(120.dp, 480.dp))
                        controls(Modifier.widthIn(max = 560.dp).fillMaxWidth())
                    }
                }
            }
            if (!isWide) UpNext(state) { showQueue = true }
        }
    }
    if (showQueue) QueueSheet(state, viewModel) { showQueue = false }
}

@Composable
private fun TopBar(state: AudioScreen.Ready, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Kecilkan pemutar", Modifier.size(32.dp))
        }
        Text(
            "Audio ${state.index + 1} dari ${state.queue.size}",
            Modifier.weight(1f).padding(start = 4.dp, end = 16.dp),
            style = MaterialTheme.typography.labelLarge,
            color = Faded,
        )
    }
}

/** A swipe to the side changes the track. The buttons below do the same for everyone who cannot swipe. */
@Composable
private fun Artwork(state: AudioScreen.Ready, viewModel: AudioViewModel, size: Dp, modifier: Modifier = Modifier) {
    val canGoOn by rememberUpdatedState(state.hasNext)
    var dragged by remember { mutableFloatStateOf(0f) }
    ArtworkPicture(
        state.track.artworkUrl,
        modifier.size(size).clip(MaterialTheme.shapes.medium).pointerInput(viewModel) {
            detectHorizontalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = {
                    val far = this.size.width / 5
                    if (dragged < -far && canGoOn) viewModel.next() else if (dragged > far) viewModel.previousTrack()
                },
            ) { change, amount ->
                change.consume()
                dragged += amount
            }
        },
        iconSize = size / 3,
    )
}

/** Not a MediaThumbnail, which never shows a picture for audio. */
@Composable
internal fun ArtworkPicture(url: String?, modifier: Modifier, iconSize: Dp) {
    Box(modifier.background(Chip), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_music), contentDescription = null, Modifier.size(iconSize), tint = Color.White.copy(alpha = 0.5f))
        if (url != null) {
            AsyncImage(
                url, contentDescription = null, Modifier.fillMaxSize().scale(rememberArtworkZoom(url)), contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun Title(track: AudioTrack, maxLines: Int) {
    Text(
        track.title,
        Modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
    Text(track.platform, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = Faded)
}

@Composable
private fun Actions(
    speed: Float,
    onSpeed: (Float) -> Unit,
    onShare: () -> Unit,
    onOpenInOtherApp: () -> Unit,
    onOpenQueue: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = if (onOpenQueue == null) 12.dp else 4.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onOpenQueue != null) Pill("Antrean", painterResource(R.drawable.ic_audio_queue), onClick = onOpenQueue)
        SpeedMenu(speed, onSpeed)
        Pill("Bagikan", rememberVectorPainter(Icons.Default.Share), onClick = onShare)
        Pill("Buka di aplikasi lain", onClick = onOpenInOtherApp)
    }
}

@Composable
private fun Pill(text: String, icon: Painter? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Chip)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Jumps only when the finger lifts: the sound of every place in between would be noise. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(trackId: String, time: StateFlow<AudioTime>, onSeek: (Long) -> Unit) {
    val now by time.collectAsStateWithLifecycle()
    var dragged by remember(trackId) { mutableStateOf<Float?>(null) }
    val duration = now.durationMs
    val position = dragged?.let { (it * duration).toLong() } ?: now.positionMs.coerceAtMost(duration)
    val slider = remember { SliderState() }
    val fraction = dragged ?: if (duration > 0) position.toFloat() / duration else 0f
    SideEffect { slider.value = fraction }
    val colors = SliderDefaults.colors(
        thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.25f),
        disabledThumbColor = Faded, disabledInactiveTrackColor = Color.White.copy(alpha = 0.25f),
    )
    val touches = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Slider(
            state = slider,
            onValueChange = { dragged = it },
            modifier = Modifier.semantics {
                contentDescription = "Posisi audio"
                stateDescription = "${clock(position)} dari ${clock(duration)}"
            },
            enabled = duration > 0,
            onValueChangeFinished = {
                dragged?.let { onSeek((it * duration).toLong()) }
                dragged = null
            },
            colors = colors,
            interactionSource = touches,
            thumb = { Spacer(Modifier.size(14.dp).background(Color.White, CircleShape)) },
            track = {
                SliderDefaults.Track(
                    it, Modifier.height(4.dp), enabled = duration > 0, colors = colors,
                    drawStopIndicator = null, thumbTrackGapSize = 0.dp,
                )
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clock(position), style = MaterialTheme.typography.bodySmall, color = Faded)
            Text(clock(duration), style = MaterialTheme.typography.bodySmall, color = Faded)
        }
    }
}

private fun clock(ms: Long) = formatDuration((ms / 1_000).toInt())

@Composable
private fun Controls(state: AudioScreen.Ready, viewModel: AudioViewModel) {
    val toggles = IconButtonDefaults.iconToggleButtonColors(contentColor = Color.White.copy(alpha = 0.5f), checkedContentColor = Color.White)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconToggleButton(state.isShuffled, viewModel::setShuffled, colors = toggles) {
            ToggleIcon(R.drawable.ic_audio_shuffle, "Acak urutan", state.isShuffled)
        }
        IconButton(viewModel::previous, Modifier.size(56.dp)) {
            Icon(painterResource(R.drawable.ic_audio_previous), contentDescription = "Sebelumnya", Modifier.size(36.dp))
        }
        FilledIconButton(
            viewModel::togglePlay,
            Modifier.size(72.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black),
        ) { PlayIcon(state.isPlaying, Modifier.size(40.dp)) }
        IconButton(
            viewModel::next, Modifier.size(56.dp), enabled = state.hasNext,
            colors = IconButtonDefaults.iconButtonColors(disabledContentColor = Color.White.copy(alpha = 0.3f)),
        ) {
            Icon(painterResource(R.drawable.ic_audio_next), contentDescription = "Berikutnya", Modifier.size(36.dp))
        }
        val repeat = when (state.repeatMode) {
            Player.REPEAT_MODE_ALL -> "Semua"
            Player.REPEAT_MODE_ONE -> "Satu audio"
            else -> "Mati"
        }
        IconToggleButton(
            checked = state.repeatMode != Player.REPEAT_MODE_OFF,
            onCheckedChange = { viewModel.changeRepeat() },
            modifier = Modifier.semantics { stateDescription = repeat },
            colors = toggles,
        ) {
            ToggleIcon(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_audio_repeat_one else R.drawable.ic_audio_repeat,
                "Ulangi", state.repeatMode != Player.REPEAT_MODE_OFF,
            )
        }
    }
}

/** The dot says it is on without relying on a shade of white. */
@Composable
private fun ToggleIcon(icon: Int, label: String, isOn: Boolean) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = label)
        if (isOn) Spacer(Modifier.align(Alignment.BottomCenter).size(4.dp).background(Color.White, CircleShape))
    }
}

@Composable
internal fun PlayIcon(isPlaying: Boolean, modifier: Modifier = Modifier) {
    if (isPlaying) {
        Icon(painterResource(R.drawable.ic_audio_pause), contentDescription = "Jeda", modifier)
    } else {
        Icon(Icons.Default.PlayArrow, contentDescription = "Putar", modifier)
    }
}

@Composable
private fun SpeedMenu(speed: Float, onSelect: (Float) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        Pill("Kecepatan ${speedLabel(speed)}") { isOpen = true }
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            SPEEDS.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            if (option == 1f) "Normal" else speedLabel(option),
                            color = if (option == speed) MaterialTheme.colorScheme.primary else Color.Unspecified,
                        )
                    },
                    onClick = {
                        isOpen = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

private fun speedLabel(speed: Float) = "${speed.toString().removeSuffix(".0").replace('.', ',')}x"

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
private fun UpNext(state: AudioScreen.Ready, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Buka antrean", onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(R.drawable.ic_audio_queue), contentDescription = null)
        // With shuffle on, the next one in the list is not the next one to play.
        val next = state.queue.getOrNull(state.index + 1)?.title?.takeIf { !state.isShuffled && state.repeatMode != Player.REPEAT_MODE_ONE }
        Column(Modifier.weight(1f)) {
            Text("Berikutnya", style = MaterialTheme.typography.labelLarge)
            if (next != null) {
                Text(next, style = MaterialTheme.typography.bodySmall, color = Faded, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(state: AudioScreen.Ready, viewModel: AudioViewModel, onDismiss: () -> Unit) {
    val unplayable by viewModel.unplayable.collectAsStateWithLifecycle()
    val list = rememberLazyListState(initialFirstVisibleItemIndex = state.index)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1C1C1F),
        contentColor = Color.White,
    ) {
        Text(
            "Antrean",
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        LazyColumn(Modifier.fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(state.queue, key = { _, track -> track.id }) { index, track ->
                QueueRow(track, isCurrent = index == state.index, isUnplayable = track.id in unplayable) { viewModel.jumpTo(index) }
            }
        }
    }
}

@Composable
private fun QueueRow(track: AudioTrack, isCurrent: Boolean, isUnplayable: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (isCurrent) Chip else Color.Transparent)
            .selectable(selected = isCurrent, role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ArtworkPicture(track.artworkUrl, Modifier.size(48.dp).clip(MaterialTheme.shapes.extraSmall), iconSize = 20.dp)
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull("Sedang dibuka".takeIf { isCurrent }, if (isUnplayable) "Tidak bisa diputar" else track.platform).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (isUnplayable) Color(0xFFFFB4AB) else Faded,
            )
        }
    }
}
