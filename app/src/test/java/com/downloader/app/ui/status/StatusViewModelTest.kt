package com.downloader.app.ui.status

import android.content.Intent
import android.net.Uri
import com.downloader.app.core.AppSettings
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.StatusItem
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.SubtitleStyle
import com.downloader.app.core.ThemeMode
import com.downloader.app.core.WhatsAppAccount
import com.downloader.app.core.WhatsAppStatusSource
import com.downloader.app.ui.common.message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatusViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    private val photo1 = StatusItem("content://s/1", "1.jpg", MediaKind.IMAGE, 30L, 1000L)
    private val video1 = StatusItem("content://s/2", "2.mp4", MediaKind.VIDEO, 20L, 2000L)
    private val photo2 = StatusItem("content://s/3", "3.jpg", MediaKind.IMAGE, 10L, 3000L)
    private val downloads = MutableStateFlow<List<DownloadRecord>>(emptyList())

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun selectsSingleInstalledAccountAndFiltersByKind() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.BUSINESS),
            access = setOf(WhatsAppAccount.BUSINESS),
            items = mapOf(WhatsAppAccount.BUSINESS to listOf(photo1, video1, photo2)),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), FakeEnqueuer(), downloads, dispatcher)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(WhatsAppAccount.BUSINESS), viewModel.state.value.installedAccounts)
        assertEquals(WhatsAppAccount.BUSINESS, viewModel.state.value.selectedAccount)
        assertEquals(listOf(photo1, video1, photo2), viewModel.state.value.visibleItems)

        viewModel.selectFilter(StatusFilter.PHOTO)
        assertEquals(listOf(photo1, photo2), viewModel.state.value.visibleItems)

        viewModel.selectFilter(StatusFilter.VIDEO)
        assertEquals(listOf(video1), viewModel.state.value.visibleItems)

        viewModel.selectFilter(StatusFilter.ALL)
        assertEquals(listOf(photo1, video1, photo2), viewModel.state.value.visibleItems)
    }

    @Test
    fun longClickEntersSelectionModeAndTogglingLastItemExits() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1, video1)),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), FakeEnqueuer(), downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.onItemLongClick(photo1)
        assertTrue(viewModel.state.value.isSelectionMode)
        assertEquals(setOf(photo1.uri), viewModel.state.value.selectedUris)

        viewModel.onItemClick(video1)
        assertEquals(setOf(photo1.uri, video1.uri), viewModel.state.value.selectedUris)

        viewModel.onItemClick(photo1)
        assertEquals(setOf(video1.uri), viewModel.state.value.selectedUris)
        assertTrue(viewModel.state.value.isSelectionMode)

        viewModel.onItemClick(video1)
        assertTrue(viewModel.state.value.selectedUris.isEmpty())
        assertFalse(viewModel.state.value.isSelectionMode)
    }

    @Test
    fun selectAllRespectsCurrentFilterAndClearSelectionResets() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1, video1, photo2)),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), FakeEnqueuer(), downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.selectFilter(StatusFilter.PHOTO)
        viewModel.selectAll()
        assertTrue(viewModel.state.value.isSelectionMode)
        assertEquals(setOf(photo1.uri, photo2.uri), viewModel.state.value.selectedUris)

        viewModel.clearSelection()
        assertFalse(viewModel.state.value.isSelectionMode)
        assertTrue(viewModel.state.value.selectedUris.isEmpty())
    }

    @Test
    fun saveSelectedEnqueuesWithGallerySettingAndExitsSelectionMode() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1, video1)),
        )
        val settings = FakeSettingsRepository(AppSettings(galleryPlatforms = emptySet()))
        val enqueuer = FakeEnqueuer()
        val viewModel = StatusViewModel(source, settings, enqueuer, downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.onItemLongClick(photo1)
        viewModel.onItemClick(video1)
        viewModel.saveSelected()
        advanceUntilIdle()

        assertEquals(2, enqueuer.enqueued.size)
        assertTrue(enqueuer.enqueued.all { it.platform == Platform.WHATSAPP && !it.toGallery })
        assertEquals(listOf(photo1.uri, video1.uri), enqueuer.enqueued.map { it.sourceUrl })
        assertFalse(viewModel.state.value.isSelectionMode)
        assertTrue(viewModel.state.value.selectedUris.isEmpty())
        assertEquals("Menyimpan 2 status", viewModel.state.value.message)
    }

    @Test
    fun savePreviewEnqueuesSingleItemAndMarksItInTheOpenPreview() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1)),
        )
        val enqueuer = FakeEnqueuer()
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), enqueuer, downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.onItemClick(photo1)
        assertEquals(photo1, viewModel.state.value.previewItem)

        viewModel.savePreview()
        advanceUntilIdle()

        assertEquals(1, enqueuer.enqueued.size)
        assertTrue(enqueuer.enqueued.single().toGallery)
        assertEquals(photo1, viewModel.state.value.previewItem)
        assertEquals(SaveState.SAVING, viewModel.state.value.saveState(photo1))
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun swipingThePreviewChangesWhatIsSaved() = runTest(dispatcher) {
        val enqueuer = FakeEnqueuer()
        val viewModel = loadedViewModel(enqueuer)

        viewModel.onItemClick(photo1)
        viewModel.onPreviewChange(video1)
        viewModel.savePreview()
        advanceUntilIdle()
        assertEquals(listOf(video1.uri), enqueuer.enqueued.map { it.sourceUrl })

        viewModel.closePreview()
        viewModel.onPreviewChange(photo2)
        assertNull(viewModel.state.value.previewItem)
    }

    @Test
    fun failedSaveShowsInThePreviewUntilItIsSwiped() = runTest(dispatcher) {
        val viewModel = loadedViewModel(FakeEnqueuer(error = DownloadException(DownloadError.STORAGE_FULL, "full")))

        viewModel.onItemClick(photo1)
        viewModel.savePreview()
        advanceUntilIdle()
        assertEquals(DownloadError.STORAGE_FULL.message(), viewModel.state.value.previewError)
        assertNull(viewModel.state.value.message)
        assertTrue(viewModel.state.value.savedUris.isEmpty())

        viewModel.onPreviewChange(video1)
        assertNull(viewModel.state.value.previewError)
    }

    @Test
    fun previewStaysOnItsStatusWhenTheListChangesAndClosesWhenItIsGone() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(video1)),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), FakeEnqueuer(), downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        viewModel.onItemClick(video1)

        source.items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1, video1))
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(video1, viewModel.state.value.previewItem)

        source.items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1))
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.state.value.previewItem)
    }

    @Test
    fun switchingAccountIsNotLoadedUntilItsStatusesAreRead() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL, WhatsAppAccount.BUSINESS),
            access = setOf(WhatsAppAccount.PERSONAL, WhatsAppAccount.BUSINESS),
            items = mapOf(WhatsAppAccount.BUSINESS to listOf(video1)),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), FakeEnqueuer(), downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.hasLoaded)

        viewModel.selectAccount(WhatsAppAccount.BUSINESS)
        assertFalse(viewModel.state.value.hasLoaded)

        advanceUntilIdle()
        assertTrue(viewModel.state.value.hasLoaded)
        assertTrue(viewModel.state.value.hasAccess)
    }

    @Test
    fun switchingAccountClearsSelectionAndLoadsNewItems() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL, WhatsAppAccount.BUSINESS),
            access = setOf(WhatsAppAccount.PERSONAL, WhatsAppAccount.BUSINESS),
            items = mapOf(
                WhatsAppAccount.PERSONAL to listOf(photo1),
                WhatsAppAccount.BUSINESS to listOf(video1),
            ),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), FakeEnqueuer(), downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.onItemLongClick(photo1)
        viewModel.selectAccount(WhatsAppAccount.BUSINESS)
        advanceUntilIdle()

        assertEquals(WhatsAppAccount.BUSINESS, viewModel.state.value.selectedAccount)
        assertFalse(viewModel.state.value.isSelectionMode)
        assertTrue(viewModel.state.value.selectedUris.isEmpty())
        assertEquals(listOf(video1), viewModel.state.value.items)
    }

    @Test
    fun refreshPrunesRemovedItemsFromSelectionAndPreview() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1, video1)),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), FakeEnqueuer(), downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.onItemLongClick(photo1)
        viewModel.onItemClick(video1)

        source.items = mapOf(WhatsAppAccount.PERSONAL to listOf(video1))
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(setOf(video1.uri), viewModel.state.value.selectedUris)
        assertTrue(viewModel.state.value.isSelectionMode)
    }

    @Test
    fun saveErrorSurfacesDownloadErrorMessage() = runTest(dispatcher) {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1)),
        )
        val enqueuer = FakeEnqueuer(error = DownloadException(DownloadError.STORAGE_FULL, "full"))
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), enqueuer, downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.onItemLongClick(photo1)
        viewModel.saveSelected()
        advanceUntilIdle()

        assertEquals(DownloadError.STORAGE_FULL.message(), viewModel.state.value.message)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun statusUris_countOnlyWhatsAppAndKeepSavedApartFromOnTheirWay() {
        val records = DownloadStatus.entries.map { status ->
            record(photo1.copy(uri = "content://s/$status"), status)
        }
        val other = record(photo2, DownloadStatus.DONE).let { it.copy(spec = it.spec.copy(platform = Platform.INSTAGRAM)) }

        assertEquals(
            setOf("content://s/DONE"),
            savedStatusUris(records + other),
        )
        assertEquals(
            setOf("content://s/QUEUED", "content://s/RUNNING"),
            savingStatusUris(records + other),
        )
        assertTrue(savedStatusUris(listOf(record(photo1, DownloadStatus.DONE).copy(media = null))).isEmpty())
    }

    @Test
    fun savedMarksFollowTheDownloads() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        assertTrue(viewModel.state.value.savedUris.isEmpty())

        downloads.value = listOf(record(photo1, DownloadStatus.QUEUED))
        advanceUntilIdle()
        assertEquals(SaveState.SAVING, viewModel.state.value.saveState(photo1))

        downloads.value = listOf(record(photo1, DownloadStatus.DONE))
        advanceUntilIdle()
        assertEquals(SaveState.SAVED, viewModel.state.value.saveState(photo1))
        assertTrue(viewModel.state.value.savingUris.isEmpty())

        // Not started here, so its failure is not told here either.
        downloads.value = listOf(record(photo1, DownloadStatus.FAILED))
        advanceUntilIdle()
        assertEquals(SaveState.NONE, viewModel.state.value.saveState(photo1))
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun downloadThatFailsLaterShowsItsReasonInTheOpenPreview() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.onItemClick(photo1)
        viewModel.savePreview()
        advanceUntilIdle()
        downloads.value = listOf(record(photo1, DownloadStatus.RUNNING))
        advanceUntilIdle()
        assertNull(viewModel.state.value.previewError)

        downloads.value = listOf(record(photo1, DownloadStatus.FAILED).copy(error = DownloadError.STORAGE_FULL))
        advanceUntilIdle()

        assertEquals(DownloadError.STORAGE_FULL.message(), viewModel.state.value.previewError)
        assertEquals(SaveState.NONE, viewModel.state.value.saveState(photo1))
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun downloadThatFailsLaterShowsMessageOnceOutsideThePreview() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.onItemLongClick(photo1)
        viewModel.saveSelected()
        advanceUntilIdle()
        viewModel.consumeMessage()

        val failed = record(photo1, DownloadStatus.FAILED).copy(error = DownloadError.NOT_FOUND)
        downloads.value = listOf(failed)
        advanceUntilIdle()
        assertEquals(
            "${failed.spec.title} gagal disimpan. ${DownloadError.NOT_FOUND.message()}",
            viewModel.state.value.message,
        )

        viewModel.consumeMessage()
        downloads.value = listOf(failed, record(video1, DownloadStatus.DONE).copy(id = 9L))
        advanceUntilIdle()
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun selectAllLeavesSavedOnesOutButTheyCanBePickedByHand() = runTest(dispatcher) {
        downloads.value = listOf(record(photo1, DownloadStatus.DONE))
        val enqueuer = FakeEnqueuer()
        val viewModel = loadedViewModel(enqueuer)

        viewModel.selectAll()
        assertEquals(setOf(video1.uri, photo2.uri), viewModel.state.value.selectedUris)

        assertFalse(viewModel.state.value.canSelectMore)

        viewModel.onItemClick(photo1)
        viewModel.onItemClick(video1)
        assertTrue(viewModel.state.value.canSelectMore)
        viewModel.selectAll()
        viewModel.saveSelected()
        advanceUntilIdle()
        assertEquals(listOf(photo1.uri, video1.uri, photo2.uri), enqueuer.enqueued.map { it.sourceUrl })
    }

    @Test
    fun selectAllShowsMessageWhenEverythingVisibleIsSaved() = runTest(dispatcher) {
        downloads.value = listOf(record(photo1, DownloadStatus.DONE), record(photo2, DownloadStatus.RUNNING))
        val viewModel = loadedViewModel()

        viewModel.selectFilter(StatusFilter.PHOTO)
        viewModel.selectAll()

        assertFalse(viewModel.state.value.isSelectionMode)
        assertTrue(viewModel.state.value.selectedUris.isEmpty())
        assertEquals(StatusViewModel.ALL_SAVED_MESSAGE, viewModel.state.value.message)
    }

    @Test
    fun changingFilterDropsHiddenItemsFromSelection() = runTest(dispatcher) {
        val enqueuer = FakeEnqueuer()
        val viewModel = loadedViewModel(enqueuer)
        viewModel.selectAll()

        viewModel.selectFilter(StatusFilter.VIDEO)
        assertEquals(setOf(video1.uri), viewModel.state.value.selectedUris)
        assertTrue(viewModel.state.value.isSelectionMode)

        viewModel.selectFilter(StatusFilter.ALL)
        assertEquals(setOf(video1.uri), viewModel.state.value.selectedUris)

        viewModel.saveSelected()
        advanceUntilIdle()
        assertEquals(listOf(video1.uri), enqueuer.enqueued.map { it.sourceUrl })
    }

    @Test
    fun changingFilterLeavesSelectionModeWhenNothingIsLeft() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.onItemLongClick(photo1)

        viewModel.selectFilter(StatusFilter.VIDEO)

        assertFalse(viewModel.state.value.isSelectionMode)
        assertTrue(viewModel.state.value.selectedUris.isEmpty())
    }

    @Test
    fun fastSecondTapDoesNotEnqueueTwice() = runTest(dispatcher) {
        val enqueuer = FakeEnqueuer()
        val viewModel = loadedViewModel(enqueuer)

        viewModel.onItemClick(photo1)
        viewModel.savePreview()
        viewModel.savePreview()
        advanceUntilIdle()
        viewModel.savePreview()
        advanceUntilIdle()
        assertEquals(listOf(photo1.uri), enqueuer.enqueued.map { it.sourceUrl })

        viewModel.onItemLongClick(video1)
        viewModel.saveSelected()
        viewModel.saveSelected()
        advanceUntilIdle()
        viewModel.saveSelected()
        advanceUntilIdle()
        assertEquals(listOf(photo1.uri, video1.uri), enqueuer.enqueued.map { it.sourceUrl })
    }

    /** Shows [photo1], [video1] and [photo2]. */
    private fun TestScope.loadedViewModel(enqueuer: StatusEnqueuer = FakeEnqueuer()): StatusViewModel {
        val source = FakeWhatsAppStatusSource(
            installed = setOf(WhatsAppAccount.PERSONAL),
            access = setOf(WhatsAppAccount.PERSONAL),
            items = mapOf(WhatsAppAccount.PERSONAL to listOf(photo1, video1, photo2)),
        )
        val viewModel = StatusViewModel(source, FakeSettingsRepository(), enqueuer, downloads, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        return viewModel
    }

    private val savedFile = StoredMedia(
        "content://saved/1", true, 1000L, "image/jpeg", MediaMeta(Platform.WHATSAPP, MediaKind.IMAGE, null, "1", "jpg"),
    )

    private fun record(item: StatusItem, status: DownloadStatus) = DownloadRecord(
        id = 1L,
        spec = DownloadSpecs.status(item, toGallery = true),
        status = status,
        progress = null,
        error = null,
        media = if (status == DownloadStatus.DONE) savedFile else null,
        createdAt = 0L,
    )

    private class FakeWhatsAppStatusSource(
        var installed: Set<WhatsAppAccount>,
        var access: Set<WhatsAppAccount>,
        var items: Map<WhatsAppAccount, List<StatusItem>>,
    ) : WhatsAppStatusSource {
        override fun isInstalled(account: WhatsAppAccount): Boolean = account in installed
        override fun accessIntent(account: WhatsAppAccount): Intent = error("Unused in JVM test")
        override fun grantAccess(account: WhatsAppAccount, folder: Uri): Boolean = false
        override fun hasAccess(account: WhatsAppAccount): Boolean = account in access
        override suspend fun list(account: WhatsAppAccount): List<StatusItem> = items[account].orEmpty()
    }

    private class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
        private val flow = MutableStateFlow(initial)
        override val settings: Flow<AppSettings> = flow
        override suspend fun setSaveToGallery(platform: Platform, enabled: Boolean) = Unit
        override suspend fun setAskQuality(enabled: Boolean) = Unit
        override suspend fun setPreferredHeight(platforms: Set<Platform>, height: Int) = Unit
        override suspend fun setWifiOnly(enabled: Boolean) = Unit
        override suspend fun setTheme(theme: ThemeMode) = Unit
        override suspend fun setDownloadFolder(folder: String?) = Unit
        override suspend fun setSubtitlesWithDub(value: Boolean?) = Unit
        override suspend fun setSubtitleStyle(style: SubtitleStyle) = Unit
        override suspend fun setEpisodesAhead(count: Int) = Unit
    }

    private class FakeEnqueuer(private val error: Throwable? = null) : StatusEnqueuer {
        val enqueued = mutableListOf<DownloadSpec>()

        /** Counts ids from 1. */
        override suspend fun enqueue(specs: List<DownloadSpec>): List<Long> {
            error?.let { throw it }
            return specs.map {
                enqueued += it
                enqueued.size.toLong()
            }
        }
    }
}
