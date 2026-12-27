package com.downloader.app.core

import java.util.Locale
import kotlin.math.abs

/** How the player draws subtitles. The files themselves carry only the text. */
data class SubtitleStyle(
    /** Space below the text, in percent of an upright screen. */
    val position: Int = 25,
    /** In sp, so it also follows the text size of the phone. */
    val textSize: Int = 16,
    val textColor: SubtitleColor = SubtitleColor.WHITE,
    /** Null draws the text straight on the picture. */
    val background: SubtitleColor? = SubtitleColor.BLACK,
    val font: SubtitleFont = SubtitleFont.STANDARD,
) {
    /** Whether the text needs something else to stand out from the picture. */
    val needsShadow: Boolean get() = background == null || background.isCloseTo(textColor)

    companion object {
        val POSITIONS = 5..80
        val SIZES = 12..32
    }
}

/** Opaque. One of [PRESETS], or any other colour the user mixed. */
data class SubtitleColor(val argb: Long) {
    /** The six hexadecimal digits people know a colour by. */
    val code: String get() = "%06X".format(Locale.ROOT, argb and 0xFFFFFF)

    /** Whether text in this colour gets lost on the [other]. */
    fun isCloseTo(other: SubtitleColor): Boolean = listOf(16, 8, 0).all { shift ->
        abs((argb shr shift and 0xFF) - (other.argb shr shift and 0xFF)) < 48
    }

    companion object {
        val WHITE = SubtitleColor(0xFFFFFFFF)
        val YELLOW = SubtitleColor(0xFFFFE03D)
        val GREEN = SubtitleColor(0xFF7CF08A)
        val CYAN = SubtitleColor(0xFF6FE3F5)
        val PINK = SubtitleColor(0xFFFF9CC8)
        val RED = SubtitleColor(0xFFE5484D)
        val BLUE = SubtitleColor(0xFF1F4FD8)
        val GRAY = SubtitleColor(0xFF5B6270)
        val BLACK = SubtitleColor(0xFF000000)
        val PRESETS = listOf(WHITE, YELLOW, GREEN, CYAN, PINK, RED, BLUE, GRAY, BLACK)

        /** Null unless [code] is exactly six hexadecimal digits. */
        fun ofCode(code: String): SubtitleColor? =
            code.takeIf { it.matches(Regex("[0-9A-Fa-f]{6}")) }?.let { SubtitleColor(0xFF000000 or it.toLong(16)) }
    }
}

/** Fonts that come with Android. Saved by name. */
enum class SubtitleFont { STANDARD, CONDENSED, SERIF, MONOSPACE, CASUAL, HANDWRITING }
