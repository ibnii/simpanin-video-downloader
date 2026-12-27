package com.downloader.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.downloader.app.core.SubtitleColor
import com.downloader.app.core.SubtitleFont
import com.downloader.app.core.SubtitleStyle
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SubtitleStyleSettingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.dataStore() =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") }

    @Test
    fun `every part of the style is kept, also having no background`() = runTest {
        val settings = DataStoreSettingsRepository(dataStore())
        assertEquals(SubtitleStyle(), settings.settings.first().subtitleStyle)
        for (background in listOf(SubtitleColor.BLUE, SubtitleColor(0xFF0A1B2C), null)) {
            val style = SubtitleStyle(40, 24, SubtitleColor.YELLOW, background, SubtitleFont.SERIF)
            settings.setSubtitleStyle(style)
            assertEquals(style, settings.settings.first().subtitleStyle)
        }
    }

    @Test
    fun `a preset is saved by the name earlier versions used`() = runTest {
        val store = dataStore()
        DataStoreSettingsRepository(store).setSubtitleStyle(SubtitleStyle(textColor = SubtitleColor.CYAN))
        val saved = store.data.first()
        assertEquals("CYAN", saved[stringPreferencesKey("subtitle_color")])
        assertEquals("BLACK", saved[stringPreferencesKey("subtitle_background")])
    }

    @Test
    fun `values this version does not know fall back`() = runTest {
        val store = dataStore()
        store.edit {
            it[intPreferencesKey("subtitle_position")] = 500
            it[intPreferencesKey("subtitle_size")] = 1
            it[stringPreferencesKey("subtitle_color")] = "PLAID"
            it[stringPreferencesKey("subtitle_background")] = "PLAID"
            it[stringPreferencesKey("subtitle_font")] = "PLAID"
        }
        assertEquals(
            SubtitleStyle(position = SubtitleStyle.POSITIONS.last, textSize = SubtitleStyle.SIZES.first),
            DataStoreSettingsRepository(store).settings.first().subtitleStyle,
        )
    }
}
