package com.downloader.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.ui.collection.CollectionEntry
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.ScreenTitle
import com.downloader.app.ui.common.SectionTitle
import com.downloader.app.ui.downloads.DownloadListItem

@Composable
internal fun IdleContent(
    linkInput: String,
    inputError: String?,
    overview: HomeOverview,
    onLinkInputChange: (String) -> Unit,
    onClearInput: () -> Unit,
    onPasteClick: () -> Unit,
    onSubmit: () -> Unit,
    onCancel: (Long) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenCollection: (Platform?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp + LocalBottomBarSpace.current)) {
        ScreenTitle("Unduh")
        LinkField(
            value = linkInput,
            isError = inputError != null,
            onValueChange = onLinkInputChange,
            onClear = onClearInput,
            onPaste = onPasteClick,
            onSubmit = onSubmit,
        )
        Text(
            text = inputError ?: "YouTube, TikTok, PineDrama, Instagram. Bisa juga lewat tombol Bagikan di aplikasinya.",
            style = MaterialTheme.typography.bodySmall,
            color = if (inputError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
        if (overview.running.isNotEmpty()) {
            SectionTitle("Sedang berjalan", actionLabel = "Riwayat", onAction = onOpenDownloads)
            overview.running.forEach { RunningRow(it, onOpenDownloads, onCancel) }
        }
        if (overview.recent.isNotEmpty()) {
            SectionTitle(
                "Terakhir disimpan",
                Modifier.padding(top = 8.dp),
                actionLabel = "Lihat semua",
                onAction = { onOpenCollection(null) },
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(overview.recent, key = { it.key }) { entry ->
                    RecentTile(entry) { onOpenCollection(entry.platform) }
                }
            }
        }
    }
}

@Composable
private fun LinkField(
    value: String,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    onPaste: () -> Unit,
    onSubmit: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val colors = LocalAppColors.current
    val borderColor = if (isError) MaterialTheme.colorScheme.error else colors.controlBorder
    val hasText = value.isNotBlank()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(colors.control)
            .border(1.5.dp, borderColor, shape)
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).semantics { contentDescription = "Link video atau foto" },
            singleLine = true,
            isError = isError,
            placeholder = { Text("Ketik link", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = if (value.isEmpty()) {
                null
            } else {
                { IconButton(onClear) { Icon(Icons.Default.Close, contentDescription = "Hapus link") } }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
            ),
        )
        ActionButton(
            text = if (hasText) "Cari" else "Tempel",
            onClick = if (hasText) onSubmit else onPaste,
            icon = if (hasText) null else R.drawable.ic_paste,
            shape = MaterialTheme.shapes.small,
        )
    }
}

@Composable
private fun RunningRow(item: DownloadListItem, onOpen: () -> Unit, onCancel: (Long) -> Unit) {
    val title: String
    val subtitle: String
    val model: Any?
    val kind: MediaKind
    val progress: Float?
    when (item) {
        is DownloadListItem.Group -> {
            title = item.title
            subtitle = "${item.platform.label} · ${item.doneCount} dari ${item.totalCount} episode"
            model = item.thumbnailModel
            kind = item.thumbnailKind
            progress = item.progress
        }
        is DownloadListItem.Record -> {
            val record = item.record
            title = record.spec.title
            val percent = record.progress
            val state = when {
                record.status == DownloadStatus.QUEUED -> "Menunggu"
                percent == null -> "Mengunduh"
                else -> "$percent%"
            }
            subtitle = "${record.spec.platform.label} · $state"
            model = record.spec.thumbnailUrl
            kind = record.spec.kind
            progress = if (record.status == DownloadStatus.QUEUED) 0f else percent?.let { it / 100f }
        }
        is DownloadListItem.Header -> return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Buka Riwayat", onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(model, kind, Modifier.size(56.dp).clip(MaterialTheme.shapes.small))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            if (progress == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
        }
        // A whole drama is only cancelled from Riwayat, where the button says so.
        if (item is DownloadListItem.Record) {
            IconButton({ onCancel(item.record.id) }) { Icon(Icons.Default.Close, contentDescription = "Batalkan") }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun RecentTile(entry: CollectionEntry, onClick: () -> Unit) {
    Column(
        Modifier
            .width(100.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = "Buka di Koleksi", onClick = onClick),
    ) {
        MediaThumbnail(
            entry.thumbnail, entry.kind,
            Modifier.fillMaxWidth().height(128.dp).clip(MaterialTheme.shapes.small),
        )
        Text(
            entry.title,
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
