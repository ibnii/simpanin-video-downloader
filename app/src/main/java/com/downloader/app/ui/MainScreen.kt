package com.downloader.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import com.downloader.app.ui.audio.MiniPlayer
import com.downloader.app.ui.collection.CollectionScreen
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.SAVE_FAILED
import com.downloader.app.ui.downloads.DownloadsScreen
import com.downloader.app.ui.folder.FolderQuestion
import com.downloader.app.ui.home.HomeScreen
import com.downloader.app.ui.settings.SettingsPage
import com.downloader.app.ui.settings.SettingsScreen
import com.downloader.app.ui.status.StatusScreen
import com.downloader.app.ui.update.UpdatePrompt
import com.downloader.app.ui.update.rememberUpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun MainScreen(container: AppContainer, sharedText: String?, onSharedTextUsed: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var collectionPlatform by rememberSaveable { mutableStateOf<Platform?>(null) }
    // A new visit starts Koleksi from its first screen, without the search or drama left open there.
    var collectionVisit by rememberSaveable { mutableIntStateOf(0) }
    var settingsPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // Choosing what to download needs the whole height, so the tabs step aside.
    var homeFocused by remember { mutableStateOf(false) }
    // A drama from Koleksi whose link is read again to choose more episodes.
    var openedLink by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saved = rememberSaveableStateHolder()
    val active by remember {
        container.downloads.observeAll()
            .map { all -> all.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(0)
    val showMessage: (String) -> Unit = { text ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }
    LaunchedEffect(container) { container.storageFailures.collect { showMessage(SAVE_FAILED) } }
    LaunchedEffect(sharedText) { if (sharedText != null) tab = Tab.HOME }
    FolderQuestion(container, showMessage)
    val updates = rememberUpdateViewModel(container)
    val updateState by updates.state.collectAsStateWithLifecycle()
    val settings by container.loadedSettings.collectAsStateWithLifecycle()
    val links by container.links.pending.collectAsStateWithLifecycle()
    UpdatePrompt(
        updates, updateState,
        // A link that was just shared comes first, and so does the question about the folder.
        canShow = settings?.isFolderAsked == true && sharedText == null && links.isEmpty() && !homeFocused && settingsPage != SettingsPage.UPDATE,
        onAccept = {
            settingsPage = SettingsPage.UPDATE
            tab = Tab.SETTINGS
        },
    )
    // Registered before the tabs, so their own handlers win.
    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }
    val showTabs = !(tab == Tab.HOME && homeFocused) && !(tab == Tab.SETTINGS && settingsPage != null)

    Scaffold(
        snackbarHost = {
            // Keeps the paste button on Home free.
            SnackbarHost(snackbar, Modifier.padding(bottom = if (tab == Tab.HOME && showTabs) 72.dp else 0.dp))
        },
        bottomBar = {
            if (showTabs) {
                Column {
                    MiniPlayer()
                    NavBar(selected = tab, activeDownloads = active, hasDock = tab == Tab.HOME, onSelect = { item ->
                        if (tab == item) {
                            collectionPlatform = null
                            collectionVisit++
                            settingsPage = null
                        }
                        tab = item
                    })
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize()
        val direction = LocalLayoutDirection.current
        val bottom = padding.calculateBottomPadding()
        Box(
            Modifier.fillMaxSize().padding(
                start = padding.calculateStartPadding(direction),
                // Koleksi and the pickers on Home draw behind the status bar themselves.
                top = if (tab == Tab.COLLECTION || tab == Tab.HOME && homeFocused) 0.dp else padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction),
                bottom = if (showTabs) 0.dp else bottom,
            ),
            contentAlignment = Alignment.TopCenter,
        ) {
            // The tabs float, so each screen runs behind them and keeps its own last item clear.
            CompositionLocalProvider(LocalBottomBarSpace provides if (showTabs) bottom else 0.dp) {
                Box(Modifier.widthIn(max = 640.dp)) {
                    saved.SaveableStateProvider(tab) {
                        when (tab) {
                            Tab.HOME -> HomeScreen(
                                container = container,
                                sharedText = sharedText ?: openedLink,
                                onSharedTextUsed = { if (sharedText != null) onSharedTextUsed() else openedLink = null },
                                onOpenDownloads = { tab = Tab.DOWNLOADS },
                                onOpenCollection = { platform ->
                                    collectionPlatform = platform
                                    collectionVisit++
                                    tab = Tab.COLLECTION
                                },
                                onFocusChange = { homeFocused = it },
                                showMessage = showMessage,
                                modifier = modifier,
                            )
                            Tab.COLLECTION -> key(collectionVisit) {
                                CollectionScreen(
                                    container = container,
                                    platform = collectionPlatform,
                                    onPlatformChange = { collectionPlatform = it },
                                    onOpenHome = { tab = Tab.HOME },
                                    onOpenLink = {
                                        openedLink = it
                                        tab = Tab.HOME
                                    },
                                    showMessage = showMessage,
                                    modifier = modifier,
                                )
                            }
                            Tab.STATUS -> StatusScreen(container, showMessage, modifier)
                            Tab.DOWNLOADS -> DownloadsScreen(container, { tab = Tab.HOME }, showMessage, modifier)
                            Tab.SETTINGS -> SettingsScreen(container, settingsPage, { settingsPage = it }, showMessage, modifier)
                        }
                    }
                }
            }
        }
    }
}
