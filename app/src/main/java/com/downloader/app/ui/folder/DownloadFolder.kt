package com.downloader.app.ui.folder

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.core.AppSettings
import com.downloader.app.download.MoveState
import com.downloader.app.storage.PickedFolder
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.TitledSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [isMissing] means the picked folder is gone, so files go to Download/Simpanin for now. */
data class FolderInfo(val label: String, val isPicked: Boolean, val isMissing: Boolean)

@Composable
fun rememberFolderInfo(settings: AppSettings?): FolderInfo? {
    val context = LocalContext.current
    val info by produceState<FolderInfo?>(null, settings?.downloadFolder, settings == null) {
        val tree = settings?.downloadFolder
        value = when {
            settings == null -> null
            tree == null -> FolderInfo(PickedFolder.label(null), isPicked = false, isMissing = false)
            else -> withContext(Dispatchers.IO) {
                FolderInfo(PickedFolder.label(tree), isPicked = true, isMissing = !PickedFolder(context).isUsable(tree))
            }
        }
    }
    return info
}

/** Opens Android's folder picker. [onCancel] runs when the user comes back without a folder. */
@Composable
private fun rememberFolderPicker(container: AppContainer, showMessage: (String) -> Unit, onCancel: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        when {
            tree == null -> onCancel()
            PickedFolder(context).accept(tree) -> {
                container.scope.launch { container.settings.setDownloadFolder(tree.toString()) }
                showMessage("Unduhan sekarang disimpan di ${PickedFolder.label(tree.toString())}")
            }
            else -> showMessage("Folder itu tidak bisa dipakai. Pilih folder di penyimpanan HP.")
        }
    }
    return {
        scope.launch {
            try {
                launcher.launch(PickedFolder.START)
            } catch (_: ActivityNotFoundException) {
                showMessage("Pemilih folder tidak tersedia di HP ini")
                onCancel()
            }
        }
    }
}

/** Asked once. Without an answer, or with a no, everything goes to Download/Simpanin. */
@Composable
fun FolderQuestion(container: AppContainer, showMessage: (String) -> Unit) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    val refuse = {
        container.scope.launch { container.settings.setDownloadFolder(null) }
        showMessage("Unduhan disimpan di Download/Simpanin. Bisa diubah di Pengaturan.")
    }
    val pick = rememberFolderPicker(container, showMessage, onCancel = refuse)
    if (settings?.isFolderAsked == false) FolderQuestionDialog(onPick = pick, onRefuse = refuse)
}

@Composable
internal fun FolderQuestionDialog(onPick: () -> Unit, onRefuse: () -> Unit) {
    AlertDialog(
        onDismissRequest = onRefuse,
        title = { Text("Simpan di satu folder") },
        text = {
            Text(
                "Semua unduhan bisa masuk ke satu folder Simpanin di memori HP. " +
                    "Di layar berikutnya, buat folder baru bernama Simpanin, buka, lalu tekan \"Gunakan folder ini\".\n\n" +
                    "Jika tidak, unduhan masuk ke Download/Simpanin.",
            )
        },
        confirmButton = { TextButton(onPick) { Text("Pilih folder") } },
        dismissButton = { TextButton(onRefuse) { Text("Pakai Download") } },
    )
}

@Composable
fun FolderSheet(container: AppContainer, info: FolderInfo, showMessage: (String) -> Unit, onDismiss: () -> Unit) {
    val waiting by container.mover.waiting.collectAsStateWithLifecycle(0)
    val move by container.mover.state.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { container.mover.onResultSeen() } }
    TitledSheet("Folder unduhan", onDismiss) {
        FolderSheetContent(
            info = info,
            waiting = waiting,
            move = move,
            onPick = rememberFolderPicker(container, showMessage, onCancel = {}),
            onUseDownload = { container.scope.launch { container.settings.setDownloadFolder(null) } },
            onMove = container.mover::start,
            onStop = container.mover::stop,
        )
    }
}

@Composable
internal fun FolderSheetContent(
    info: FolderInfo,
    waiting: Int,
    move: MoveState,
    onPick: () -> Unit,
    onUseDownload: () -> Unit,
    onMove: () -> Unit,
    onStop: () -> Unit,
) {
    val isMoving = move is MoveState.Running
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(info.label, style = MaterialTheme.typography.titleMedium)
            Text(
                if (info.isMissing) {
                    "Folder ini tidak bisa dibuka lagi, jadi unduhan masuk ke Download/Simpanin. Pilih folder lagi untuk memperbaikinya."
                } else {
                    "Video, foto, dan audio masuk ke sini, dibagi per platform dan judul drama."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (info.isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ActionButton(if (info.isPicked) "Ganti folder" else "Pilih folder", onPick, Modifier.fillMaxWidth(), enabled = !isMoving)
        if (info.isPicked) {
            OutlinedButton(onUseDownload, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !isMoving) { Text("Pakai Download/Simpanin") }
        }
        if (waiting > 0 || move != MoveState.Idle) {
            HorizontalDivider(Modifier.padding(top = 4.dp))
            MoveSection(waiting, move, onMove, onStop)
        }
    }
}

@Composable
private fun MoveSection(waiting: Int, move: MoveState, onMove: () -> Unit, onStop: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Text("File lama", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    if (move is MoveState.Running) {
        Text("Memindahkan ${move.done} dari ${move.total}. Biarkan Simpanin terbuka.", style = MaterialTheme.typography.bodyMedium, color = muted)
        LinearProgressIndicator(progress = { if (move.total == 0) 0f else move.done.toFloat() / move.total }, Modifier.fillMaxWidth())
        OutlinedButton(onStop, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !move.isStopping) {
            Text(if (move.isStopping) "Berhenti setelah file ini" else "Berhenti")
        }
        return
    }
    if (move is MoveState.Finished) {
        Text(
            moveResult(move),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = if (move.failed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
    if (waiting > 0) {
        Text("$waiting file masih di folder sebelumnya.", style = MaterialTheme.typography.bodyMedium, color = muted)
        OutlinedButton(onMove, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Pindahkan ke folder ini") }
    }
}

internal fun moveResult(result: MoveState.Finished): String = listOfNotNull(
    "${result.moved} file dipindahkan.",
    "${result.failed} gagal dan tetap di tempat lama.".takeIf { result.failed > 0 },
    "Penyimpanan HP penuh.".takeIf { result.isStorageFull },
).joinToString(" ")
