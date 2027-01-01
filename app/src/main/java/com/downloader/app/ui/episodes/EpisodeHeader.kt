package com.downloader.app.ui.episodes

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.downloader.app.core.MediaKind
import com.downloader.app.ui.common.MediaThumbnail
import kotlin.math.roundToInt

/** Draws behind the status bar, so the screen around it must not add that space itself. */
@Composable
internal fun EpisodeHeader(title: String, coverUrl: String?, summary: String, onClose: () -> Unit) {
    if (fitsPoster()) {
        PosterHeader(title, coverUrl, summary, onClose)
    } else {
        CompactHeader(title, summary, onClose)
    }
}

/** The tall poster would push the episodes out of a landscape or split screen, and stop short of a tablet's edges. */
@Composable
internal fun fitsPoster(): Boolean {
    val screen = LocalConfiguration.current
    return screen.screenHeightDp >= POSTER_MIN_HEIGHT_DP && screen.screenWidthDp <= POSTER_MAX_WIDTH_DP
}

/** [cover] is a URL or the URI of a file on the phone. */
@Composable
internal fun PosterHeader(
    title: String,
    cover: Any?,
    summary: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    coverWidth: Dp = 156.dp,
    lightStatusBarIcons: Boolean = true,
    textAlignment: Alignment.Vertical = Alignment.Bottom,
    onCoverMissing: () -> Unit = {},
    action: @Composable () -> Unit = {},
) {
    if (lightStatusBarIcons) LightStatusBarIcons()
    val backdrop = backdropOf(cover, coverWidth)
    Box(modifier.fillMaxWidth().clipToBounds().background(Backdrop)) {
        AsyncImage(
            model = backdrop,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().blur(24.dp),
            onError = { onCoverMissing() },
        )
        // Without blur, a darker cover keeps the sharp picture behind the text quiet.
        val shade = if (canBlur) 0.5f to 0.8f else 0.7f to 0.88f
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Backdrop.copy(alpha = shade.first), Backdrop.copy(alpha = shade.second))),
            ),
        )
        Column(Modifier.statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
                    action()
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalAlignment = textAlignment,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                MediaThumbnail(
                    model = cover,
                    kind = MediaKind.VIDEO,
                    modifier = Modifier
                        .width(coverWidth)
                        .aspectRatio(COVER_RATIO)
                        .shadow(8.dp, MaterialTheme.shapes.medium)
                        .clip(MaterialTheme.shapes.medium),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        title,
                        Modifier.semantics { heading() },
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(summary, color = OnBackdropMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Blurred, the cover needs no more detail than the sharp one in front of it, and both can use the same picture in memory. */
@Composable
private fun backdropOf(cover: Any?, coverWidth: Dp): Any? {
    if (!canBlur) return cover
    val context = LocalContext.current
    val width = with(LocalDensity.current) { coverWidth.roundToPx() }
    return remember(context, cover, width) {
        ImageRequest.Builder(context).data(cover).size(width, (width / COVER_RATIO).roundToInt()).build()
    }
}

@Composable
private fun CompactHeader(title: String, summary: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                title,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The backdrop is dark in both themes, while the light theme draws the clock and battery in black. */
@Composable
private fun LightStatusBarIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val before = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = before }
    }
}

/** Since Android 12. */
private val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val Backdrop = Color(0xFF0D1117)
private val OnBackdropMuted = Color(0xFFDCE3EA)
private const val COVER_RATIO = 3f / 4f
private const val POSTER_MIN_HEIGHT_DP = 640
private const val POSTER_MAX_WIDTH_DP = 640
