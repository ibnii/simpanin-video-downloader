package com.downloader.app.ui.home

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.core.DownloadError
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.QualityOption
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.message
import com.downloader.app.ui.episodes.EpisodePicker

@Composable
fun HomeScreen(
    container: AppContainer,
    sharedText: String?,
    onSharedTextUsed: () -> Unit,
    onOpenDownloads: () -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    resolveLink = { link -> container.resolve(link) },
                    settings = container.settings,
                    enqueueDownloads = { specs -> container.manager.enqueue(specs) },
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    val requestNotificationOnce: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val prefs = context.getSharedPreferences(HOME_PREFS, Context.MODE_PRIVATE)
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false)) {
                prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val isResolving = state.phase is HomePhase.Resolving
    DisposableEffect(view, isResolving) {
        if (isResolving) view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            viewModel.submitText(sharedText)
            onSharedTextUsed()
        }
    }

    LaunchedEffect(state.pendingMessage, state.shouldOpenDownloads) {
        val message = state.pendingMessage
        val openDownloads = state.shouldOpenDownloads
        if (message != null || openDownloads) {
            viewModel.onEffectsConsumed()
            if (message != null) showMessage(message)
            if (openDownloads) onOpenDownloads()
        }
    }

    BackHandler(enabled = state.phase !is HomePhase.Idle) {
        if (state.phase is HomePhase.Resolving) viewModel.cancelResolve() else viewModel.reset()
    }

    val readySeries = (state.phase as? HomePhase.Ready)?.takeIf { it.media is ResolvedMedia.Series }
    if (readySeries != null) {
        EpisodePicker(
            series = readySeries.media as ResolvedMedia.Series,
            saveToGallery = readySeries.saveToGallery,
            onSaveToGalleryChange = viewModel::setSaveToGallery,
            onDownload = { episodes ->
                requestNotificationOnce()
                viewModel.enqueueSeries(episodes)
            },
            onClose = viewModel::reset,
            modifier = modifier,
        )
        return
    }

    HomeContent(
        state = state,
        onLinkInputChange = viewModel::onLinkInputChange,
        onClearInput = viewModel::clearLinkInput,
        onPasteClick = { viewModel.pasteFromClipboard(readClipboardText(context)) },
        onSubmit = { viewModel.submitText(state.linkInput) },
        onCancelResolve = viewModel::cancelResolve,
        onRetry = viewModel::retry,
        onReset = viewModel::reset,
        onSelectQuality = viewModel::selectQuality,
        onToggleGalleryItem = viewModel::toggleGalleryItem,
        onToggleAllGalleryItems = viewModel::toggleAllGalleryItems,
        onSaveToGalleryChange = viewModel::setSaveToGallery,
        onDownload = {
            requestNotificationOnce()
            viewModel.enqueueCurrent()
        },
        modifier = modifier,
    )
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    onLinkInputChange: (String) -> Unit,
    onClearInput: () -> Unit,
    onPasteClick: () -> Unit,
    onSubmit: () -> Unit,
    onCancelResolve: () -> Unit,
    onRetry: () -> Unit,
    onReset: () -> Unit,
    onSelectQuality: (QualityOption) -> Unit,
    onToggleGalleryItem: (Int) -> Unit,
    onToggleAllGalleryItems: () -> Unit,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val phase = state.phase) {
        HomePhase.Idle -> IdleContent(
            linkInput = state.linkInput,
            inputError = state.inputError,
            onLinkInputChange = onLinkInputChange,
            onClearInput = onClearInput,
            onPasteClick = onPasteClick,
            onSubmit = onSubmit,
            modifier = modifier,
        )
        is HomePhase.Resolving -> ResolvingContent(
            phase = phase,
            onCancel = onCancelResolve,
            modifier = modifier,
        )
        is HomePhase.Failed -> FailedContent(
            error = phase.error,
            onRetry = onRetry,
            onBack = onReset,
            modifier = modifier,
        )
        is HomePhase.Ready -> when (val media = phase.media) {
            is ResolvedMedia.Single -> SingleResultContent(
                media = media,
                selectedOption = phase.selectedOption,
                saveToGallery = phase.saveToGallery,
                isEnqueuing = state.isEnqueuing,
                onSelectOption = onSelectQuality,
                onSaveToGalleryChange = onSaveToGalleryChange,
                onDownload = onDownload,
                onClose = onReset,
                modifier = modifier,
            )
            is ResolvedMedia.Gallery -> GalleryResultContent(
                media = media,
                selectedIndices = phase.selectedGalleryIndices,
                saveToGallery = phase.saveToGallery,
                isEnqueuing = state.isEnqueuing,
                onToggleItem = onToggleGalleryItem,
                onToggleAll = onToggleAllGalleryItems,
                onSaveToGalleryChange = onSaveToGalleryChange,
                onDownload = onDownload,
                onClose = onReset,
                modifier = modifier,
            )
            is ResolvedMedia.Series -> Unit
        }
    }
}

@Composable
private fun IdleContent(
    linkInput: String,
    inputError: String?,
    onLinkInputChange: (String) -> Unit,
    onClearInput: () -> Unit,
    onPasteClick: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Unduh", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = linkInput,
            onValueChange = onLinkInputChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("https://...") },
            isError = inputError != null,
            supportingText = inputError?.let { errorText -> { Text(errorText) } },
            trailingIcon = if (linkInput.isNotEmpty()) {
                {
                    IconButton(onClick = onClearInput) {
                        Icon(Icons.Default.Close, contentDescription = "Hapus link")
                    }
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        )
        val hasText = linkInput.isNotBlank()
        Button(
            onClick = if (hasText) onSubmit else onPasteClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            if (!hasText) {
                Icon(painterResource(R.drawable.ic_paste), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(if (hasText) "Cari" else "Tempel link")
        }
        Text(
            text = "YouTube, TikTok, PineDrama, Instagram",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ResolvingContent(
    phase: HomePhase.Resolving,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(16.dp)) {
        Text("Unduh", style = MaterialTheme.typography.headlineSmall)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            CircularProgressIndicator()
            Text(
                text = "Memproses ${phase.link.platform.label}...",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            if (phase.showYouTubeHint) {
                Text(
                    text = "YouTube bisa butuh sampai 30 detik saat pertama kali.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Batal")
            }
        }
    }
}

@Composable
private fun FailedContent(
    error: DownloadError,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(16.dp)) {
        Text("Unduh", style = MaterialTheme.typography.headlineSmall)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = error.message(),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Coba lagi")
            }
            TextButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Kembali")
            }
        }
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

@Preview(showBackground = true)
@Composable
private fun HomeIdlePreview() {
    DownloaderTheme(ThemeMode.LIGHT) {
        HomeContent(
            state = HomeUiState(),
            onLinkInputChange = {},
            onClearInput = {},
            onPasteClick = {},
            onSubmit = {},
            onCancelResolve = {},
            onRetry = {},
            onReset = {},
            onSelectQuality = {},
            onToggleGalleryItem = {},
            onToggleAllGalleryItems = {},
            onSaveToGalleryChange = {},
            onDownload = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeResolvingPreview() {
    DownloaderTheme(ThemeMode.LIGHT) {
        HomeContent(
            state = HomeUiState(
                phase = HomePhase.Resolving(
                    link = ParsedLink("https://www.youtube.com/watch?v=abc", Platform.YOUTUBE),
                    showYouTubeHint = true,
                ),
            ),
            onLinkInputChange = {},
            onClearInput = {},
            onPasteClick = {},
            onSubmit = {},
            onCancelResolve = {},
            onRetry = {},
            onReset = {},
            onSelectQuality = {},
            onToggleGalleryItem = {},
            onToggleAllGalleryItems = {},
            onSaveToGalleryChange = {},
            onDownload = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeSinglePreview() {
    val options = listOf(
        QualityOption("video:1080", "1080p", MediaKind.VIDEO, 1080),
        QualityOption("video:720", "720p", MediaKind.VIDEO, 720),
        QualityOption("audio:mp3", "Audio MP3", MediaKind.AUDIO, null),
    )
    DownloaderTheme(ThemeMode.LIGHT) {
        HomeContent(
            state = HomeUiState(
                phase = HomePhase.Ready(
                    media = ResolvedMedia.Single(
                        platform = Platform.YOUTUBE,
                        sourceUrl = "https://www.youtube.com/watch?v=abc",
                        title = "Cara membuat kopi tubruk yang pas di rumah",
                        thumbnailUrl = null,
                        author = "Dapur Harian",
                        durationSeconds = 325,
                        options = options,
                    ),
                    saveToGallery = true,
                    selectedOption = options.first(),
                ),
            ),
            onLinkInputChange = {},
            onClearInput = {},
            onPasteClick = {},
            onSubmit = {},
            onCancelResolve = {},
            onRetry = {},
            onReset = {},
            onSelectQuality = {},
            onToggleGalleryItem = {},
            onToggleAllGalleryItems = {},
            onSaveToGalleryChange = {},
            onDownload = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}
