package com.downloader.app.ui.audio

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The background for the artwork at [url], dark enough for white text. Changes gently with the track. */
@Composable
internal fun rememberArtworkColor(url: String?): Color {
    val shown by animateColorAsState(rememberLook(url).color ?: PLAIN, tween(600), label = "artwork")
    return shown
}

/** How much larger the artwork at [url] has to be drawn until its black bars are out of view. */
@Composable
internal fun rememberArtworkZoom(url: String?): Float = rememberLook(url).zoom

private data class Look(val color: Color? = null, val zoom: Float = 1f)

@Composable
private fun rememberLook(url: String?): Look {
    val context = LocalContext.current
    val look by produceState(Look(), url) { value = url?.let { readLook(context, it) } ?: Look() }
    return look
}

private suspend fun readLook(context: Context, url: String): Look? {
    val request = ImageRequest.Builder(context).data(url).size(SAMPLE).allowHardware(false).build()
    val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
    return withContext(Dispatchers.Default) {
        val bitmap = image.toBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        Look(backdropColor(pixels)?.let(::Color), zoomPastBars(pixels, bitmap.width))
    }
}

/**
 * The mean of [pixels] in which strong colors count most, so that a small bright object decides more than a gray wall or
 * black bars. Darkened until white text is readable on it. Null for a picture without any color or light.
 */
internal fun backdropColor(pixels: IntArray): Int? {
    var red = 0.0
    var green = 0.0
    var blue = 0.0
    var total = 0.0
    for (pixel in pixels) {
        val r = pixel shr 16 and 0xFF
        val g = pixel shr 8 and 0xFF
        val b = pixel and 0xFF
        val strength = maxOf(r, g, b) - minOf(r, g, b)
        val weight = (strength * strength + maxOf(r, g, b)).toDouble()
        red += r * weight
        green += g * weight
        blue += b * weight
        total += weight
    }
    val brightest = maxOf(red, green, blue)
    if (total == 0.0 || brightest == 0.0) return null
    val scale = minOf(1.0, BRIGHTEST / (brightest / total)) / total
    fun part(sum: Double) = (sum * scale).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (part(red) shl 16) or (part(green) shl 8) or part(blue)
}

/**
 * Many thumbnails of YouTube have black bars above and below the picture. Counts the same height on both sides, because
 * only then it is a bar and not a dark part of the picture.
 */
internal fun zoomPastBars(pixels: IntArray, width: Int): Float {
    if (width <= 0 || pixels.size < width) return 1f
    val height = pixels.size / width
    fun isBlack(row: Int) = (0 until width).all { column ->
        val pixel = pixels[row * width + column]
        maxOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF) < BLACK
    }
    val bar = (0 until height / 2).takeWhile { isBlack(it) && isBlack(height - 1 - it) }.size
    // A picture that is black nearly everywhere has no bars. The edge of a real one is blurred in so small a sample.
    return if (bar == 0 || bar > height / 3) 1f else height.toFloat() / (height - 2 * (bar + 1))
}

private val PLAIN = Color(0xFF2A2A2E)
private const val SAMPLE = 48
private const val BLACK = 20
private const val BRIGHTEST = 96.0
