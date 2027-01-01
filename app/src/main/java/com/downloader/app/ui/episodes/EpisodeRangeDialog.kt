package com.downloader.app.ui.episodes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.downloader.app.core.Episode

@Composable
internal fun EpisodeRangeDialog(
    episodes: List<Episode>,
    minNumber: Int,
    maxNumber: Int,
    taken: Set<String>,
    onApply: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var fromText by rememberSaveable { mutableStateOf("") }
    var toText by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    fun submit() {
        val from = fromText.trim().toIntOrNull()
        val to = toText.trim().toIntOrNull()
        if (from == null || to == null) {
            errorText = "Masukkan angka untuk Dari dan Sampai."
            return
        }
        when (val result = EpisodeSelection.selectRange(episodes, from, to, taken)) {
            is RangeSelectionResult.Selected -> onApply(result.videoIds)
            is RangeSelectionResult.OutOfBounds -> {
                errorText = "Masukkan nomor antara ${result.minNumber} dan ${result.maxNumber}."
            }
            RangeSelectionResult.NoMatchingEpisodes -> {
                errorText = "Tidak ada episode di rentang tersebut."
            }
            RangeSelectionResult.NothingToDownload -> {
                errorText = "Semua episode di rentang ini terkunci atau sudah ada."
            }
            RangeSelectionResult.EmptyList -> {
                errorText = "Daftar episode kosong."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih rentang") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Nomor episode $minNumber–$maxNumber. Episode yang terkunci atau sudah ada dilewati, dan pilihan sebelumnya diganti.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = fromText,
                    onValueChange = {
                        fromText = it
                        errorText = null
                    },
                    label = { Text("Dari") },
                    singleLine = true,
                    isError = errorText != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = toText,
                    onValueChange = {
                        toText = it
                        errorText = null
                    },
                    label = { Text("Sampai") },
                    singleLine = true,
                    isError = errorText != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit) { Text("Pilih") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
