package com.downloader.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.LocalBottomBarSpace

/** The main action, right above the tabs: paste on the left, usual quality on the right. */
@Composable
internal fun PasteDock(height: Int, onPaste: () -> Unit, onOpenDefaults: () -> Unit, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val colors = LocalAppColors.current
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to background.copy(alpha = 0f), 0.3f to background))
            .padding(top = 24.dp, bottom = LocalBottomBarSpace.current)
            .padding(horizontal = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Surface(
                onClick = onPaste,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(20.dp, 6.dp, 6.dp, 20.dp),
                color = colors.action,
                contentColor = colors.onAction,
            ) {
                Row(
                    Modifier.heightIn(min = 64.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    // Large text needs the room more than the picture does.
                    if (LocalDensity.current.fontScale <= 1.5f) Icon(painterResource(R.drawable.ic_paste), contentDescription = null)
                    Text("Tempel link", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
            Surface(
                onClick = onOpenDefaults,
                modifier = Modifier.fillMaxHeight().semantics { contentDescription = "Kualitas unduhan ${height}p, ubah" },
                shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 6.dp),
                color = colors.action,
                contentColor = colors.onAction,
            ) {
                Row(
                    Modifier.heightIn(min = 64.dp).padding(start = 16.dp, end = 10.dp).clearAndSetSemantics {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${height}p", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
            }
        }
    }
}

@Composable
internal fun LinkField(
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.control)
                .border(
                    if (focused || error != null) 2.dp else 1.5.dp,
                    when {
                        error != null -> scheme.error
                        focused -> scheme.primary
                        else -> colors.controlBorder
                    },
                    shape,
                )
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics {
                        contentDescription = "Link video atau foto"
                        // isError would only announce "invalid input", without the reason.
                        if (error != null) error(error)
                    },
                singleLine = true,
                placeholder = { Text("Ketik link", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = if (value.isEmpty()) {
                    null
                } else {
                    { IconButton({ onValueChange("") }) { Icon(Icons.Default.Close, contentDescription = "Hapus link") } }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            ActionButton("Unduh", onSubmit, shape = MaterialTheme.shapes.small)
        }
        if (error != null) {
            Text(
                error,
                Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.error,
            )
        }
    }
}

/** Two ways to start, shown until something has been downloaded. */
@Composable
internal fun GettingStarted(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Step(R.drawable.ic_share, "Dari aplikasi videonya", "Tekan Bagikan, lalu pilih Simpanin. Unduhannya langsung dimulai.")
        Step(R.drawable.ic_paste, "Dari link yang disalin", "Salin linknya, buka Simpanin, lalu tekan Tempel link.")
        Text(
            "Bisa untuk YouTube, TikTok, PineDrama, FreeReels, dan Instagram.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Step(icon: Int, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
