package com.downloader.app.core

import kotlinx.coroutines.flow.Flow

/** How far a video was watched that is not finished yet. */
data class WatchProgress(val positionMs: Long, val durationMs: Long) {
    val fraction: Float get() = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** Far enough to count as watched. Nobody has to sit through the last seconds before the next episode. */
    val isNearEnd: Boolean get() = fraction >= 0.9f
}

/** Two platforms may have a drama with the same title. */
fun dramaKey(platform: Platform, folder: String): String = "${platform.name}:$folder"

/** What the user saw of one drama, by episode number. */
data class DramaWatch(
    /** The episode it was left at. That one may not be on the phone yet. */
    val last: Int? = null,
    val watched: Set<Int> = emptySet(),
)

data class WatchHistory(
    /** By [dramaKey]. */
    private val dramas: Map<String, DramaWatch> = emptyMap(),
    /** By title only, from before every episode was remembered. Used until the drama is opened again. */
    private val older: Map<String, DramaWatch> = emptyMap(),
    /** When each drama was last opened, by [dramaKey]. */
    private val openedAt: Map<String, Long> = emptyMap(),
) {
    fun of(platform: Platform, folder: String): DramaWatch =
        dramas[dramaKey(platform, folder)] ?: older[folder] ?: DramaWatch()

    /** 0 for a drama last watched before this was remembered. */
    fun openedAt(platform: Platform, folder: String): Long = openedAt[dramaKey(platform, folder)] ?: 0L
}

/** Remembers how far the user watched. */
interface PlaybackStore {
    val history: Flow<WatchHistory>

    /** By download id. Left out are videos that are not started, finished, or last watched before durations were kept. */
    val progress: Flow<Map<Long, WatchProgress>>

    /** Whether to show the subtitles of videos that have them. */
    val subtitlesOn: Flow<Boolean>

    /** Whether the user has seen how the video player is controlled. */
    val guideSeen: Flow<Boolean>

    /** Where to continue the download [id], or 0. */
    suspend fun position(id: Long): Long
    suspend fun setPosition(id: Long, positionMs: Long, durationMs: Long)
    suspend fun setLastEpisode(platform: Platform, folder: String, number: Int)
    suspend fun addWatched(platform: Platform, folder: String, number: Int)
    suspend fun setSubtitlesOn(on: Boolean)
    suspend fun setGuideSeen()

    /** How loud the download [id] is in LUFS, or null if it was never measured. */
    suspend fun loudness(id: Long): Float?
    suspend fun setLoudness(id: Long, lufs: Float)

    /** Forgets the positions and the loudness of every download that is not in [ids]. */
    suspend fun keepOnly(ids: Set<Long>)
}
