package com.downloader.app.ui.episodes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.DownloaderTheme

/** Only the question about subtitles beside a dub has two answers and can be remembered. */
@Composable
internal fun LanguageDialog(
    question: LanguageQuestion,
    onAnswer: (withSubtitles: Boolean, remember: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var remember by rememberSaveable { mutableStateOf(false) }
    val isChoice = question == LanguageQuestion.SubtitlesWithDub
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(question.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(question.body)
                if (isChoice) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(remember, role = Role.Checkbox, onValueChange = { remember = it }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(remember, onCheckedChange = null)
                        Text("Ingat jawaban ini")
                    }
                }
            }
        },
        confirmButton = { TextButton({ onAnswer(true, remember) }) { Text(question.confirm) } },
        dismissButton = {
            if (isChoice) {
                TextButton({ onAnswer(false, remember) }) { Text("Tanpa subtitle") }
            } else {
                TextButton(onDismiss) { Text("Batal") }
            }
        },
    )
}

private val LanguageQuestion.title: String
    get() = when (this) {
        LanguageQuestion.SubtitlesWithDub -> "Unduh subtitle Indonesia juga?"
        LanguageQuestion.DubOnly -> "Ada suara Indonesia"
        LanguageQuestion.SubtitlesOnly -> "Ada subtitle Indonesia"
        is LanguageQuestion.NothingIndonesian -> "Tidak ada bahasa Indonesia"
    }

private val LanguageQuestion.body: String
    get() = when (this) {
        LanguageQuestion.SubtitlesWithDub ->
            "Drama ini sudah punya suara Indonesia. Subtitle bisa disembunyikan saat menonton."
        LanguageQuestion.DubOnly ->
            "Episode yang dipilih diunduh dengan suara Indonesia. Subtitle Indonesia tidak tersedia."
        LanguageQuestion.SubtitlesOnly ->
            "Episode yang dipilih diunduh dengan suara asli dan subtitle Indonesia. Suara Indonesia tidak tersedia."
        is LanguageQuestion.NothingIndonesian ->
            (if (count == total) "Episode" else "$count dari $total episode") +
                " yang dipilih tidak punya suara maupun subtitle Indonesia."
    }

private val LanguageQuestion.confirm: String
    get() = when (this) {
        LanguageQuestion.SubtitlesWithDub -> "Dengan subtitle"
        LanguageQuestion.DubOnly, LanguageQuestion.SubtitlesOnly -> "Unduh"
        is LanguageQuestion.NothingIndonesian -> "Tetap unduh"
    }

@Composable
private fun PreviewQuestion(mode: ThemeMode, question: LanguageQuestion) =
    DownloaderTheme(mode) { LanguageDialog(question, { _, _ -> }, {}) }

@Preview(widthDp = 360, heightDp = 640)
@Preview(widthDp = 640, heightDp = 360)
@Preview(widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun LightPreview() = PreviewQuestion(ThemeMode.LIGHT, LanguageQuestion.SubtitlesWithDub)

@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun DarkPreview() = PreviewQuestion(ThemeMode.DARK, LanguageQuestion.NothingIndonesian(3, 10))
