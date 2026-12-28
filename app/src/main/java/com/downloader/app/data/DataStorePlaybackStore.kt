package com.downloader.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.downloader.app.core.PlaybackStore
import com.downloader.app.core.WatchProgress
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

class DataStorePlaybackStore internal constructor(private val dataStore: DataStore<Preferences>) : PlaybackStore {

    constructor(context: Context) : this(context.applicationContext.playbackDataStore)

    private val saved = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val lastEpisodes: Flow<Map<String, Int>> = saved.map { preferences ->
        preferences.asMap().entries
            .filter { it.key.name.startsWith(EPISODE) }
            .associate { it.key.name.removePrefix(EPISODE) to it.value as Int }
    }.distinctUntilChanged()

    override val progress: Flow<Map<Long, WatchProgress>> = saved.map { preferences ->
        preferences.asMap().keys.mapNotNull { key ->
            val id = key.name.removePrefix(DURATION).takeIf { it != key.name }?.toLongOrNull() ?: return@mapNotNull null
            val duration = preferences[durationKey(id)]?.takeIf { it > 0 } ?: return@mapNotNull null
            preferences[positionKey(id)]?.let { id to WatchProgress(it, duration) }
        }.toMap()
    }.distinctUntilChanged()

    override val subtitlesOn: Flow<Boolean> = saved.map { it[SUBTITLES_ON] ?: true }.distinctUntilChanged()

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

    override suspend fun setLastEpisode(folder: String, number: Int) = write {
        it[intPreferencesKey(EPISODE + folder)] = number
    }

    override suspend fun setSubtitlesOn(on: Boolean) = write { it[SUBTITLES_ON] = on }

    override suspend fun keepOnly(ids: Set<Long>) = write { preferences ->
        preferences.asMap().keys
            .filter { it.name.startsWith(POSITION) || it.name.startsWith(DURATION) }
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

    private companion object {
        const val POSITION = "position:"
        const val DURATION = "duration:"
        const val EPISODE = "episode:"
        val SUBTITLES_ON = booleanPreferencesKey("subtitles_on")
    }
}
