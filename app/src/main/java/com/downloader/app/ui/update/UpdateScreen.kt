package com.downloader.app.ui.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.update.AppRelease
import com.downloader.app.update.AppUpdater
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun rememberUpdateViewModel(container: AppContainer): UpdateViewModel = viewModel(
    factory = viewModelFactory {
        initializer { UpdateViewModel(container.versionName, container.updater::latest, container.updater::download, container::mayUseLargeDownloads) }
    },
)

/** Checks GitHub every time it is opened. */
@Composable
fun UpdateScreen(
    state: UpdateUiState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallerOpened: () -> Unit,
    onBack: () -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onCheck() }
    LaunchedEffect(state.openInstaller) {
        val file = state.downloaded
        if (state.openInstaller && file != null) {
            onInstallerOpened()
            if (!context.openInstaller(file)) showMessage("Pemasang aplikasi tidak tersedia di HP ini")
        }
    }
    val openPage = { if (!context.openReleasePage()) showMessage("Tidak ada aplikasi untuk membuka GitHub") }

    Column(modifier.fillMaxSize()) {
        BackTitle("Pembaruan", onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp + LocalBottomBarSpace.current),
        ) {
            UpdatePanel(state, onCheck, onDownload, onCancelDownload, openPage)
            if (state.checkedAt != null) LastCheck(state, state.checkedAt, onCheck)
            state.release?.let {
                Notes(it, isNew = state.status == UpdateStatus.AVAILABLE, openPage, Modifier.padding(top = 16.dp))
            }
            footer()
        }
    }
}

@Composable
private fun LastCheck(state: UpdateUiState, checkedAt: LocalTime, onCheck: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Terakhir dicek pukul ${CLOCK.format(checkedAt)}",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // A failed check already has its own button in the panel.
        if (state.status != UpdateStatus.FAILED && !state.isDownloading) {
            TextButton(onCheck, enabled = !state.isChecking) { Text(if (state.isChecking) "Mengecek" else "Cek lagi") }
        }
    }
}

@Composable
private fun Notes(release: AppRelease, isNew: Boolean, onOpenPage: () -> Unit, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(release.version) { mutableStateOf(false) }
    val hidden = release.notes.size - SHORT_NOTES
    Column(modifier.fillMaxWidth()) {
        if (release.notes.isNotEmpty()) {
            Text(
                if (isNew) "Yang baru" else "Isi versi ${release.version}",
                Modifier.padding(start = 4.dp, bottom = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp).animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // One extra line behind a button would save nothing.
                val shown = if (expanded || hidden <= 1) release.notes else release.notes.take(SHORT_NOTES)
                shown.forEach { NoteRow(it) }
            }
        }
        FlowRow(Modifier.padding(top = 4.dp)) {
            // Lines the button's text up with the notes above it.
            val padding = PaddingValues(horizontal = 4.dp)
            if (hidden > 1) {
                TextButton({ expanded = !expanded }, Modifier.padding(end = 16.dp), contentPadding = padding) {
                    Text(if (expanded) "Ringkas" else "$hidden perubahan lain")
                }
            }
            TextButton(onOpenPage, contentPadding = padding) { Text("Catatan lengkap di GitHub") }
        }
    }
}

@Composable
private fun NoteRow(text: String) {
    val style = MaterialTheme.typography.bodyLarge
    val dot = MaterialTheme.colorScheme.primary
    val firstLine = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.height(firstLine), contentAlignment = Alignment.Center) {
            Box(Modifier.size(6.dp).background(dot, CircleShape))
        }
        Text(text, Modifier.weight(1f), style = style)
    }
}

/** Android shows its own confirmation, and asks once to trust Simpanin as a source. */
private fun Context.openInstaller(file: File): Boolean = start(
    Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(this, "$packageName.files", file), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
)

private fun Context.openReleasePage(): Boolean = start(Intent(Intent.ACTION_VIEW, AppUpdater.RELEASES_PAGE.toUri()))

private fun Context.start(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

private val INDONESIAN: Locale = Locale.forLanguageTag("id")
private const val SHORT_NOTES = 3
private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", INDONESIAN)
private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm", INDONESIAN)

internal fun formatDate(instant: Instant): String = DATE.format(instant.atZone(ZoneId.systemDefault()))

private val PreviewRelease = AppRelease(
    version = "1.3.0",
    publishedAt = Instant.parse("2026-12-27T03:00:00Z"),
    notes = List(5) { "Contoh perubahan nomor ${it + 1} yang cukup panjang untuk mengisi lebih dari satu baris di layar HP." },
    apk = AppRelease.Apk("https://github.com/", 58_100_000, null),
)
private val PreviewState = UpdateUiState("1.2.0", UpdateStatus.AVAILABLE, release = PreviewRelease, checkedAt = LocalTime.of(10, 32))

@Composable
private fun PreviewScreen(mode: ThemeMode, state: UpdateUiState) = DownloaderTheme(mode) {
    Surface { UpdateScreen(state, {}, {}, {}, {}, {}, {}) }
}

@Preview(widthDp = 360, heightDp = 720)
@Preview(widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun AvailablePreview() = PreviewScreen(ThemeMode.LIGHT, PreviewState)

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun DownloadingPreview() = PreviewScreen(ThemeMode.DARK, PreviewState.copy(isDownloading = true, progress = 42))

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun UpToDatePreview() = PreviewScreen(ThemeMode.LIGHT, PreviewState.copy("1.3.0", UpdateStatus.UP_TO_DATE))
