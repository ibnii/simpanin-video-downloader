package com.downloader.app.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.hypot

/** Taps here pause right away. Anywhere else a second tap may follow, which skips. A bit larger than the button itself. */
internal val PLAY_BUTTON_REACH = 48.dp

internal fun isOnPlayButton(x: Float, y: Float, width: Int, height: Int, reach: Float): Boolean =
    hypot(x - width / 2f, y - height / 2f) <= reach

/** Like YouTube: a white icon in a see-through dark circle. Pausing turns the bars into the triangle. */
@Composable
internal fun PlayButtonFace(isPlaying: Boolean, modifier: Modifier = Modifier, isEnded: Boolean = false, size: Dp = 64.dp, iconSize: Dp = 36.dp) {
    Box(
        modifier.size(size).background(Color.Black.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isEnded) {
            Icon(Icons.Default.Refresh, contentDescription = null, Modifier.size(iconSize), tint = Color.White)
        } else {
            PlayPauseIcon(isPlaying, iconSize)
        }
    }
}

@Composable
private fun PlayPauseIcon(isPlaying: Boolean, iconSize: Dp) {
    val toPause by animateFloatAsState(if (isPlaying) 1f else 0f, tween(MORPH_MS), label = "play or pause")
    Canvas(Modifier.size(iconSize)) {
        val unit = size.width / 24f
        val path = Path()
        PLAY.zip(PAUSE).forEach { (play, pause) ->
            play.zip(pause).forEachIndexed { index, (from, to) ->
                val x = lerp(from.x, to.x, toPause) * unit
                val y = lerp(from.y, to.y, toPause) * unit
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        drawPath(path, Color.White)
        // Rounds the corners, those of the triangle more.
        drawPath(path, Color.White, style = Stroke(lerp(3.5f, 2f, toPause) * unit, join = StrokeJoin.Round))
    }
}

/** The left and right half of each icon on a grid of 24, inside its outline by half the stroke. Corners match one to one. */
private val PLAY = listOf(
    listOf(Offset(9f, 6.45f), Offset(13.75f, 9.22f), Offset(13.75f, 14.78f), Offset(9f, 17.55f)),
    listOf(Offset(13.75f, 9.22f), Offset(18.5f, 12f), Offset(18.5f, 12f), Offset(13.75f, 14.78f)),
)
private val PAUSE = listOf(
    listOf(Offset(7f, 6f), Offset(9f, 6f), Offset(9f, 18f), Offset(7f, 18f)),
    listOf(Offset(15f, 6f), Offset(17f, 6f), Offset(17f, 18f), Offset(15f, 18f)),
)
private const val MORPH_MS = 200
