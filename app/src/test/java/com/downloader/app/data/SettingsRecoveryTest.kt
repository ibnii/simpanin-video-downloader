package com.downloader.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.downloader.app.core.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRecoveryTest {
    @Test
    fun `settings that could not be read at first arrive later`() = runTest {
        var reads = 0
        val store = object : DataStore<Preferences> {
            override val data = flow {
                if (reads++ == 0) throw IOException("busy")
                emit(preferencesOf(stringPreferencesKey("theme") to "DARK"))
            }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = error("Not used")
        }

        val themes = DataStoreSettingsRepository(store).settings.map { it.theme }.take(2).toList()

        assertEquals(listOf(ThemeMode.SYSTEM, ThemeMode.DARK), themes)
    }
}
