package com.downloader.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CorruptFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** The bytes are fixed because some random ones can be read as an empty file. */
    private fun TestScope.corruptDataStore() =
        File(folder.root, "test.preferences_pb").let { file ->
            file.writeBytes(ByteArray(64) { 0xFF.toByte() })
            PreferenceDataStoreFactory.create(corruptionHandler = startOverWhenCorrupt, scope = backgroundScope) { file }
        }

    @Test
    fun `settings can be saved again after their file was damaged`() = runTest {
        val repository = DataStoreSettingsRepository(corruptDataStore())
        assertFalse(repository.settings.first().isFolderAsked)

        repository.setDownloadFolder(null)
        assertTrue(repository.settings.first().isFolderAsked)
    }

    @Test
    fun `positions can be saved again after their file was damaged`() = runTest {
        val store = DataStorePlaybackStore(corruptDataStore())
        assertEquals(0, store.position(1))

        store.setPosition(1, 5_000, 60_000)
        assertEquals(5_000, store.position(1))
    }
}
