package com.downloader.app.ui.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.downloader.app.core.SubtitleStyle
import kotlin.math.roundToInt

internal const val SUBTITLE_LANGUAGE = "id"

/**
 * Whether the player would show this track: one in the user's language, or the one the file marks as its default. With
 * [isChosen] every track counts, because the user picked the subtitles when downloading the video. Subtitles that are
 * pictures never count, because the player only draws text.
 */
@OptIn(UnstableApi::class)
internal fun isOfferedSubtitle(format: Format, isChosen: Boolean = false): Boolean =
    setOf(format.codecs, format.sampleMimeType).none { it in PICTURE_SUBTITLES } &&
        (isChosen || format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0 || format.language == Util.normalizeLanguageCode(SUBTITLE_LANGUAGE))

/** Media3 turns subtitles into a format of its own while reading, and then keeps the original one in the codecs. */
private val PICTURE_SUBTITLES = setOf(MimeTypes.APPLICATION_PGS, MimeTypes.APPLICATION_VOBSUB, MimeTypes.APPLICATION_DVBSUBS)

/** Everything spoken at this moment, or null for silence. */
internal fun subtitleText(cues: List<CharSequence?>): String? =
    cues.mapNotNull { it?.trim()?.ifEmpty { null } }.joinToString("\n").ifEmpty { null }

/**
 * Free space below the subtitles: [percent] of the picture, plus the black bar below it. [aspect] is the width of the
 * picture over its height, or null when it fills the screen. A wide screen gets half of [percent], because it has less
 * height to spare. The player's controls never move the subtitles: the user wants them exactly where the settings say.
 */
internal fun subtitleBottom(width: Int, height: Int, aspect: Float?, percent: Int): Int {
    val picture = if (aspect == null) height.toFloat() else minOf(height.toFloat(), width / aspect)
    val bar = (height - picture) / 2
    return (bar + picture * percent / if (height > width) 100 else 200).roundToInt()
}

/**
 * Fills the screen and puts [text] where [style] says, on a picture with this [aspect] in the middle. Takes no touches, so the picture below still gets them. Draw the
 * controls after it, so they stay readable where the two overlap.
 */
@Composable
internal fun SubtitleText(text: String, style: SubtitleStyle, aspect: Float?, modifier: Modifier = Modifier) {
    val color = Color(style.textColor.argb)
    val background = style.background?.let { Color(it.argb).copy(alpha = 0.6f) } ?: Color.Transparent
    val outline = if (color.luminance() > 0.4f) Color.Black else Color.White
    Box(
        modifier.fillMaxSize().layout { measurable, constraints ->
            val bottom = subtitleBottom(constraints.maxWidth, constraints.maxHeight, aspect, style.position)
            val placeable = measurable.measure(constraints.copy(minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(0, (constraints.maxHeight - bottom - placeable.height).coerceAtLeast(0))
            }
        }.fillMaxWidth().padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            Modifier.background(background, MaterialTheme.shapes.extraSmall).padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.titleMedium.copy(
                color = color,
                fontSize = style.textSize.sp,
                lineHeight = (style.textSize * 1.4f).sp,
                fontFamily = style.font.family,
                shadow = if (style.needsShadow) Shadow(outline, blurRadius = 8f) else null,
                textAlign = TextAlign.Center,
            ),
        )
    }
}
