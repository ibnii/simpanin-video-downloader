package com.downloader.app.ui.folder

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.AppContainer
import com.downloader.app.core.AppSettings
import com.downloader.app.core.HOME_FOLDER
import com.downloader.app.core.Platform
import com.downloader.app.download.MoveState
import com.downloader.app.storage.HomeFolder
import com.downloader.app.storage.PickedFolder
import com.downloader.app.storage.folderLabel
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.SAVE_FAILED
import com.downloader.app.ui.common.TitledSheet
import com.downloader.app.ui.settings.gallerySummary
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [isPicked] is false for Download/Simpanin, [isHome] true for the folder the app creates itself.
 * [isMissing] means the folder cannot be used, so files go to Download/Simpanin for now.
 */
data class FolderInfo(val label: String, val isPicked: Boolean, val isMissing: Boolean, val isHome: Boolean = false)

@Composable
fun rememberFolderInfo(settings: AppSettings?): FolderInfo? {
    val context = LocalContext.current
    // Access is given and taken away in Android's own screens, so check again on the way back.
    var visits by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        visits++
        onPauseOrDispose {}
    }
    val info by produceState<FolderInfo?>(null, settings?.downloadFolder, settings == null, visits) {
        val folder = settings?.downloadFolder
        value = when {
            settings == null -> null
            folder == null -> FolderInfo(folderLabel(null), isPicked = false, isMissing = false)
            folder == HOME_FOLDER -> FolderInfo(
                folderLabel(HomeFolder.DOCUMENT_ID),
                isPicked = true,
                isMissing = !HomeFolder.hasAccess(),
                isHome = true,
            )
            else -> withContext(Dispatchers.IO) {
                FolderInfo(PickedFolder.label(folder), isPicked = true, isMissing = !PickedFolder(context).isUsable(folder))
            }
        }
    }
    return info
}

/** Where a file goes that is kept out of the gallery. */
internal fun privateFilesHint(downloadFolder: String?): String =
    if (HomeFolder.isInUse(downloadFolder)) "Masuk ke ${HomeFolder.PRIVATE_LABEL}, tidak muncul di galeri" else "Hanya di aplikasi Simpanin, ikut hilang jika aplikasi dihapus"

/** Tells in the panel about the folder what happens to files that are kept out of the gallery. Null if there are none. */
internal fun galleryNote(galleryPlatforms: Set<Platform>, isHome: Boolean, privateHint: String): String? {
    if (galleryPlatforms.containsAll(Platform.entries)) return null
    val summary = gallerySummary(galleryPlatforms).replaceFirstChar(Char::lowercase)
    val hint = privateHint.replaceFirstChar(Char::lowercase)
    return "Simpan ke galeri: $summary. File dari platform yang dimatikan " +
        (if (isHome) "$hint." else "tidak masuk ke folder ini: $hint.")
}

/** Returns what to tell the user: [saved], or that it could not be saved. */
private suspend fun AppContainer.saveFolder(folder: String?, saved: String): String = try {
    settings.setDownloadFolder(folder)
    saved
} catch (_: IOException) {
    SAVE_FAILED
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
                container.scope.launch(Dispatchers.Main) {
                    showMessage(
                        container.saveFolder(tree.toString(), "Unduhan sekarang disimpan di ${PickedFolder.label(tree.toString())}"),
                    )
                }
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

/** Creates Simpanin at the top of the storage, after a visit to Android's settings if access is still off. */
@Composable
private fun rememberHomeFolder(container: AppContainer, showMessage: (String) -> Unit, onCancel: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val useIt: () -> Unit = {
        container.scope.launch(Dispatchers.Main) {
            if (withContext(Dispatchers.IO) { HomeFolder.create() }) {
                showMessage(container.saveFolder(HOME_FOLDER, "Folder Simpanin siap di memori HP. Unduhan sekarang disimpan di sana."))
            } else {
                showMessage("Folder Simpanin tidak bisa dibuat di HP ini")
                onCancel()
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // The screen reports no result, whether the switch was turned on or not.
        if (HomeFolder.hasAccess()) useIt() else onCancel()
    }
    return {
        if (HomeFolder.hasAccess()) {
            useIt()
        } else {
            val isOpened = HomeFolder.accessIntents(context).any { intent ->
                try {
                    launcher.launch(intent)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                }
            }
            if (!isOpened) {
                showMessage("Layar izin tidak tersedia di HP ini")
                onCancel()
            }
        }
    }
}

/** Asked once. Without an answer, or with a no, everything goes to Download/Simpanin. */
@Composable
fun FolderQuestion(container: AppContainer, showMessage: (String) -> Unit) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    // The answer may not be saved, for example on a full disk, and the question must still go away.
    var isRefused by rememberSaveable { mutableStateOf(false) }
    val refuse = {
        isRefused = true
        container.scope.launch { container.settings.setDownloadFolder(null) }
        showMessage("Unduhan disimpan di Download/Simpanin. Bisa diubah di Pengaturan.")
    }
    val pick = rememberFolderPicker(container, showMessage, onCancel = refuse)
    val useHome = rememberHomeFolder(container, showMessage, onCancel = refuse)
    if (settings?.isFolderAsked == false && !isRefused) {
        FolderQuestionDialog(HomeFolder.isSupported, onAccept = if (HomeFolder.isSupported) useHome else pick, onRefuse = refuse)
    }
}

@Composable
internal fun FolderQuestionDialog(canCreate: Boolean, onAccept: () -> Unit, onRefuse: () -> Unit) {
    AlertDialog(
        onDismissRequest = onRefuse,
        title = { Text("Simpan di satu folder") },
        text = {
            Text(
                "Semua unduhan bisa masuk ke satu folder Simpanin di memori HP. " +
                    if (canCreate) {
                        "Foldernya dibuat otomatis setelah Anda menyalakan izin akses semua file di layar berikutnya, lalu kembali ke sini.\n\n"
                    } else {
                        "Di layar berikutnya, buat folder baru bernama Simpanin, buka, lalu tekan \"Gunakan folder ini\".\n\n"
                    } +
                    "Jika tidak, unduhan masuk ke Download/Simpanin.",
            )
        },
        confirmButton = { TextButton(onAccept) { Text(if (canCreate) "Buka izin" else "Pilih folder") } },
        dismissButton = { TextButton(onRefuse) { Text("Pakai Download") } },
    )
}

@Composable
fun FolderSheet(container: AppContainer, info: FolderInfo, settings: AppSettings, onDismiss: () -> Unit) {
    val waiting by container.mover.waiting.collectAsStateWithLifecycle(0)
    val move by container.mover.state.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { container.mover.onResultSeen() } }
    // Stays in the panel, which covers the messages of the screen behind it and goes on to offer moving older files.
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    TitledSheet("Folder unduhan", onDismiss) {
        val useHome = rememberHomeFolder(container, { message = it }, onCancel = {})
        val pick = rememberFolderPicker(container, { message = it }, onCancel = {})
        // Cleared first, so that the same message is read out again.
        fun start(action: () -> Unit) {
            message = null
            action()
        }
        FolderSheetContent(
            info = info,
            galleryNote = galleryNote(settings.galleryPlatforms, info.isHome && !info.isMissing, privateFilesHint(settings.downloadFolder)),
            message = message,
            waiting = waiting,
            move = move,
            canCreate = HomeFolder.isSupported,
            onUseHome = { start(useHome) },
            onPick = { start(pick) },
            onUseDownload = {
                start {
                    container.scope.launch(Dispatchers.Main) {
                        message = container.saveFolder(null, "Unduhan sekarang disimpan di Download/Simpanin")
                    }
                }
            },
            onMove = container.mover::start,
            onStop = container.mover::stop,
        )
    }
}

@Composable
internal fun FolderSheetContent(
    info: FolderInfo,
    galleryNote: String?,
    message: String?,
    waiting: Int,
    move: MoveState,
    canCreate: Boolean,
    onUseHome: () -> Unit,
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
                when {
                    info.isMissing && info.isHome -> "Izin akses semua file sedang mati, jadi unduhan masuk ke Download/Simpanin."
                    info.isMissing -> "Folder ini tidak bisa dibuka lagi, jadi unduhan masuk ke Download/Simpanin. Pilih folder lagi untuk memperbaikinya."
                    info.isHome -> "Semua unduhan masuk ke sini, dibagi per platform dan judul drama."
                    else -> "Video, foto, dan audio masuk ke sini, dibagi per platform dan judul drama."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (info.isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (galleryNote != null) {
                Text(galleryNote, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (message != null) SheetMessage(message)
        if (canCreate && (!info.isHome || info.isMissing)) {
            ActionButton(if (info.isHome) "Nyalakan izin" else "Buat Simpanin di memori HP", onUseHome, Modifier.fillMaxWidth(), enabled = !isMoving)
            OutlinedButton(onPick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !isMoving) { Text("Pilih folder lain") }
        } else {
            ActionButton(if (info.isPicked) "Ganti folder" else "Pilih folder", onPick, Modifier.fillMaxWidth(), enabled = !isMoving)
        }
        if (info.isPicked) {
            OutlinedButton(onUseDownload, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !isMoving) { Text("Pakai Download/Simpanin") }
        }
        if (waiting > 0 || move != MoveState.Idle) {
            HorizontalDivider(Modifier.padding(top = 4.dp))
            MoveSection(waiting, move, onMove, onStop)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SheetMessage(text: String) {
    val place = remember { BringIntoViewRequester() }
    // The button that was pressed may be far below in landscape or with large fonts.
    LaunchedEffect(text) { place.bringIntoView() }
    Surface(
        Modifier.fillMaxWidth().bringIntoViewRequester(place),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text,
            Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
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
