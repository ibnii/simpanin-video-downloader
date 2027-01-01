package com.downloader.app.ui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density

/** White text needs at least 0.55 for a contrast of 4.5 on a white picture, and a little more when it is see-through. */
internal const val TEXT_SHADE = 0.65f

/** How dark it is from the top (0) to the bottom (1) of something [height] high. */
internal data class ShadeStop(val position: Float, val alpha: Float)

/**
 * As dark as text needs over the whole of [top] and [bottom], fading to [middle] within [fade] next to them.
 * All of these are in pixels.
 */
internal fun shadeStops(height: Float, top: Float, bottom: Float, fade: Float, middle: Float): List<ShadeStop> {
    val topEnd = if (top > 0) top + fade else 0f
    val bottomStart = if (bottom > 0) (height - bottom - fade).coerceAtLeast(0f) else height
    // Without room to fade, the text matters more than the picture.
    val needed = maxOf(top, 0f) + maxOf(bottom, 0f) + fade * listOf(top, bottom).count { it > 0 }
    if (height <= 0 || needed > height + ROUNDING) return listOf(ShadeStop(0f, TEXT_SHADE), ShadeStop(1f, TEXT_SHADE))
    return buildList {
        if (top > 0) {
            add(ShadeStop(0f, TEXT_SHADE))
            add(ShadeStop(top / height, TEXT_SHADE))
        }
        add(ShadeStop(minOf(topEnd, bottomStart) / height, middle))
        add(ShadeStop(bottomStart / height, middle))
        if (bottom > 0) {
            add(ShadeStop((height - bottom) / height, TEXT_SHADE))
            add(ShadeStop(1f, TEXT_SHADE))
        }
    }
}

/** Sizes that fill the height exactly may come out a fraction of a pixel too large. */
private const val ROUNDING = 0.5f

/** Darkens the picture behind text. [stops] gets the height in pixels. */
internal fun Modifier.textShade(stops: Density.(height: Float) -> List<ShadeStop>): Modifier = drawWithCache {
    val colors = stops(size.height).map { it.position to Color.Black.copy(alpha = it.alpha) }
    val brush = Brush.verticalGradient(*colors.toTypedArray())
    onDrawBehind { drawRect(brush) }
}
