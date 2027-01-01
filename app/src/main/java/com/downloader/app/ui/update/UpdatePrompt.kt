package com.downloader.app.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.LifecycleStartEffect
import com.downloader.app.ui.common.formatSize
import com.downloader.app.update.AppRelease

/**
 * Looks for a newer version whenever the user comes into the app and offers it. [canShow] is false while something else
 * asks for an answer; the offer then waits.
 */
@Composable
fun UpdatePrompt(updates: UpdateViewModel, state: UpdateUiState, canShow: Boolean, onAccept: () -> Unit) {
    // Of the whole app, because watching a video in its own screen is not leaving.
    LifecycleStartEffect(updates, lifecycleOwner = ProcessLifecycleOwner.get()) {
        updates.checkOnEntry()
        onStopOrDispose { updates.onLeave() }
    }
    val release = state.release
    if (state.isOffered && canShow && release != null) {
        UpdatePromptDialog(
            release, state.installedVersion,
            onAccept = {
                updates.dismissOffer()
                updates.download()
                onAccept()
            },
            onDismiss = updates::dismissOffer,
        )
    }
}

@Composable
internal fun UpdatePromptDialog(release: AppRelease, installedVersion: String, onAccept: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Simpanin ${release.version} tersedia") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val size = release.apk?.let { " Ukuran pembaruan ${formatSize(it.sizeBytes)}." }.orEmpty()
            Text("Anda memakai versi $installedVersion.$size")
            if (release.notes.isNotEmpty()) Text("Yang baru", style = MaterialTheme.typography.titleSmall)
            release.notes.take(MAX_NOTES).forEach { Text("• $it") }
            if (release.notes.size > MAX_NOTES) Text("Dan ${release.notes.size - MAX_NOTES} lainnya di halaman Pembaruan.")
        }
    },
    confirmButton = { TextButton(onAccept) { Text("Perbarui") } },
    dismissButton = { TextButton(onDismiss) { Text("Nanti") } },
)

private const val MAX_NOTES = 4
