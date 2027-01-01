package com.downloader.app.ui.report

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.downloader.app.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shows the whole report before it is copied, so the user knows what they pass on. [readDetail] runs off the main thread. */
@Composable
fun ReportDialog(
    container: AppContainer,
    subject: ReportSubject,
    readDetail: () -> String?,
    onDismiss: () -> Unit,
    showMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var withLink by rememberSaveable { mutableStateOf(false) }
    val sources by produceState<Pair<String?, String?>?>(null, subject) {
        value = withContext(Dispatchers.IO) { readDetail() to container.engine.installedVersion() }
    }
    val report = sources?.let { (detail, engine) ->
        buildReport(subject, detail, container.versionName, engine, phoneName(), withLink)
    }
    ReportDialogContent(
        report, withLink, { withLink = it },
        onCopy = {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Laporan Simpanin", report))
            // Newer versions of Android show what was copied themselves.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) showMessage("Laporan disalin")
            onDismiss()
        },
        onDismiss,
    )
}

@Composable
internal fun ReportDialogContent(
    report: String?,
    withLink: Boolean,
    onWithLinkChange: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Salin laporan") },
    text = {
        // One scroll for everything, so the switch stays reachable in landscape and with large fonts.
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Kirim ke pembuat aplikasi supaya masalahnya bisa dicari. Tidak ada yang dikirim otomatis.")
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(withLink, role = Role.Switch, onValueChange = onWithLinkChange),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Sertakan link dan judul", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(withLink, onCheckedChange = null)
            }
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.small, MaterialTheme.colorScheme.surfaceVariant) {
                SelectionContainer {
                    Text(
                        report ?: "Menyiapkan laporan",
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    },
    confirmButton = { TextButton(onCopy, enabled = report != null) { Text("Salin") } },
    dismissButton = { TextButton(onDismiss) { Text("Tutup") } },
)

private fun phoneName() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.SUPPORTED_ABIS.firstOrNull()}"
