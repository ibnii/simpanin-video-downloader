package com.downloader.app.core

private val EPISODE_MARKER_REGEX = Regex("""(?i)\b(?:episode|ep\.?|e)\s*0*(\d+)\b""")
private val NUMBER_REGEX = Regex("""(\d+)""")

/**
 * Finds the episode number, preferring explicit markers (E/Ep/Episode) before falling back to the last number in the
 * file name or title.
 */
internal fun findEpisodeNumber(fileName: String, title: String): Int? =
    EPISODE_MARKER_REGEX.lastNumberIn(fileName)
        ?: EPISODE_MARKER_REGEX.lastNumberIn(title)
        ?: NUMBER_REGEX.lastNumberIn(fileName)
        ?: NUMBER_REGEX.lastNumberIn(title)

private fun Regex.lastNumberIn(text: String): Int? = findAll(text).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
