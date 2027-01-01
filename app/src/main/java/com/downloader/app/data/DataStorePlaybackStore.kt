package com.downloader.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.downloader.app.core.DramaWatch
import com.downloader.app.core.Platform
import com.downloader.app.core.PlaybackStore
import com.downloader.app.core.WatchHistory
import com.downloader.app.core.WatchProgress
import com.downloader.app.core.dramaKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.playbackDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "playback",
    corruptionHandler = startOverWhenCorrupt,
)

class DataStorePlaybackStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val now: () -> Long = System::currentTimeMillis,
) : PlaybackStore {

    constructor(context: Context) : this(context.applicationContext.playbackDataStore)

    private val saved = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val history: Flow<WatchHistory> = saved.map { preferences ->
        val keys = preferences.asMap().keys.map { it.name }
        fun namesAfter(prefix: String) = keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        WatchHistory(
            dramas = (namesAfter(LAST) + namesAfter(WATCHED)).distinct().associateWith { drama ->
                DramaWatch(
                    preferences[lastKey(drama)],
                    preferences[watchedKey(drama)].orEmpty().mapNotNullTo(mutableSetOf()) { it.toIntOrNull() },
                )
            },
            older = namesAfter(OLD_LAST).associateWith { folder ->
                val last = preferences[oldLastKey(folder)]
                DramaWatch(last, olderWatched(last))
            },
            openedAt = namesAfter(OPENED).associateWith { preferences[openedKey(it)] ?: 0L },
        )
    }.distinctUntilChanged()

    override val progress: Flow<Map<Long, WatchProgress>> = saved.map { preferences ->
        preferences.asMap().keys.mapNotNull { key ->
            val id = key.name.removePrefix(DURATION).takeIf { it != key.name }?.toLongOrNull() ?: return@mapNotNull null
            val duration = preferences[durationKey(id)]?.takeIf { it > 0 } ?: return@mapNotNull null
            preferences[positionKey(id)]?.let { id to WatchProgress(it, duration) }
        }.toMap()
    }.distinctUntilChanged()

    override val subtitlesOn: Flow<Boolean> = saved.map { it[SUBTITLES_ON] ?: true }.distinctUntilChanged()

    override val guideSeen: Flow<Boolean> = saved.map { it[GUIDE_SEEN] ?: false }.distinctUntilChanged()

    override suspend fun position(id: Long): Long = saved.first()[positionKey(id)] ?: 0L

    override suspend fun setPosition(id: Long, positionMs: Long, durationMs: Long) = write {
        if (positionMs > 0) {
            it[positionKey(id)] = positionMs
            it[durationKey(id)] = durationMs
        } else {
            it.remove(positionKey(id))
            it.remove(durationKey(id))
        }
    }

    override suspend fun setLastEpisode(platform: Platform, folder: String, number: Int) = write {
        it.takeOverOlder(platform, folder)
        it[lastKey(dramaKey(platform, folder))] = number
        it[openedKey(dramaKey(platform, folder))] = now()
    }

    override suspend fun addWatched(platform: Platform, folder: String, number: Int) = write {
        it.takeOverOlder(platform, folder)
        val key = watchedKey(dramaKey(platform, folder))
        it[key] = it[key].orEmpty() + number.toString()
    }

    /** The old entry stays, because a drama with the same title on another platform may still need it. */
    private fun MutablePreferences.takeOverOlder(platform: Platform, folder: String) {
        val drama = dramaKey(platform, folder)
        if (lastKey(drama) in this || watchedKey(drama) in this) return
        val last = this[oldLastKey(folder)] ?: return
        this[lastKey(drama)] = last
        this[watchedKey(drama)] = olderWatched(last).mapTo(mutableSetOf()) { it.toString() }
    }

    /** Every episode before the last one used to count as watched. */
    private fun olderWatched(last: Int?): Set<Int> = if (last == null) emptySet() else (1 until last).toSet()

    override suspend fun setSubtitlesOn(on: Boolean) = write { it[SUBTITLES_ON] = on }

    override suspend fun setGuideSeen() = write { it[GUIDE_SEEN] = true }

    override suspend fun loudness(id: Long): Float? = saved.first()[loudnessKey(id)]

    override suspend fun setLoudness(id: Long, lufs: Float) = write { it[loudnessKey(id)] = lufs }

    override suspend fun keepOnly(ids: Set<Long>) = write { preferences ->
        preferences.asMap().keys
            .filter { key -> PER_DOWNLOAD.any { key.name.startsWith(it) } }
            .filter { it.name.substringAfter(':').toLongOrNull() !in ids }
            .forEach { preferences.remove(it) }
    }

    /** Losing a position is not worth interrupting a video, for example when the storage is full. */
    private suspend fun write(change: (MutablePreferences) -> Unit) {
        try {
            dataStore.edit { change(it) }
        } catch (_: IOException) {
        }
    }

    private fun positionKey(id: Long) = longPreferencesKey("$POSITION$id")

    private fun durationKey(id: Long) = longPreferencesKey("$DURATION$id")

    /** By id alone: a file only gets another address by being copied as it is, and ids are never used again. */
    private fun loudnessKey(id: Long) = floatPreferencesKey("$LOUDNESS$id")

    private fun lastKey(drama: String) = intPreferencesKey("$LAST$drama")

    private fun watchedKey(drama: String) = stringSetPreferencesKey("$WATCHED$drama")

    private fun openedKey(drama: String) = longPreferencesKey("$OPENED$drama")

    private fun oldLastKey(folder: String) = intPreferencesKey("$OLD_LAST$folder")

    private companion object {
        const val POSITION = "position:"
        const val DURATION = "duration:"
        const val LOUDNESS = "loudness:"
        val PER_DOWNLOAD = listOf(POSITION, DURATION, LOUDNESS)
        const val LAST = "last:"
        const val WATCHED = "watched:"
        const val OPENED = "opened:"
        const val OLD_LAST = "episode:"
        val SUBTITLES_ON = booleanPreferencesKey("subtitles_on")
        val GUIDE_SEEN = booleanPreferencesKey("guide_seen")
    }
}
