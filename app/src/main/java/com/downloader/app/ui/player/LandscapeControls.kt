package com.downloader.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The full screen of TikTok, measured on a phone: nothing but the picture until a tap brings all of this up, and only
 * the button in the middle pauses. Taps beside the buttons go through to the picture.
 */
@Composable
internal fun LandscapeControls(
    visible: Boolean,
    title: String,
    playback: Playback,
    playTime: State<PlayTime>,
    isPlaying: Boolean,
    /** The labels of a swipe or a series of taps take the place of the middle button. */
    showPlay: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onBack: () -> Unit,
    onUse: () -> Unit,
    menu: @Composable () -> Unit,
    episode: String? = null,
    onOpenEpisodes: () -> Unit = {},
    speed: @Composable () -> Unit = {},
) {
    AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = fadeIn(tween(FADE_MS)), exit = fadeOut(tween(FADE_MS))) {
        val draggedTo = remember { mutableStateOf<Long?>(null) }
        Box(Modifier.fillMaxSize().background(SHADE)) {
            Row(
                // The icons are smaller than their buttons, so the buttons reach into the margin.
                Modifier.fillMaxWidth().sideMargin(MARGIN - 14.dp).padding(top = 12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                IconButton(onBack) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Kembali", Modifier.size(36.dp), tint = Color.White)
                }
                Box(Modifier.weight(1f).padding(horizontal = 3.dp)) {
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        Text(title, style = TITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (episode != null) EpisodePill(episode, onOpenEpisodes, Modifier.offset(y = 36.dp))
                }
                menu()
            }
            if (showPlay) {
                val label = if (playback.ended) "Putar ulang" else if (isPlaying) "Jeda" else "Putar"
                IconButton(
                    { onTogglePlay(); onUse() },
                    Modifier.align(Alignment.Center).size(BUTTON).semantics { contentDescription = label },
                ) {
                    PlayButtonFace(isPlaying, isEnded = playback.ended, size = BUTTON, iconSize = 41.dp)
                }
            }
            Times(playTime, draggedTo)
            TimeLine(
                playTime, onSeek,
                // The line starts half a thumb inside the slider.
                Modifier.align(Alignment.BottomCenter).sideMargin(MARGIN - 10.dp).padding(bottom = 39.dp),
                onDrag = {
                    draggedTo.value = it
                    onUse()
                },
            )
            Box(Modifier.align(Alignment.BottomEnd).sideMargin(MARGIN - 12.dp).padding(bottom = 6.dp)) { speed() }
        }
    }
}

@Composable
private fun BoxScope.Times(playTime: State<PlayTime>, draggedTo: State<Long?>) {
    val position by remember(playTime, draggedTo) { derivedStateOf { clock(draggedTo.value ?: playTime.value.positionMs) } }
    val duration by remember(playTime) { derivedStateOf { clock(playTime.value.durationMs) } }
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(position) }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.75f))) { append("  /  $duration") }
        },
        Modifier.align(Alignment.BottomStart).sideMargin(MARGIN).padding(bottom = 71.dp),
        style = TextStyle(Color.White, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun EpisodePill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Buka daftar episode", onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
            style = TITLE.copy(fontSize = 15.sp),
            maxLines = 1,
        )
    }
}

/** At least [margin], and more where a camera needs it. */
@Composable
private fun Modifier.sideMargin(margin: Dp): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).union(WindowInsets(left = margin, right = margin)))

/** Always two digits for the minutes. */
internal fun clock(ms: Long): String = time(ms).let { if (it.length == 4) "0$it" else it }

private val MARGIN = 56.dp
private val BUTTON = 56.dp
private const val FADE_MS = 200
private val TITLE = TextStyle(Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
private val SHADE = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.43f),
    0.23f to Color.Black.copy(alpha = 0.2f),
    0.63f to Color.Black.copy(alpha = 0.2f),
    1f to Color.Black.copy(alpha = 0.43f),
)
