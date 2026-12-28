package com.downloader.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.downloader.app.core.AppSettings
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadFolderSettingTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `turning the question down is remembered as an answer`() = runTest {
        val settings = DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") },
        )
        assertEquals(AppSettings(), settings.settings.first())

        settings.setDownloadFolder("content://tree/a")
        assertEquals(AppSettings(downloadFolder = "content://tree/a", isFolderAsked = true), settings.settings.first())

        settings.setDownloadFolder(null)
        assertEquals(AppSettings(downloadFolder = null, isFolderAsked = true), settings.settings.first())
    }

    @Test
    fun `fetching episodes ahead is off until it is chosen`() = runTest {
        val settings = DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") },
        )
        assertEquals(0, settings.settings.first().episodesAhead)
        for (count in listOf(3, 0)) {
            settings.setEpisodesAhead(count)
            assertEquals(count, settings.settings.first().episodesAhead)
        }
    }

    @Test
    fun `the subtitle answer can be taken back`() = runTest {
        val settings = DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "test.preferences_pb") },
        )
        for (answer in listOf(true, false, null)) {
            settings.setSubtitlesWithDub(answer)
            assertEquals(answer, settings.settings.first().subtitlesWithDub)
        }
    }
}
