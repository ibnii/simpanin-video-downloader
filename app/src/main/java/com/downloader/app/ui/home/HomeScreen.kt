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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.Platform
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.isIn
import com.downloader.app.download.LinkState
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.common.LocalMessages
import com.downloader.app.ui.common.deleteFailedMessage
import com.downloader.app.ui.downloads.DownloadListItem
import com.downloader.app.ui.downloads.rememberDownloadsViewModel
import com.downloader.app.ui.episodes.EpisodePicker
import com.downloader.app.ui.episodes.EpisodeProgress
import com.downloader.app.ui.episodes.LanguageDialog
import com.downloader.app.ui.episodes.episodeProgress
import com.downloader.app.ui.folder.privateFilesHint
import com.downloader.app.ui.playlist.PlaylistPicker
import com.downloader.app.ui.playlist.playlistProgress
import com.downloader.app.ui.report.ReportDialog
import com.downloader.app.ui.report.reportSubject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    container: AppContainer,
    sharedText: String?,
    onSharedTextUsed: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenCollection: (Platform?) -> Unit,
    onOpenDrama: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                HomeViewModel(container.links, container.settings, enqueueDownloads = { container.manager.enqueue(it) }, records = container.library::current)
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pending by container.links.pending.collectAsStateWithLifecycle()
    val videos by container.links.videos.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val overview by remember {
        container.library.records.conflate().map(::homeOverview).distinctUntilChanged().flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(null)
    val context = LocalContext.current
    val messages = LocalMessages.current
    // Opens files the way Koleksi does, including the check that they are still there.
    val files = rememberDownloadsViewModel(container, showMessage)
    // The failed link whose report is open.
    var reported by rememberSaveable { mutableStateOf<Long?>(null) }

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
    // The quality of a video is asked in a sheet over the list; the other pickers take the whole screen.
    val isPicking = choice != null && choice.media !is ResolvedMedia.Single
    DisposableEffect(isPicking) {
        onFocusChange(isPicking)
        onDispose { onFocusChange(false) }
    }
    BackHandler(enabled = isPicking || state.isTyping) {
        if (isPicking) viewModel.closeChoice() else viewModel.toggleTyping()
    }

    when (val media = choice?.media) {
        is ResolvedMedia.Series -> {
            val progress by remember(media.platform, media.collectionId) {
                container.library.records
                    .conflate()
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
        is ResolvedMedia.Playlist -> {
            val progress by remember {
                container.library.records.conflate().map(::playlistProgress).distinctUntilChanged().flowOn(Dispatchers.Default)
            }.collectAsStateWithLifecycle(emptyMap())
            choice.suggested?.let { suggested ->
                PlaylistPicker(
                    playlist = media,
                    progress = progress,
                    suggested = suggested,
                    saveToGallery = choice.saveToGallery,
                    privateHint = privateFilesHint(settings.downloadFolder),
                    isEnqueuing = state.isEnqueuing,
                    onSaveToGalleryChange = viewModel::setSaveToGallery,
                    onDownload = viewModel::enqueueVideos,
                    onClose = viewModel::closeChoice,
                    modifier = modifier.statusBarsPadding(),
                )
            }
        }
        is ResolvedMedia.Gallery -> {
            val known = rememberKnownFiles(container, media)
            GalleryPicker(
                media = media,
                selectedIndices = choice.selectedIndices,
                saveToGallery = choice.saveToGallery,
                privateHint = privateFilesHint(settings.downloadFolder),
                isEnqueuing = state.isEnqueuing,
                known = known,
                onOpenKnown = {
                    val saved = known.mapNotNull { it.media }
                    // With parts left to download, the picker is still here when the user comes back.
                    if (media.items.all { item -> known.any { it.media != null && it.selector == item.selector } }) {
                        viewModel.closeChoice()
                        container.removeLinkIfHere(choice.linkId, saved)
                    }
                    if (saved.size == 1) files.openMedia(saved.single()) else onOpenCollection(media.platform)
                },
                onToggleItem = viewModel::toggleItem,
                onToggleAll = viewModel::toggleAllItems,
                onSaveToGalleryChange = viewModel::setSaveToGallery,
                onDownload = viewModel::enqueueItems,
                onClose = viewModel::closeChoice,
                modifier = modifier.statusBarsPadding(),
            )
        }
        is ResolvedMedia.Single, null -> {
            val actions = remember(viewModel, files, container, context, messages, onOpenDownloads, onOpenCollection, onOpenDrama, showMessage) {
                val launch = { block: suspend () -> Unit -> container.scope.launch { block() }; Unit }
                HomeActions(
                    onPaste = { viewModel.paste(readClipboardText(context)) },
                    onToggleTyping = viewModel::toggleTyping,
                    onLinkInputChange = viewModel::onLinkInputChange,
                    onSubmit = { viewModel.submit(viewModel.state.value.linkInput) },
                    onChoose = viewModel::openChoice,
                    onRetryLink = container.links::retry,
                    onRemoveLink = container.links::remove,
                    onReport = { reported = it },
                    onChangeQuality = viewModel::openQuality,
                    onCancel = { id ->
                        launch {
                            container.manager.cancel(listOf(id))
                            // It can have finished just before, and then nothing was canceled.
                            if (container.downloads.get(id)?.status == DownloadStatus.CANCELED) {
                                messages?.show("Unduhan dibatalkan", "Unduh lagi") { launch { container.manager.retry(listOf(id)) } }
                            }
                        }
                    },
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
                    onOpenEntry = { entry ->
                        when (entry) {
                            is CollectionEntry.Drama -> onOpenDrama(entry.key)
                            is CollectionEntry.File -> entry.record.media?.let(files::openMedia)
                        }
                    },
                )
            }
            HomeContent(
                state = state,
                pending = pending,
                overview = overview,
                videos = videos,
                actions = actions,
                modifier = modifier,
            )
        }
    }

    if (choice?.media is ResolvedMedia.Single && choice.suggested != null) {
        DownloadSheet(
            choice.media, choice.suggested, freeBytes(container), rememberKnownFiles(container, choice.media),
            onDownload = viewModel::downloadVideo,
            onOpen = { file ->
                viewModel.closeChoice()
                // Having only the audio, the user may still come back for the video.
                if (file.meta.kind == choice.suggested.kind) container.removeLinkIfHere(choice.linkId, listOf(file))
                files.openMedia(file)
            },
            onDismiss = viewModel::closeChoice,
        )
    }
    val failed = pending.firstOrNull { it.id == reported }
    val failure = failed?.state as? LinkState.Failed
    if (failure != null) {
        ReportDialog(container, reportSubject(failed.link, failure.error), { failure.detail }, { reported = null }, showMessage)
    }
    state.qualityOf?.let { downloadId ->
        val media = videos[downloadId]
        val selector = overview?.running
            ?.firstNotNullOfOrNull { (it as? DownloadListItem.Record)?.record?.takeIf { record -> record.id == downloadId } }
            ?.spec?.selector
        val current = media?.options?.firstOrNull { selector != null && it.isIn(selector) }
        if (media != null && current != null) {
            QualitySheet(media, current, freeBytes(container), { viewModel.changeQuality(downloadId, it) }, viewModel::closeQuality)
        } else if (overview != null) {
            // Finished or canceled while the sheet was open.
            LaunchedEffect(downloadId) { viewModel.closeQuality() }
        }
    }
}

/** A link whose [files] the user has asks for nothing anymore. It stays when one of them turns out to be gone. */
private fun AppContainer.removeLinkIfHere(linkId: Long, files: List<StoredMedia>) {
    scope.launch {
        val areHere = try {
            withContext(Dispatchers.IO) { files.all { storage.exists(it) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (areHere) links.remove(linkId)
    }
}

@Composable
private fun rememberKnownFiles(container: AppContainer, media: ResolvedMedia): List<KnownFile> = remember(container, media) {
    container.library.records.conflate().map { knownFiles(it, media) }.distinctUntilChanged().flowOn(Dispatchers.Default)
}.collectAsStateWithLifecycle(emptyList()).value

/** Null until it is known. */
@Composable
private fun freeBytes(container: AppContainer): Long? = produceState<Long?>(null) { value = container.freeBytes() }.value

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
