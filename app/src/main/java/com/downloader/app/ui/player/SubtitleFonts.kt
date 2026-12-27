package com.downloader.app.ui.player

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import com.downloader.app.core.SubtitleFont

/** Android falls back to its usual font where a phone lacks one of these. */
internal val SubtitleFont.family: FontFamily
    get() = when (this) {
        SubtitleFont.STANDARD -> FontFamily.Default
        SubtitleFont.CONDENSED -> CONDENSED
        SubtitleFont.SERIF -> FontFamily.Serif
        SubtitleFont.MONOSPACE -> FontFamily.Monospace
        SubtitleFont.CASUAL -> CASUAL
        SubtitleFont.HANDWRITING -> FontFamily.Cursive
    }

private val CONDENSED = FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
private val CASUAL = FontFamily(Typeface.create("casual", Typeface.NORMAL))
