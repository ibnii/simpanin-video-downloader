package com.downloader.app.core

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
    val needsShadow: Boolean get() = background == null || background == textColor

    companion object {
        val POSITIONS = 5..80
        val SIZES = 12..32
    }
}

/** Saved by name. */
enum class SubtitleColor(val argb: Long) {
    WHITE(0xFFFFFFFF),
    YELLOW(0xFFFFE03D),
    GREEN(0xFF7CF08A),
    CYAN(0xFF6FE3F5),
    PINK(0xFFFF9CC8),
    RED(0xFFE5484D),
    BLUE(0xFF1F4FD8),
    GRAY(0xFF5B6270),
    BLACK(0xFF000000),
}

/** Fonts that come with Android. Saved by name. */
enum class SubtitleFont { STANDARD, CONDENSED, SERIF, MONOSPACE, CASUAL, HANDWRITING }
