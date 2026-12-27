package com.downloader.app.core

import kotlinx.coroutines.flow.Flow

/** Remembers how far the user watched. */
interface PlaybackStore {
    /** Drama folder to the episode number it was left at. That episode may not be on the phone yet. */
    val lastEpisodes: Flow<Map<String, Int>>

    /** Where to continue the download [id], or 0. */
    suspend fun position(id: Long): Long
    suspend fun setPosition(id: Long, positionMs: Long)
    suspend fun setLastEpisode(folder: String, number: Int)

    /** Forgets the positions of every download that is not in [ids]. */
    suspend fun keepOnly(ids: Set<Long>)
}
