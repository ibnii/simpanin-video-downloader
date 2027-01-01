package com.downloader.app.ui.update

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.update.AppRelease
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class UpdateViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun release(version: String) = AppRelease(version, null, emptyList(), AppRelease.Apk("https://github.com/a", 1, null))

    @Test
    fun sameVersionIsUpToDateAndNewerOneIsAvailable() = runTest(dispatcher) {
        var published = "1.1.0"
        val viewModel = UpdateViewModel("1.1.0", { release(published) }, { _, _ -> error("unused") })
        viewModel.check()
        advanceUntilIdle()
        assertEquals(UpdateStatus.UP_TO_DATE, viewModel.state.value.status)

        published = "1.2.0"
        viewModel.check()
        advanceUntilIdle()
        assertEquals(UpdateStatus.AVAILABLE, viewModel.state.value.status)
    }

    @Test
    fun failedCheckExplainsItselfAndCanBeRepeated() = runTest(dispatcher) {
        var online = false
        val viewModel = UpdateViewModel(
            "1.1.0",
            { if (online) release("1.1.0") else throw DownloadException(DownloadError.NO_INTERNET, "") },
            { _, _ -> error("unused") },
        )
        viewModel.check()
        advanceUntilIdle()
        assertEquals(UpdateStatus.FAILED, viewModel.state.value.status)
        assertTrue(viewModel.state.value.error!!.contains("internet"))

        online = true
        viewModel.check()
        advanceUntilIdle()
        assertEquals(UpdateStatus.UP_TO_DATE, viewModel.state.value.status)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun finishedDownloadOpensInstallerOnceAndIsReused() = runTest(dispatcher) {
        val gate = CompletableDeferred<File>()
        var downloads = 0
        val viewModel = UpdateViewModel("1.1.0", { release("1.2.0") }, { _, onProgress ->
            downloads++
            onProgress(40)
            gate.await()
        })
        viewModel.check()
        advanceUntilIdle()
        viewModel.download()
        viewModel.download()
        advanceUntilIdle()
        assertEquals(40, viewModel.state.value.progress)

        viewModel.check()
        assertEquals(UpdateStatus.AVAILABLE, viewModel.state.value.status)

        gate.complete(File("simpanin.apk"))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.openInstaller)
        viewModel.onInstallerOpened()
        assertFalse(viewModel.state.value.openInstaller)

        viewModel.download()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.openInstaller)
        assertEquals(1, downloads)
    }

    @Test
    fun failedRecheckKeepsTheUpdateThatWasFound() = runTest(dispatcher) {
        var online = true
        val viewModel = UpdateViewModel(
            "1.1.0",
            { if (online) release("1.2.0") else throw DownloadException(DownloadError.NO_INTERNET, "") },
            { _, _ -> File("simpanin.apk") },
        )
        viewModel.check()
        advanceUntilIdle()
        viewModel.download()
        advanceUntilIdle()

        online = false
        viewModel.check()
        assertEquals(UpdateStatus.AVAILABLE, viewModel.state.value.status)
        assertTrue(viewModel.state.value.isChecking)
        advanceUntilIdle()
        assertEquals(UpdateStatus.AVAILABLE, viewModel.state.value.status)
        assertEquals(File("simpanin.apk"), viewModel.state.value.downloaded)
        assertTrue(viewModel.state.value.error!!.contains("internet"))
        assertFalse(viewModel.state.value.isChecking)
    }

    @Test
    fun cancelledDownloadCanBeStartedAgain() = runTest(dispatcher) {
        var downloads = 0
        val viewModel = UpdateViewModel("1.1.0", { release("1.2.0") }, { _, onProgress ->
            onProgress(40)
            if (++downloads == 1) CompletableDeferred<File>().await() else File("simpanin.apk")
        })
        viewModel.check()
        advanceUntilIdle()
        viewModel.download()
        advanceUntilIdle()
        viewModel.cancelDownload()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isDownloading)
        assertNull(viewModel.state.value.progress)
        assertNull(viewModel.state.value.error)
        assertFalse(viewModel.state.value.openInstaller)

        viewModel.download()
        advanceUntilIdle()
        assertEquals(2, downloads)
        assertTrue(viewModel.state.value.openInstaller)
    }

    @Test
    fun updateWaitsForWifiWhenTheUserAsksForIt() = runTest(dispatcher) {
        var onWifi = false
        val viewModel = UpdateViewModel("1.1.0", { release("1.2.0") }, { _, _ -> File("simpanin.apk") }, mayDownload = { onWifi })
        viewModel.check()
        advanceUntilIdle()
        viewModel.download()
        advanceUntilIdle()
        assertNull(viewModel.state.value.downloaded)
        assertFalse(viewModel.state.value.isDownloading)
        assertTrue(viewModel.state.value.error.orEmpty().contains("Wi-Fi"))

        onWifi = true
        viewModel.download()
        advanceUntilIdle()
        assertEquals(File("simpanin.apk"), viewModel.state.value.downloaded)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun enteringTheAppOffersANewVersionUntilItIsTurnedDown() = runTest(dispatcher) {
        var time = 0L
        var checks = 0
        val viewModel = UpdateViewModel("1.1.0", { checks++; release("1.2.0") }, { _, _ -> error("unused") }, elapsedMs = { time })
        viewModel.checkOnEntry()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isOffered)

        viewModel.dismissOffer()
        time = 2 * 60 * 60_000
        viewModel.onLeave()
        time += 60_000
        viewModel.checkOnEntry()
        advanceUntilIdle()
        assertFalse("a look at another app is no new visit", viewModel.state.value.isOffered)
        assertEquals(1, checks)

        viewModel.onLeave()
        time += 2 * 60 * 60_000
        viewModel.checkOnEntry()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isOffered)
    }

    @Test
    fun nothingIsOfferedWithoutANewerVersionOrWithoutAFileForThisPhone() = runTest(dispatcher) {
        for (found in listOf(release("1.1.0"), release("1.2.0").copy(apk = null))) {
            val viewModel = UpdateViewModel("1.1.0", { found }, { _, _ -> error("unused") }, elapsedMs = { 0 })
            viewModel.checkOnEntry()
            advanceUntilIdle()
            assertFalse(viewModel.state.value.isOffered)
        }
        val viewModel = UpdateViewModel("1.1.0", { release("1.2.0") }, { _, _ -> error("unused") })
        viewModel.check()
        advanceUntilIdle()
        assertFalse("the page shows it itself", viewModel.state.value.isOffered)
    }

    @Test
    fun anUpdateAcceptedDuringACheckIsDownloadedAfterIt() = runTest(dispatcher) {
        var time = 0L
        var downloads = 0
        val viewModel = UpdateViewModel(
            "1.1.0", { release("1.2.0") }, { _, _ -> File("simpanin.apk").also { downloads++ } }, elapsedMs = { time },
        )
        viewModel.checkOnEntry()
        advanceUntilIdle()
        viewModel.onLeave()
        time += 2 * 60 * 60_000
        viewModel.checkOnEntry()
        assertTrue(viewModel.state.value.isChecking)
        viewModel.dismissOffer()
        viewModel.download()
        assertFalse(viewModel.state.value.isDownloading)
        advanceUntilIdle()

        assertEquals(1, downloads)
        assertTrue(viewModel.state.value.openInstaller)
        assertFalse("it was accepted already", viewModel.state.value.isOffered)

        viewModel.onInstallerOpened()
        viewModel.check()
        advanceUntilIdle()
        assertFalse("asked for once", viewModel.state.value.openInstaller)
    }

    @Test
    fun anAcceptedUpdateThatIsGoneIsNotDownloaded() = runTest(dispatcher) {
        var published = "1.2.0"
        val viewModel = UpdateViewModel("1.1.0", { release(published) }, { _, _ -> error("unused") })
        viewModel.check()
        advanceUntilIdle()
        published = "1.1.0"
        viewModel.check()
        viewModel.download()
        advanceUntilIdle()

        assertEquals(UpdateStatus.UP_TO_DATE, viewModel.state.value.status)
        assertFalse(viewModel.state.value.isDownloading)
    }

    @Test
    fun theReasonForNotDownloadingSurvivesTheCheckOfThePage() = runTest(dispatcher) {
        var hasWifi = false
        val viewModel = UpdateViewModel("1.1.0", { release("1.2.0") }, { _, _ -> error("unused") }, mayDownload = { hasWifi }, elapsedMs = { 0 })
        viewModel.checkOnEntry()
        advanceUntilIdle()
        viewModel.download()
        advanceUntilIdle()
        viewModel.check()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.error.orEmpty().contains("Wi-Fi"))

        hasWifi = true
        viewModel.check()
        advanceUntilIdle()
        assertEquals(null, viewModel.state.value.error)
    }
}
