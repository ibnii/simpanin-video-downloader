package com.downloader.app.ui.update

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.downloader.app.R
import com.downloader.app.ui.common.ActionButton
import com.downloader.app.ui.common.formatSize
import kotlin.math.PI
import kotlin.math.sin

private val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

private enum class PanelAction { NONE, RETRY, DOWNLOAD, CANCEL, INSTALL, OPEN_PAGE }

private fun UpdateUiState.action() = when {
    status == UpdateStatus.FAILED -> PanelAction.RETRY
    status != UpdateStatus.AVAILABLE -> PanelAction.NONE
    release?.apk == null -> PanelAction.OPEN_PAGE
    isDownloading -> PanelAction.CANCEL
    downloaded != null -> PanelAction.INSTALL
    else -> PanelAction.DOWNLOAD
}

/** The version on this phone, or the newer one. It fills up like a tank while that one downloads. */
@Composable
internal fun UpdatePanel(
    state: UpdateUiState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val upToDate = state.status == UpdateStatus.UP_TO_DATE
    val action = state.action()
    val background by animateColorAsState(
        if (upToDate) scheme.tertiaryContainer else scheme.surfaceContainerHigh, tween(400), label = "panel",
    )
    val content by animateColorAsState(
        if (upToDate) scheme.onTertiaryContainer else scheme.onSurface, tween(400), label = "content",
    )
    // Has to stay readable on both the empty and the filled part.
    val detail = when {
        upToDate -> scheme.onTertiaryContainer
        action == PanelAction.CANCEL || action == PanelAction.INSTALL -> scheme.onPrimaryContainer
        else -> scheme.onSurfaceVariant
    }
    val level = animateFloatAsState(
        when (action) {
            PanelAction.INSTALL -> 1f
            PanelAction.CANCEL -> (state.progress ?: 0) / 100f
            else -> 0f
        },
        tween(700, easing = EaseOut),
        label = "level",
    )
    val searching = state.isChecking || state.status == UpdateStatus.CHECKING || (state.isDownloading && state.progress == null)
    val sweep = if (searching) rememberLoop(1400, "sweep") else null
    val wave = if (state.isDownloading) rememberLoop(1800, "wave") else null
    val path = remember { Path() }

    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .drawBehind {
                drawRect(background)
                drawFill(path, level.value, wave?.value, scheme.primaryContainer)
                sweep?.let { drawSweep(it.value, scheme.primary) }
            }
            .animateContentSize(tween(400, easing = EaseOut))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RollingVersion(
                    if (state.status == UpdateStatus.AVAILABLE) state.release?.version ?: state.installedVersion else state.installedVersion,
                    content,
                    Modifier.weight(1f),
                )
                when (state.status) {
                    UpdateStatus.UP_TO_DATE -> DrawnCheck(content, Modifier.size(44.dp))
                    UpdateStatus.FAILED -> Icon(Icons.Default.Warning, null, Modifier.size(36.dp), tint = scheme.error)
                    else -> Unit
                }
            }
            Text(
                state.title(),
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                color = content,
                style = MaterialTheme.typography.titleLarge,
            )
            val text = state.detail()
            if (text.isNotEmpty()) {
                Text(
                    text,
                    Modifier.semantics {
                        if (state.isDownloading) {
                            progressBarRangeInfo = state.progress
                                ?.let { ProgressBarRangeInfo(it / 100f, 0f..1f) } ?: ProgressBarRangeInfo.Indeterminate
                        }
                    },
                    color = detail,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
            if (state.status == UpdateStatus.AVAILABLE && state.error != null) {
                Text(
                    state.error,
                    Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (action == PanelAction.INSTALL) detail else scheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (action != PanelAction.NONE) {
            AnimatedContent(
                action,
                transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(90)) },
                label = "action",
            ) { shown ->
                val full = Modifier.fillMaxWidth()
                when (shown) {
                    PanelAction.NONE -> Unit
                    PanelAction.RETRY -> ActionButton("Coba lagi", onCheck, full)
                    PanelAction.DOWNLOAD -> ActionButton(
                        "Unduh dan pasang", onDownload, full, enabled = !state.isChecking, icon = R.drawable.ic_download,
                    )
                    PanelAction.INSTALL -> ActionButton("Pasang sekarang", onDownload, full, enabled = !state.isChecking)
                    PanelAction.OPEN_PAGE -> ActionButton("Buka di GitHub", onOpenPage, full)
                    PanelAction.CANCEL -> OutlinedButton(
                        onCancelDownload,
                        full.heightIn(min = 48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onPrimaryContainer),
                        border = BorderStroke(1.dp, scheme.outline),
                    ) { Text("Batalkan") }
                }
            }
        }
    }
}

private fun UpdateUiState.title() = when (status) {
    UpdateStatus.CHECKING -> "Mengecek pembaruan"
    UpdateStatus.UP_TO_DATE -> "Sudah versi terbaru"
    UpdateStatus.FAILED -> "Pengecekan gagal"
    UpdateStatus.AVAILABLE -> when {
        isDownloading && progress == 100 -> "Memeriksa file"
        isDownloading -> "Mengunduh pembaruan"
        downloaded != null -> "Siap dipasang"
        else -> "Versi baru tersedia"
    }
}

private fun UpdateUiState.detail(): String {
    val size = release?.apk?.sizeBytes?.takeIf { it > 0 }
    val date = release?.publishedAt?.let { "dirilis ${formatDate(it)}" }
    return when (status) {
        UpdateStatus.CHECKING -> "Menghubungi GitHub"
        UpdateStatus.FAILED -> error.orEmpty()
        UpdateStatus.UP_TO_DATE -> date.orEmpty().replaceFirstChar(Char::uppercase)
        UpdateStatus.AVAILABLE -> when {
            isDownloading && progress == null -> "Menghubungi GitHub"
            isDownloading && size == null -> "$progress%"
            isDownloading -> "$progress%, ${formatSize(size!! * progress!! / 100)} dari ${formatSize(size)}"
            downloaded != null -> "Android akan meminta persetujuan. Riwayat dan pengaturan tetap ada."
            else -> listOfNotNull(
                "Terpasang $installedVersion",
                listOfNotNull(size?.let(::formatSize), date).joinToString(", ").replaceFirstChar(Char::uppercase).ifEmpty { null },
            ).joinToString("\n")
        }
    }
}

/** Only the numbers that changed roll, so the eye lands on what is different. */
@Composable
private fun RollingVersion(version: String, color: Color, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = "Versi $version" }) {
        val style = MaterialTheme.typography.displayLarge
        // Shrinks instead of wrapping when the version is long or the font is large.
        val size = with(LocalDensity.current) { min(style.fontSize.toDp(), maxWidth / (version.length * 0.58f)).toSp() }
        Row {
            version.forEachIndexed { index, char ->
                AnimatedContent(
                    char,
                    transitionSpec = {
                        val roll = tween<Float>(520, index * 50, EaseOut)
                        (slideInVertically(tween(520, index * 50, EaseOut)) { it } + fadeIn(roll)) togetherWith
                            (slideOutVertically(tween(520, index * 50, EaseOut)) { -it } + fadeOut(roll)) using
                            SizeTransform(clip = true)
                    },
                    label = "digit",
                ) { shown ->
                    Text(
                        "$shown",
                        color = color,
                        style = style.copy(
                            fontSize = size,
                            lineHeight = size * 1.12f,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawnCheck(color: Color, modifier: Modifier) {
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(480, 120, EaseOut)) }
    val whole = remember { Path() }
    val part = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(modifier) {
        whole.rewind()
        whole.moveTo(size.width * 0.16f, size.height * 0.54f)
        whole.lineTo(size.width * 0.40f, size.height * 0.77f)
        whole.lineTo(size.width * 0.86f, size.height * 0.27f)
        measure.setPath(whole, false)
        part.rewind()
        measure.getSegment(0f, measure.length * drawn.value, part)
        drawPath(part, color, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Goes from 0 to 1 forever. With animations turned off in Android it rests at 1. */
@Composable
private fun rememberLoop(millis: Int, label: String): State<Float> =
    rememberInfiniteTransition(label).animateFloat(0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing)), label)

private fun DrawScope.drawFill(path: Path, level: Float, phase: Float?, color: Color) {
    if (level <= 0f) return
    val surface = size.height * (1f - level)
    // Flat again near the top, where the crests would be cut off.
    val height = if (phase == null) 0f else 5.dp.toPx() * minOf(1f, (1f - level) * 10f)
    val step = 6.dp.toPx()
    path.rewind()
    path.moveTo(0f, size.height)
    var x = 0f
    while (x < size.width + step) {
        path.lineTo(x, surface + height * sin(2 * PI * (x / size.width * 1.5 + (phase ?: 0f))).toFloat())
        x += step
    }
    path.lineTo(x, size.height)
    path.close()
    drawPath(path, color)
}

private fun DrawScope.drawSweep(position: Float, color: Color) {
    val band = size.width * 0.6f
    val left = -band + position * (size.width + band)
    drawRect(
        Brush.horizontalGradient(
            0f to Color.Transparent, 0.5f to color.copy(alpha = 0.14f), 1f to Color.Transparent,
            startX = left, endX = left + band,
        ),
        topLeft = Offset(left, 0f),
        size = Size(band, size.height),
    )
}
