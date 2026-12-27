package com.downloader.app.core

import kotlinx.coroutines.flow.Flow

/** How far a video was watched that is not finished yet. */
data class WatchProgress(val positionMs: Long, val durationMs: Long) {
    val fraction: Float get() = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

/** Remembers how far the user watched. */
interface PlaybackStore {
    /** Drama folder to the episode number it was left at. That episode may not be on the phone yet. */
    val lastEpisodes: Flow<Map<String, Int>>

    /** By download id. Left out are videos that are not started, finished, or last watched before durations were kept. */
    val progress: Flow<Map<Long, WatchProgress>>

    /** Whether to show the subtitles of videos that have them. */
    val subtitlesOn: Flow<Boolean>

    /** Where to continue the download [id], or 0. */
    suspend fun position(id: Long): Long
    suspend fun setPosition(id: Long, positionMs: Long, durationMs: Long)
    suspend fun setLastEpisode(folder: String, number: Int)
    suspend fun setSubtitlesOn(on: Boolean)

    /** Forgets the positions of every download that is not in [ids]. */
    suspend fun keepOnly(ids: Set<Long>)
}
