package com.downloader.app.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.WaitReason
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.fillWithWater
import com.downloader.app.ui.common.label
import com.downloader.app.ui.common.rememberLoop
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class WaitStage(val text: String) {
    QUEUED(WaitReason.TURN.label()),
    NEEDS_WIFI(WaitReason.WIFI.label()),
    NEEDS_INTERNET(WaitReason.INTERNET.label()),
    PREPARING("Menyiapkan video"),
    DOWNLOADING("Mengunduh"),
    FINISHING("Hampir selesai, merapikan video");

    val needsNetwork: Boolean get() = this == NEEDS_WIFI || this == NEEDS_INTERNET
    val isWaiting: Boolean get() = this == QUEUED || needsNetwork
}

/**
 * Null when nothing is being downloaded. [isRequested] covers the moment before there is a record.
 * [network] is what holds up the whole queue.
 */
internal fun waitStage(record: DownloadRecord?, isRequested: Boolean, network: WaitReason = WaitReason.TURN): WaitStage? {
    val progress = record?.progress ?: 0
    return when {
        record?.status == DownloadStatus.QUEUED -> when (network.of(record.spec.platform)) {
            WaitReason.TURN -> WaitStage.QUEUED
            WaitReason.WIFI -> WaitStage.NEEDS_WIFI
            WaitReason.INTERNET -> WaitStage.NEEDS_INTERNET
        }
        record?.status == DownloadStatus.RUNNING && progress >= 99 -> WaitStage.FINISHING
        record?.status == DownloadStatus.RUNNING && progress > 0 -> WaitStage.DOWNLOADING
        record?.status == DownloadStatus.RUNNING || isRequested -> WaitStage.PREPARING
        else -> null
    }
}

/** Between 0 and 1, for a download at [percent]: the preparation before it counts as well. */
internal fun overallProgress(percent: Int): Float =
    PREPARING_SHARE + (1 - PREPARING_SHARE) * percent.coerceIn(0, 100) / 100

/** Shown while an episode downloads. The poster gets its colours back from the bottom up, and splashes when tapped. */
@Composable
internal fun DownloadWait(
    number: Int,
    stage: WaitStage,
    progress: Int,
    poster: Any?,
    frame: Any?,
    /** The episode one swipe back, if that one can be watched. */
    previous: Int?,
    /** Nothing moves while the page waits outside the screen. */
    isVisible: Boolean,
    onCancel: (() -> Unit)?,
) {
    val filled = remember { Animatable(0f) }
    LaunchedEffect(stage, progress, isVisible) {
        when {
            stage.isWaiting -> Unit
            // Reports nothing, yet often takes longer than the download, so its share is filled by the clock.
            stage == WaitStage.PREPARING -> if (isVisible) {
                filled.animateTo(maxOf(filled.value, PREPARING_SHARE), tween(PREPARING_MS, easing = LinearOutSlowInEasing))
            }
            !isVisible -> filled.snapTo(maxOf(filled.value, overallProgress(progress)))
            // Reports in jumps.
            else -> filled.animateTo(maxOf(filled.value, overallProgress(progress)), tween(900, easing = FastOutSlowInEasing))
        }
    }
    val percent by remember { derivedStateOf { (filled.value * 100).roundToInt() } }
    val isMoving = !stage.isWaiting
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // A phone on its side has no height for the poster above the text.
        val isBeside = maxHeight < 480.dp && maxWidth > maxHeight
        val posterHeight = if (isBeside) maxHeight * 0.6f else minOf(280.dp, maxHeight * 0.36f)
        val posterPart: @Composable () -> Unit = {
            FillingPoster(poster, frame, isVisible, { filled.value }, Modifier.height(posterHeight).aspectRatio(3f / 4f))
        }
        val details: @Composable ColumnScope.() -> Unit = {
            Text(
                "Episode $number",
                Modifier.padding(top = if (isBeside) 0.dp else 24.dp),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stage.text,
                Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            // Always takes its place, so nothing below it jumps.
            Text(
                "$percent%",
                Modifier
                    .padding(top = 12.dp)
                    .graphicsLayer { alpha = if (isMoving) 1f else 0f }
                    .clearAndSetSemantics {},
                color = Color.White,
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            )
            val bar = Modifier.fillMaxWidth().padding(top = 8.dp)
            // Without a network nothing happens, so nothing moves either.
            if (isMoving || stage.needsNetwork || !isVisible) LinearProgressIndicator({ filled.value }, bar, drawStopIndicator = {}) else LinearProgressIndicator(bar)
            Hints(stage, previous, isVisible, Modifier.padding(top = 20.dp))
            Box(Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                if (onCancel != null) TextButton(onCancel) { Text("Batalkan") }
            }
        }
        // Scrolls, because large text may still not fit.
        val scrolling = Modifier.verticalScroll(rememberScrollState())
        if (isBeside) {
            Row(
                scrolling.padding(horizontal = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                posterPart()
                Column(Modifier.width(300.dp), horizontalAlignment = Alignment.CenterHorizontally, content = details)
            }
        } else {
            Column(scrolling.widthIn(max = 360.dp).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                posterPart()
                details()
            }
        }
    }
}

@Composable
private fun Hints(stage: WaitStage, previous: Int?, isVisible: Boolean, modifier: Modifier) {
    val hints = waitHints(stage, previous)
    var index by remember(hints) { mutableIntStateOf(0) }
    LaunchedEffect(hints, isVisible) {
        while (isVisible) {
            delay(HINT_MS)
            index++
        }
    }
    Crossfade(hints[index % hints.size], modifier.heightIn(min = 40.dp), tween(500), label = "hint") { hint ->
        Text(
            hint,
            Modifier.fillMaxWidth(),
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** What is worth knowing meanwhile, most useful first. */
internal fun waitHints(stage: WaitStage, previous: Int?): List<String> {
    val back = previous?.let { "Geser ke bawah untuk ulangi Episode $it." }
    return when (stage) {
        WaitStage.NEEDS_WIFI -> listOfNotNull(
            "Unduhan mulai sendiri begitu HP tersambung ke Wi-Fi.",
            "Mau pakai data seluler? Matikan \"Hanya lewat Wi-Fi\" di Pengaturan.",
            back,
        )
        WaitStage.NEEDS_INTERNET -> listOfNotNull(
            "Unduhan mulai sendiri begitu internet tersambung lagi.",
            "Periksa Wi-Fi atau data seluler di HP ini.",
            back,
        )
        else -> listOfNotNull(
            "Episode ini langsung diputar begitu selesai.",
            "Ketuk posternya sambil menunggu.",
            back,
            "Boleh ditinggal, unduhannya tetap berjalan.",
        )
    }
}

private class Splash(val center: Offset) {
    val spread = Animatable(0f)
}

@Composable
private fun FillingPoster(poster: Any?, frame: Any?, isVisible: Boolean, level: () -> Float, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val wave = if (isVisible) rememberLoop(2200, "wave") else null
    val sway = remember { Animatable(0f) }
    var splashes by remember { mutableStateOf(emptyList<Splash>()) }
    val water = remember { Path() }
    val gray = remember { Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) } }
    val shine = MaterialTheme.colorScheme.primary
    MediaThumbnail(
        poster,
        MediaKind.VIDEO,
        modifier
            .clip(MaterialTheme.shapes.large)
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val splash = Splash(position)
                    splashes = splashes + splash
                    scope.launch {
                        splash.spread.animateTo(1f, tween(900))
                        splashes = splashes - splash
                    }
                    scope.launch {
                        sway.snapTo(1f)
                        sway.animateTo(0f, tween(1800))
                    }
                }
            }
            .drawWithContent {
                drawContext.canvas.saveLayer(size.toRect(), gray)
                drawContent()
                drawContext.canvas.restore()
                drawRect(Color.Black.copy(alpha = 0.55f))
                val filled = level()
                val height = (4 + 12 * sway.value).dp.toPx()
                // Before the first percent there is a little water at the bottom, so there is something to play with.
                water.fillWithWater(size, 0.06f + 0.94f * filled, wave?.value ?: 0f, height * minOf(1f, (1f - filled) * 10f), 4.dp.toPx())
                clipPath(water) { this@drawWithContent.drawContent() }
                if (filled < 1f) drawPath(water, shine.copy(alpha = 0.8f), style = Stroke(2.dp.toPx()))
                splashes.forEach {
                    val spread = it.spread.value
                    drawCircle(
                        Color.White.copy(alpha = 0.6f * (1f - spread)),
                        radius = size.width * 0.6f * spread,
                        center = it.center,
                        style = Stroke(3.dp.toPx()),
                    )
                }
            }
            .clearAndSetSemantics {},
        fallback = frame,
    )
}

private const val HINT_MS = 4_000L
private const val PREPARING_SHARE = 0.3f
private const val PREPARING_MS = 12_000
