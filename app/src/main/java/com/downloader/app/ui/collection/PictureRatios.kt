package com.downloader.app.ui.collection

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

/**
 * Width over height of the pictures seen so far, by the key of their entry. Learned from the pictures, because the shape of
 * a file is not stored. Each entry has its own state, so a picture that loads only changes its own tile.
 */
class PictureRatios {
    private val known = HashMap<String, MutableState<Float?>>()

    /** Null until the picture has loaded. Main thread only. */
    fun of(key: String): MutableState<Float?> = known.getOrPut(key) { mutableStateOf(null) }
}
