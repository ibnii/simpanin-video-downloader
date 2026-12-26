package com.downloader.app.ui.status

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.EmptyState

@Composable
fun StatusScreen(
    container: AppContainer,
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
    onSavePreview: () -> Unit,
    onDismissPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (state.isSelectionMode) {
            SelectionTopBar(
                selectedCount = state.selectedUris.size,
                canSelectAll = state.visibleItems.isNotEmpty(),
                onSelectAll = onSelectAll,
                onClose = onClearSelection,
            )
        } else {
            Text(
                text = "Status WhatsApp",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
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
            !state.hasLoaded -> Unit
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
                                isSelectionMode = state.isSelectionMode,
                                onItemClick = onItemClick,
                                onItemLongClick = onItemLongClick,
                            )
                        }
                    }
                }

                if (state.isSelectionMode && state.selectedUris.isNotEmpty()) {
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
            item = item,
            isSaving = state.isSaving,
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
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        accounts.forEachIndexed { index, account ->
            SegmentedButton(
                selected = account == selected,
                onClick = { onSelect(account) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = accounts.size),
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
            val isSelected = filter == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(filter) },
                label = { Text(filter.label) },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    canSelectAll: Boolean,
    onSelectAll: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Tutup mode pilih",
            )
        }
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$selectedCount terpilih",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(end = 8.dp),
            )
            TextButton(
                onClick = onSelectAll,
                enabled = canSelectAll,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Pilih semua")
            }
        }
    }
}

@Composable
private fun SelectionBottomBar(
    count: Int,
    isSaving: Boolean,
    onSave: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider()
            Button(
                onClick = onSave,
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text("Simpan $count status")
            }
        }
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
            onSavePreview = {},
            onDismissPreview = {},
        )
    }
}
