package com.downloader.app.ui.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.AppContainer
import com.downloader.app.R
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.BottomActions
import com.downloader.app.ui.common.formatSize
import com.downloader.app.update.AppRelease
import com.downloader.app.update.AppUpdater
import java.io.File
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun rememberUpdateViewModel(container: AppContainer): UpdateViewModel = viewModel(
    factory = viewModelFactory {
        initializer { UpdateViewModel(container.versionName, container.updater::latest, container.updater::download) }
    },
)

/** Checks GitHub every time it is opened. */
@Composable
fun UpdateScreen(
    state: UpdateUiState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstallerOpened: () -> Unit,
    onBack: () -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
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

    Column(modifier.fillMaxSize()) {
        BackTitle("Pembaruan", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Summary(state)
            if (state.status == UpdateStatus.AVAILABLE || state.status == UpdateStatus.UP_TO_DATE) {
                state.release?.let { Notes(it, isNew = state.status == UpdateStatus.AVAILABLE) }
            }
        }
        BottomActions {
            if (state.status == UpdateStatus.AVAILABLE) {
                DownloadAction(state, onDownload, onOpenPage = {
                    if (!context.openReleasePage()) showMessage("Tidak ada aplikasi untuk membuka GitHub")
                })
            } else {
                val busy = state.status == UpdateStatus.CHECKING
                if (state.status == UpdateStatus.FAILED) {
                    ActionButton("Coba lagi", onCheck, Modifier.fillMaxWidth())
                } else {
                    OutlinedButton(onCheck, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) {
                        Text(if (busy) "Mengecek" else "Cek lagi")
                    }
                }
            }
            if (state.checkedAt != null) {
                Text(
                    "Terakhir dicek pukul ${state.checkedAt.format(CLOCK)}",
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Summary(state: UpdateUiState) {
    val colors = MaterialTheme.colorScheme
    val isNew = state.status == UpdateStatus.AVAILABLE
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Box(
            Modifier.size(72.dp).background(
                when (state.status) {
                    UpdateStatus.AVAILABLE -> colors.primary
                    UpdateStatus.FAILED -> colors.surfaceVariant
                    else -> colors.primaryContainer
                },
                MaterialTheme.shapes.medium,
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (state.status == UpdateStatus.CHECKING) {
                CircularProgressIndicator(Modifier.size(32.dp), color = colors.onPrimaryContainer, strokeWidth = 3.dp)
            } else {
                Icon(
                    painter = when (state.status) {
                        UpdateStatus.AVAILABLE -> painterResource(R.drawable.ic_download)
                        UpdateStatus.FAILED -> rememberVectorPainter(Icons.Default.Warning)
                        else -> rememberVectorPainter(Icons.Default.Check)
                    },
                    contentDescription = null,
                    tint = when (state.status) {
                        UpdateStatus.AVAILABLE -> colors.onPrimary
                        UpdateStatus.FAILED -> colors.error
                        else -> colors.onPrimaryContainer
                    },
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Column(
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                when (state.status) {
                    UpdateStatus.CHECKING -> "Mengecek pembaruan"
                    UpdateStatus.UP_TO_DATE -> "Sudah versi terbaru"
                    UpdateStatus.AVAILABLE -> "Versi ${state.release?.version} tersedia"
                    UpdateStatus.FAILED -> "Pengecekan gagal"
                },
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                when (state.status) {
                    UpdateStatus.CHECKING -> "Menghubungi GitHub."
                    UpdateStatus.FAILED -> state.error.orEmpty()
                    else -> if (isNew) "Terpasang: ${state.installedVersion}" else "Simpanin ${state.installedVersion}"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Notes(release: AppRelease, isNew: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (release.notes.isNotEmpty()) {
            Text(
                if (isNew) "Yang baru" else "Isi versi ${release.version}",
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            release.notes.forEach { note ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium)
                    Text(note, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        val details = listOfNotNull(
            release.publishedAt?.let { "Dirilis ${DATE.format(it.atZone(ZoneId.systemDefault()))}" },
            release.apk?.takeIf { isNew && it.sizeBytes > 0 }?.let { "ukuran ${formatSize(it.sizeBytes)}" },
        ).joinToString(", ")
        Text(
            listOf(details, "Riwayat dan pengaturan tetap ada setelah diperbarui").filter(String::isNotEmpty)
                .joinToString(separator = ". ", postfix = "."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadAction(state: UpdateUiState, onDownload: () -> Unit, onOpenPage: () -> Unit) {
    if (state.error != null) {
        Text(state.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    when {
        state.release?.apk == null -> ActionButton("Buka di GitHub", onOpenPage, Modifier.fillMaxWidth())
        state.isDownloading -> {
            val percent = state.progress
            Text(
                if (percent == null) "Mengunduh pembaruan" else "Mengunduh pembaruan $percent%",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (percent == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }
        else -> ActionButton(
            if (state.downloaded != null) "Pasang" else "Unduh dan pasang",
            onDownload,
            Modifier.fillMaxWidth(),
            icon = R.drawable.ic_download,
        )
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
private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", INDONESIAN)
private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm", INDONESIAN)
