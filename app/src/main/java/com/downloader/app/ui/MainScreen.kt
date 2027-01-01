package com.downloader.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import com.downloader.app.ui.audio.MiniPlayer
import com.downloader.app.ui.collection.CollectionScreen
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.LocalMessages
import com.downloader.app.ui.common.LocalNetworkWait
import com.downloader.app.ui.common.Messages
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

/** Below this height a bar at the bottom would leave too little of the screen. */
private const val RAIL_HEIGHT_DP = 480

/** Between the paste button on Unduh and the bottom edge, where no tab bar keeps them apart. */
private val DockMargin = 8.dp

@Composable
fun MainScreen(container: AppContainer, sharedText: String?, onSharedTextUsed: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var collectionPlatform by rememberSaveable { mutableStateOf<Platform?>(null) }
    // A new visit starts Koleksi from its first screen, without the search or drama left open there.
    var collectionVisit by rememberSaveable { mutableIntStateOf(0) }
    var settingsPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // The drama that Koleksi opens with. Not saved: after a rotation Koleksi itself knows what is open.
    var openDrama by remember { mutableStateOf<String?>(null) }
    // The tab that is choosing something. That needs the whole height, so the tabs step aside.
    var focusedTab by remember { mutableStateOf<Tab?>(null) }
    val isFocused = focusedTab == tab
    val onFocusChange: (Tab, Boolean) -> Unit = { item, isChoosing ->
        if (isChoosing) focusedTab = item else if (focusedTab == item) focusedTab = null
    }
    val open: (Tab) -> Unit = { target ->
        if (target != tab) focusedTab = null
        if (target != Tab.COLLECTION) openDrama = null
        tab = target
    }
    val onOpenCollection: (Platform?, String?) -> Unit = { platform, drama ->
        collectionPlatform = platform
        openDrama = drama
        collectionVisit++
        open(Tab.COLLECTION)
    }
    // A drama from Koleksi whose link is read again to choose more episodes.
    var openedLink by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val messages = remember { Messages(scope) }
    val showMessage: (String) -> Unit = { messages.show(it) }
    val networkWait by container.networkWait.collectAsStateWithLifecycle()
    val saved = rememberSaveableStateHolder()
    val active by remember {
        container.downloads.observeAll()
            .map { all -> all.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(0)
    LaunchedEffect(container) { container.storageFailures.collect { showMessage(SAVE_FAILED) } }
    LaunchedEffect(sharedText) { if (sharedText != null) open(Tab.HOME) }
    FolderQuestion(container, showMessage)
    val updates = rememberUpdateViewModel(container)
    val updateState by updates.state.collectAsStateWithLifecycle()
    val settings by container.loadedSettings.collectAsStateWithLifecycle()
    val links by container.links.pending.collectAsStateWithLifecycle()
    UpdatePrompt(
        updates, updateState,
        // A link that was just shared comes first, and so does the question about the folder.
        canShow = settings?.isFolderAsked == true && sharedText == null && links.isEmpty() && !isFocused && settingsPage != SettingsPage.UPDATE,
        onAccept = {
            settingsPage = SettingsPage.UPDATE
            open(Tab.SETTINGS)
        },
    )
    // Registered before the tabs, so their own handlers win.
    BackHandler(enabled = tab != Tab.HOME) { open(Tab.HOME) }
    val showTabs = !isFocused && !(tab == Tab.SETTINGS && settingsPage != null)
    val window = LocalConfiguration.current
    val isShort = window.screenHeightDp < RAIL_HEIGHT_DP && window.screenWidthDp > window.screenHeightDp
    // Selecting in the other tabs keeps the rail: without it the grid would get another width, and its columns would move.
    val showRail = isShort && (showTabs || isFocused && tab != Tab.HOME)
    val insets = if (isShort) {
        // The rail keeps its own side clear.
        val sides = if (showRail) WindowInsetsSides.End + WindowInsetsSides.Vertical else WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical
        WindowInsets.systemBars.union(WindowInsets.displayCutout).only(sides)
    } else {
        ScaffoldDefaults.contentWindowInsets
    }
    val dockMargin = if (showRail && tab == Tab.HOME) DockMargin else 0.dp
    val badges = buildMap<Tab, TabBadge> {
        linkBadge(links)?.let { put(Tab.HOME, it) }
        if (active > 0) put(Tab.DOWNLOADS, TabBadge(active, "$active unduhan aktif"))
    }
    val onSelect: (Tab) -> Unit = { item ->
        if (tab == item) {
            collectionPlatform = null
            openDrama = null
            collectionVisit++
            settingsPage = null
        }
        open(item)
    }

    CompositionLocalProvider(LocalMessages provides messages, LocalNetworkWait provides networkWait) {
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (showRail) NavRail(tab, badges, onSelect)
            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = insets,
                snackbarHost = {
                    // Keeps the paste button on Home free.
                    SnackbarHost(messages.host, Modifier.padding(bottom = if (tab == Tab.HOME && showTabs) 72.dp + dockMargin else 0.dp))
                },
                bottomBar = {
                    if (showTabs && isShort) {
                        MiniPlayer(Modifier.windowInsetsPadding(insets.only(WindowInsetsSides.End + WindowInsetsSides.Bottom)).padding(bottom = 8.dp))
                    } else if (showTabs) {
                        Column {
                            MiniPlayer()
                            NavBar(tab, badges, onSelect, hasDock = tab == Tab.HOME)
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
                        top = if (tab == Tab.COLLECTION || tab == Tab.HOME && isFocused) 0.dp else padding.calculateTopPadding(),
                        end = padding.calculateEndPadding(direction),
                        bottom = if (showTabs) 0.dp else bottom,
                    ),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // The tabs float, so each screen runs behind them and keeps its own last item clear.
                    CompositionLocalProvider(LocalBottomBarSpace provides if (showTabs) bottom + dockMargin else 0.dp) {
                        Box(Modifier.widthIn(max = 640.dp)) {
                            saved.SaveableStateProvider(tab) {
                                when (tab) {
                                    Tab.HOME -> HomeScreen(
                                        container = container,
                                        sharedText = sharedText ?: openedLink,
                                        onSharedTextUsed = { if (sharedText != null) onSharedTextUsed() else openedLink = null },
                                        onOpenDownloads = { open(Tab.DOWNLOADS) },
                                        onOpenCollection = { onOpenCollection(it, null) },
                                        onOpenDrama = { onOpenCollection(null, it) },
                                        onFocusChange = { onFocusChange(Tab.HOME, it) },
                                        showMessage = showMessage,
                                        modifier = modifier,
                                    )
                                    Tab.COLLECTION -> key(collectionVisit) {
                                        CollectionScreen(
                                            container = container,
                                            platform = collectionPlatform,
                                            openDrama = openDrama,
                                            onPlatformChange = { collectionPlatform = it },
                                            onOpenHome = { open(Tab.HOME) },
                                            onOpenLink = {
                                                openedLink = it
                                                open(Tab.HOME)
                                            },
                                            onFocusChange = { onFocusChange(Tab.COLLECTION, it) },
                                            showMessage = showMessage,
                                            modifier = modifier,
                                        )
                                    }
                                    Tab.STATUS -> StatusScreen(container, { onFocusChange(Tab.STATUS, it) }, showMessage, modifier)
                                    Tab.DOWNLOADS -> DownloadsScreen(container, { open(Tab.HOME) }, showMessage, modifier)
                                    Tab.SETTINGS -> SettingsScreen(container, settingsPage, { settingsPage = it }, showMessage, modifier)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
