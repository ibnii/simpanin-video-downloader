package com.downloader.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.downloader.app.core.PlaybackStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.playbackDataStore: DataStore<Preferences> by preferencesDataStore(name = "playback")

class DataStorePlaybackStore internal constructor(private val dataStore: DataStore<Preferences>) : PlaybackStore {

    constructor(context: Context) : this(context.applicationContext.playbackDataStore)

    private val saved = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val lastEpisodes: Flow<Map<String, Int>> = saved.map { preferences ->
        preferences.asMap().entries
            .filter { it.key.name.startsWith(EPISODE) }
            .associate { it.key.name.removePrefix(EPISODE) to it.value as Int }
    }.distinctUntilChanged()

    override suspend fun position(id: Long): Long = saved.first()[positionKey(id)] ?: 0L

    override suspend fun setPosition(id: Long, positionMs: Long) = write {
        if (positionMs > 0) it[positionKey(id)] = positionMs else it.remove(positionKey(id))
    }

    override suspend fun setLastEpisode(folder: String, number: Int) = write {
        it[intPreferencesKey(EPISODE + folder)] = number
    }

    override suspend fun keepOnly(ids: Set<Long>) = write { preferences ->
        preferences.asMap().keys
            .filter { it.name.startsWith(POSITION) && it.name.removePrefix(POSITION).toLongOrNull() !in ids }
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

    private companion object {
        const val POSITION = "position:"
        const val EPISODE = "episode:"
    }
}
