package com.downloader.app.ui.home

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.core.AppSettings
import com.downloader.app.ui.common.deleteFailedMessage
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.download.LinkState
import com.downloader.app.ui.downloads.DownloadListItem
import com.downloader.app.ui.episodes.EpisodePicker
import com.downloader.app.ui.episodes.EpisodeProgress
import com.downloader.app.ui.episodes.LanguageDialog
import com.downloader.app.ui.episodes.episodeProgress
import com.downloader.app.ui.folder.privateFilesHint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    container: AppContainer,
    sharedText: String?,
    onSharedTextUsed: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenCollection: (Platform?) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                HomeViewModel(container.links, container.settings, enqueueDownloads = { container.manager.enqueue(it) })
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pending by container.links.pending.collectAsStateWithLifecycle()
    val videos by container.links.videos.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val overview by remember {
        container.downloads.observeAll().map(::homeOverview).distinctUntilChanged().flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(null)
    val context = LocalContext.current

    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            viewModel.submit(sharedText)
            onSharedTextUsed()
        }
    }
    LaunchedEffect(state.pendingMessage) {
        val message = state.pendingMessage ?: return@LaunchedEffect
        viewModel.onMessageConsumed()
        showMessage(message)
    }
    AskForNotificationsOnce(isNeeded = pending.isNotEmpty())
    KeepScreenOn(pending.any { it.state == LinkState.Reading })

    val choice = state.choice
    DisposableEffect(choice != null) {
        onFocusChange(choice != null)
        onDispose { onFocusChange(false) }
    }
    BackHandler(enabled = choice != null || state.isTyping) {
        if (choice != null) viewModel.closeChoice() else viewModel.toggleTyping()
    }

    when (val media = choice?.media) {
        is ResolvedMedia.Series -> {
            val progress by remember(media.platform, media.collectionId) {
                container.downloads.observeAll()
                    .map { episodeProgress(it, media.platform, media.collectionId) }
                    .distinctUntilChanged()
                    .flowOn(Dispatchers.Default)
            }.collectAsStateWithLifecycle(EpisodeProgress())
            EpisodePicker(
                series = media,
                progress = progress,
                saveToGallery = choice.saveToGallery,
                privateHint = privateFilesHint(settings.downloadFolder),
                onSaveToGalleryChange = viewModel::setSaveToGallery,
                onDownload = viewModel::enqueueEpisodes,
                onClose = viewModel::closeChoice,
                modifier = modifier,
            )
            choice.language?.let { LanguageDialog(it.question, viewModel::answerLanguage, viewModel::dismissLanguage) }
        }
        is ResolvedMedia.Gallery -> GalleryPicker(
            media = media,
            selectedIndices = choice.selectedIndices,
            saveToGallery = choice.saveToGallery,
            privateHint = privateFilesHint(settings.downloadFolder),
            isEnqueuing = state.isEnqueuing,
            onToggleItem = viewModel::toggleItem,
            onToggleAll = viewModel::toggleAllItems,
            onSaveToGalleryChange = viewModel::setSaveToGallery,
            onDownload = viewModel::enqueueItems,
            onClose = viewModel::closeChoice,
            modifier = modifier.statusBarsPadding(),
        )
        is ResolvedMedia.Single, null -> {
            val launch = { block: suspend () -> Unit -> container.scope.launch { block() }; Unit }
            HomeContent(
                state = state,
                pending = pending,
                overview = overview,
                videos = videos,
                preferredHeight = settings.preferredHeight,
                actions = HomeActions(
                    onPaste = { viewModel.paste(readClipboardText(context)) },
                    onOpenDefaults = { viewModel.openSheet(HomeSheet.Defaults) },
                    onToggleTyping = viewModel::toggleTyping,
                    onLinkInputChange = viewModel::onLinkInputChange,
                    onSubmit = { viewModel.submit(state.linkInput) },
                    onChoose = viewModel::openChoice,
                    onRetryLink = container.links::retry,
                    onRemoveLink = container.links::remove,
                    onChangeQuality = { viewModel.openSheet(HomeSheet.Quality(it)) },
                    onCancel = { launch { container.manager.cancel(listOf(it)) } },
                    onRetry = { launch { container.manager.retry(it) } },
                    onDelete = { id ->
                        launch {
                            try {
                                container.manager.delete(id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                showMessage(deleteFailedMessage(1))
                            }
                        }
                    },
                    onOpenDownloads = onOpenDownloads,
                    onOpenCollection = onOpenCollection,
                ),
                modifier = modifier,
            )
        }
    }

    when (val sheet = state.sheet) {
        HomeSheet.Defaults -> DefaultsSheet(
            settings = settings,
            onHeightChange = { container.scope.launch { container.settings.setPreferredHeight(it) } },
            onGalleryChange = { platform, on -> container.scope.launch { container.settings.setSaveToGallery(platform, on) } },
            onDismiss = viewModel::closeSheet,
        )
        is HomeSheet.Quality -> {
            val media = videos[sheet.downloadId]
            val selector = overview?.running
                ?.firstNotNullOfOrNull { (it as? DownloadListItem.Record)?.record?.takeIf { record -> record.id == sheet.downloadId } }
                ?.spec?.selector
            val current = media?.options?.firstOrNull { it.selector == selector }
            if (media != null && current != null) {
                QualitySheet(media, current, { viewModel.changeQuality(sheet.downloadId, it) }, viewModel::closeSheet)
            } else {
                // Finished or canceled while the sheet was open.
                LaunchedEffect(sheet) { viewModel.closeSheet() }
            }
        }
        null -> Unit
    }
}

@Composable
private fun AskForNotificationsOnce(isNeeded: Boolean) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(isNeeded) {
        if (!isNeeded || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val prefs = context.getSharedPreferences(HOME_PREFS, Context.MODE_PRIVATE)
        val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false)) {
            prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
            launcher.launch(permission)
        }
    }
}

@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        if (enabled) view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private fun readClipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

private const val HOME_PREFS = "home_prefs"
private const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
