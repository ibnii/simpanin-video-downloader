package com.downloader.app.ui.status

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.MediaKind
import com.downloader.app.core.StatusItem
import com.downloader.app.core.ThemeMode
import com.downloader.app.core.WhatsAppAccount
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.BottomActions
import com.downloader.app.ui.common.ChoiceChip
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.EmptyState
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SelectionBar
import kotlinx.coroutines.delay

/** Below this height, as in landscape, a bar at the bottom would leave almost nothing for the statuses. */
internal const val COMPACT_HEIGHT_DP = 480

@Composable
fun StatusScreen(
    container: AppContainer,
    onFocusChange: (Boolean) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: StatusViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                StatusViewModel(
                    statusSource = container.statuses,
                    settingsRepository = container.settings,
                    enqueuer = StatusEnqueuer { specs -> container.manager.enqueue(specs) },
                    downloads = container.library.records,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let(viewModel::onFolderPicked)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        showMessage(message)
        viewModel.consumeMessage()
    }

    DisposableEffect(state.isSelectionMode) {
        onFocusChange(state.isSelectionMode)
        onDispose { onFocusChange(false) }
    }

    BackHandler(enabled = state.isSelectionMode) {
        viewModel.clearSelection()
    }

    StatusContent(
        state = state,
        onSelectAccount = viewModel::selectAccount,
        onRequestAccess = {
            val account = state.selectedAccount ?: return@StatusContent
            try {
                folderPicker.launch(container.statuses.accessIntent(account))
            } catch (_: ActivityNotFoundException) {
                showMessage("Pemilih folder tidak tersedia di perangkat ini.")
            }
        },
        onRefresh = { viewModel.refresh(fromPull = true) },
        onSelectFilter = viewModel::selectFilter,
        onItemClick = viewModel::onItemClick,
        onItemLongClick = viewModel::onItemLongClick,
        onSelectAll = viewModel::selectAll,
        onClearSelection = viewModel::clearSelection,
        onSaveSelected = viewModel::saveSelected,
        onPreviewChange = viewModel::onPreviewChange,
        onSavePreview = viewModel::savePreview,
        onDismissPreview = viewModel::closePreview,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusContent(
    state: StatusUiState,
    onSelectAccount: (WhatsAppAccount) -> Unit,
    onRequestAccess: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFilter: (StatusFilter) -> Unit,
    onItemClick: (StatusItem) -> Unit,
    onItemLongClick: (StatusItem) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onSaveSelected: () -> Unit,
    onPreviewChange: (StatusItem) -> Unit,
    onSavePreview: () -> Unit,
    onDismissPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCompact = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP
    Column(modifier = modifier.fillMaxSize()) {
        if (state.isSelectionMode) {
            SelectionBar(
                count = state.selectedUris.size,
                onClose = onClearSelection,
                onSelectAll = onSelectAll.takeIf { state.canSelectMore },
            ) {
                if (isCompact) {
                    ActionButton("Simpan", onSaveSelected, Modifier.padding(horizontal = 8.dp), enabled = !state.isSaving)
                }
            }
        } else {
            ScreenTitle("Status WhatsApp") {
                if (state.hasAccess && state.visibleItems.isNotEmpty()) TextButton(onSelectAll) { Text("Pilih semua") }
            }
        }

        if (!state.isSelectionMode && state.installedAccounts.size > 1) {
            AccountSwitcher(
                accounts = state.installedAccounts,
                selected = state.selectedAccount,
                onSelect = onSelectAccount,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
            )
        }

        when {
            !state.hasLoaded -> Loading()
            state.installedAccounts.isEmpty() -> {
                ScrollableEmptyState(
                    title = "WhatsApp belum terpasang",
                    body = "Pasang WhatsApp atau WA Business untuk melihat dan menyimpan status di sini.",
                )
            }
            !state.hasAccess -> {
                ScrollableEmptyState(
                    title = "Izinkan akses ke folder status",
                    body = "Di layar berikutnya, tekan Gunakan folder ini lalu Izinkan. Cukup sekali.",
                    actionLabel = "Buka folder",
                    onAction = onRequestAccess,
                )
            }
            else -> {
                FilterRow(
                    selected = state.filter,
                    onSelect = onSelectFilter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp),
                )

                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when {
                        state.items.isEmpty() -> {
                            ScrollableEmptyState(
                                title = "Belum ada status",
                                body = "Hanya status yang sudah dibuka di WhatsApp yang muncul di sini. Tarik ke bawah untuk memuat ulang.",
                            )
                        }
                        state.visibleItems.isEmpty() -> {
                            ScrollableEmptyState(
                                title = "Tidak ada status ${state.filter.label.lowercase()}",
                                body = "Coba ganti filter untuk melihat status lainnya.",
                            )
                        }
                        else -> {
                            StatusGrid(
                                items = state.visibleItems,
                                selectedUris = state.selectedUris,
                                saveStateOf = state::saveState,
                                isSelectionMode = state.isSelectionMode,
                                onItemClick = onItemClick,
                                onItemLongClick = onItemLongClick,
                            )
                        }
                    }
                }

                if (state.isSelectionMode && !isCompact) {
                    SelectionBottomBar(
                        count = state.selectedUris.size,
                        isSaving = state.isSaving,
                        onSave = onSaveSelected,
                    )
                }
            }
        }
    }

    state.previewItem?.let { item ->
        StatusPreviewDialog(
            items = state.visibleItems,
            item = item,
            saveState = state.saveState(item),
            isSaving = state.isSaving,
            error = state.previewError,
            onItemChange = onPreviewChange,
            onSave = onSavePreview,
            onDismiss = onDismissPreview,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSwitcher(
    accounts: List<WhatsAppAccount>,
    selected: WhatsAppAccount?,
    onSelect: (WhatsAppAccount) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        accounts.forEachIndexed { index, account ->
            SegmentedButton(
                selected = account == selected,
                onClick = { onSelect(account) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = accounts.size),
                colors = SegmentedButtonDefaults.colors(
                    activeBorderColor = colors.controlBorder,
                    inactiveContainerColor = colors.control,
                    inactiveBorderColor = colors.controlBorder,
                ),
                label = {
                    Text(
                        text = if (account == WhatsAppAccount.PERSONAL) "WhatsApp" else "WA Business",
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterRow(
    selected: StatusFilter,
    onSelect: (StatusFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        StatusFilter.entries.forEach { filter ->
            ChoiceChip(filter.label, selected = filter == selected, onClick = { onSelect(filter) })
        }
    }
}

@Composable
private fun ScrollableEmptyState(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        EmptyState(
            icon = R.drawable.ic_status,
            title = title,
            body = body,
            actionLabel = actionLabel,
            onAction = onAction,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = screenHeight),
        )
    }
}

/** Waits a moment, because the statuses are usually there before an indicator would be noticed. */
@Composable
private fun Loading() {
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        isVisible = true
    }
    if (isVisible) {
        Box(
            Modifier.fillMaxSize().padding(bottom = LocalBottomBarSpace.current),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = "Memuat status" })
        }
    }
}

@Composable
private fun SelectionBottomBar(
    count: Int,
    isSaving: Boolean,
    onSave: () -> Unit,
) {
    BottomActions {
        ActionButton("Simpan $count status", onSave, Modifier.fillMaxWidth(), enabled = !isSaving)
    }
}

@Preview(showBackground = true)
@Composable
private fun StatusContentPermissionPreview() {
    DownloaderTheme(ThemeMode.LIGHT) {
        StatusContent(
            state = StatusUiState(
                installedAccounts = listOf(WhatsAppAccount.PERSONAL, WhatsAppAccount.BUSINESS),
                selectedAccount = WhatsAppAccount.PERSONAL,
                hasAccess = false,
                hasLoaded = true,
            ),
            onSelectAccount = {},
            onRequestAccess = {},
            onRefresh = {},
            onSelectFilter = {},
            onItemClick = {},
            onItemLongClick = {},
            onSelectAll = {},
            onClearSelection = {},
            onSaveSelected = {},
            onPreviewChange = {},
            onSavePreview = {},
            onDismissPreview = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StatusContentSelectionPreview() {
    val sampleItems = listOf(
        StatusItem("content://status/1", "1.jpg", MediaKind.IMAGE, 3L, 120_000L),
        StatusItem("content://status/2", "2.mp4", MediaKind.VIDEO, 2L, 2_400_000L),
        StatusItem("content://status/3", "3.jpg", MediaKind.IMAGE, 1L, 95_000L),
    )
    DownloaderTheme(ThemeMode.LIGHT) {
        StatusContent(
            state = StatusUiState(
                installedAccounts = listOf(WhatsAppAccount.PERSONAL),
                selectedAccount = WhatsAppAccount.PERSONAL,
                hasAccess = true,
                items = sampleItems,
                savedUris = setOf("content://status/2", "content://status/3"),
                selectedUris = setOf("content://status/1", "content://status/2"),
                isSelectionMode = true,
                hasLoaded = true,
            ),
            onSelectAccount = {},
            onRequestAccess = {},
            onRefresh = {},
            onSelectFilter = {},
            onItemClick = {},
            onItemLongClick = {},
            onSelectAll = {},
            onClearSelection = {},
            onSaveSelected = {},
            onPreviewChange = {},
            onSavePreview = {},
            onDismissPreview = {},
        )
    }
}
