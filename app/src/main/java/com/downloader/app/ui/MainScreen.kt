package com.downloader.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import com.downloader.app.ui.collection.CollectionScreen
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.downloads.DownloadsScreen
import com.downloader.app.ui.home.HomeScreen
import com.downloader.app.ui.settings.SettingsScreen
import com.downloader.app.ui.status.StatusScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private enum class Tab(val label: String, @DrawableRes val icon: Int) {
    HOME("Unduh", R.drawable.ic_download),
    COLLECTION("Koleksi", R.drawable.ic_collection),
    STATUS("Status", R.drawable.ic_status),
    DOWNLOADS("Riwayat", R.drawable.ic_history),
    SETTINGS("Pengaturan", R.drawable.ic_settings),
}

@Composable
fun MainScreen(container: AppContainer, sharedText: String?, onSharedTextUsed: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var collectionPlatform by rememberSaveable { mutableStateOf<Platform?>(null) }
    var updateOpen by rememberSaveable { mutableStateOf(false) }
    // Choosing what to download needs the whole height, so the tabs step aside.
    var homeFocused by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saved = rememberSaveableStateHolder()
    val active by remember {
        container.downloads.observeAll()
            .map { all -> all.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(0)
    val showMessage: (String) -> Unit = { text ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }
    LaunchedEffect(sharedText) { if (sharedText != null) tab = Tab.HOME }
    // Registered before the tabs, so their own handlers win.
    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }
    val showTabs = !(tab == Tab.HOME && homeFocused) && !(tab == Tab.SETTINGS && updateOpen)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showTabs) NavigationBar(containerColor = LocalAppColors.current.navigationBar) {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = {
                            if (tab == item) {
                                collectionPlatform = null
                                updateOpen = false
                            }
                            tab = item
                        },
                        icon = {
                            BadgedBox({ if (item == Tab.DOWNLOADS && active > 0) Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ) { Text("$active") } }) {
                                Icon(painterResource(item.icon), null)
                            }
                        },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize()
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 640.dp)) {
                saved.SaveableStateProvider(tab) {
                    when (tab) {
                        Tab.HOME -> HomeScreen(
                            container = container,
                            sharedText = sharedText,
                            onSharedTextUsed = onSharedTextUsed,
                            onOpenDownloads = { tab = Tab.DOWNLOADS },
                            onOpenCollection = { platform ->
                                collectionPlatform = platform
                                tab = Tab.COLLECTION
                            },
                            onFocusChange = { homeFocused = it },
                            showMessage = showMessage,
                            modifier = modifier,
                        )
                        Tab.COLLECTION -> CollectionScreen(
                            container, collectionPlatform, { collectionPlatform = it }, showMessage, modifier,
                        )
                        Tab.STATUS -> StatusScreen(container, showMessage, modifier)
                        Tab.DOWNLOADS -> DownloadsScreen(container, showMessage, modifier)
                        Tab.SETTINGS -> SettingsScreen(container, updateOpen, { updateOpen = it }, showMessage, modifier)
                    }
                }
            }
        }
    }
}
