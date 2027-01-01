package com.downloader.app.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.downloader.app.R
import com.downloader.app.core.MediaKind

/**
 * Picture for a URL or content URI over an icon that stays visible while it loads or when it fails. [fallback] is tried
 * when [model] cannot be loaded.
 */
@Composable
fun MediaThumbnail(
    model: Any?,
    kind: MediaKind,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fallback: Any? = null,
    onAspectRatio: (Float) -> Unit = {},
) {
    var shown by remember(model) { mutableStateOf(model) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(if (kind == MediaKind.AUDIO) R.drawable.ic_music else R.drawable.ic_photo),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(24.dp),
        )
        // An audio file has no picture of its own, only the cover from where it was downloaded.
        if (shown != null && (kind != MediaKind.AUDIO || shown.toString().startsWith("http"))) {
            AsyncImage(
                model = shown,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                onError = { if (fallback != null) shown = fallback },
                onSuccess = {
                    val image = it.result.image
                    if (image.width > 0 && image.height > 0) onAspectRatio(image.width.toFloat() / image.height)
                },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Title of a tab, with an optional action on the right. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f).padding(vertical = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        action()
    }
}

/** Top bar of a screen opened from another one. */
@Composable
fun BackTitle(text: String, onBack: () -> Unit, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
        Text(
            text,
            Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        action()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (actionLabel != null) TextButton(onAction) { Text(actionLabel) }
    }
}

/** Takes the focus when it first opens, but not when its screen is returned to. */
@Composable
fun SearchField(query: String, onSearch: (String) -> Unit) {
    // The caller may answer through a flow, too late for a text field that is being typed in.
    var text by rememberSaveable { mutableStateOf(query) }
    var opened by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val colors = LocalAppColors.current
    LaunchedEffect(Unit) {
        if (!opened) focus.requestFocus()
        opened = true
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onSearch(it)
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).focusRequester(focus),
        placeholder = { Text("Cari judul") },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.control,
            unfocusedContainerColor = colors.control,
            unfocusedBorderColor = colors.controlBorder,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

/** The main action of a screen. */
@Composable
fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    shape: Shape = ButtonDefaults.shape,
) {
    val colors = LocalAppColors.current
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = colors.action, contentColor = colors.onAction),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, textAlign = TextAlign.Center)
    }
}

/** Chip that reads as a control in both themes: outlined in light, filled in dark. */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fontFamily: FontFamily? = null,
) {
    val colors = LocalAppColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontFamily = fontFamily) },
        modifier = modifier,
        enabled = enabled,
        colors = FilterChipDefaults.filterChipColors(containerColor = colors.control),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = colors.controlBorder,
        ),
    )
}

/** Bar pinned under a scrolling screen. */
@Composable
fun BottomActions(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier, color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider()
            Column(
                Modifier.fillMaxWidth()
                    .padding(bottom = LocalBottomBarSpace.current)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { content() }
        }
    }
}

/** Where the files go, what that means, and the button that starts the download. */
@Composable
fun DownloadBar(
    saveToGallery: Boolean,
    privateHint: String,
    onSaveToGalleryChange: (Boolean) -> Unit,
    buttonLabel: String,
    enabled: Boolean,
    onDownload: () -> Unit,
) {
    BottomActions {
        // In landscape a second row would leave almost nothing for the choices above it.
        if (LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                GallerySwitch(saveToGallery, privateHint, onSaveToGalleryChange, Modifier.weight(1f))
                ActionButton(buttonLabel, onDownload, Modifier.weight(1f), enabled = enabled)
            }
        } else {
            GallerySwitch(saveToGallery, privateHint, onSaveToGalleryChange, Modifier.fillMaxWidth())
            ActionButton(buttonLabel, onDownload, Modifier.fillMaxWidth(), enabled = enabled)
        }
    }
}

private const val COMPACT_HEIGHT_DP = 480

@Composable
private fun GallerySwitch(checked: Boolean, privateHint: String, onCheckedChange: (Boolean) -> Unit, modifier: Modifier) {
    Row(
        modifier
            .heightIn(min = 52.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Simpan ke galeri", style = MaterialTheme.typography.bodyLarge)
            Text(
                if (checked) "Tetap ada walau Simpanin dihapus" else privateHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun VideoBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(24.dp).background(Color.Black.copy(alpha = 0.62f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** Drawn over pictures, so the empty state keeps its own dark backing instead of relying on the theme. */
@Composable
fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    val background = if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.35f)
    Box(
        modifier.size(24.dp).clip(CircleShape).background(background).border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Centered explanation for a screen with nothing to show, with at most one action. */
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.padding(bottom = LocalBottomBarSpace.current).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(icon), null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            body,
            Modifier.widthIn(max = 320.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null) ActionButton(actionLabel, onAction)
    }
}
