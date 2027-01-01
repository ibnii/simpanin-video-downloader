package com.downloader.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.downloader.app.ui.common.speedLabel

enum class GuideState {
    /** Until the saved answer is read, so the guide never flashes by. */
    UNKNOWN,

    /** Opens with the first video that can play. */
    NEW,
    OPEN,
    SEEN,
}

/**
 * Explains the gestures on top of the player. Opens by itself the first time, but not for TalkBack, where the gestures
 * are different. [canShow] is false on pages without a video.
 */
@Composable
internal fun GestureGuide(
    state: GuideState,
    canShow: Boolean,
    isDrama: Boolean,
    landscape: Boolean,
    fastSpeed: Float,
    onOpen: () -> Unit,
    onClose: () -> Unit,
) {
    val isExploring = isTouchExplorationOn()
    LaunchedEffect(state, canShow, isExploring) { if (state == GuideState.NEW && canShow && !isExploring) onOpen() }
    val isOpen = state == GuideState.OPEN
    AnimatedVisibility(isOpen, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        val currentOnClose by rememberUpdatedState(onClose)
        BackHandler(isOpen, onClose)
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f))
                // Also keeps every touch away from the player below.
                .pointerInput(Unit) { detectTapGestures { currentOnClose() } }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            // Scrolls on a phone on its side and in a large font, while the button stays in sight.
            Column(
                Modifier.weight(1f, fill = false).widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Cara memakai",
                    Modifier.semantics { heading() },
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                )
                gestures(isDrama, landscape, fastSpeed).forEach { (gesture, result) ->
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(gesture, color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text(result, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Button(onClose) { Text("Mengerti") }
        }
    }
}

/** Every gesture with what it does. */
internal fun gestures(isDrama: Boolean, landscape: Boolean, fastSpeed: Float): List<Pair<String, String>> = listOfNotNull(
    "Ketuk" to if (landscape) "Tampilkan atau sembunyikan kontrol" else "Jeda atau putar",
    "Ketuk dua kali" to "Mundur ${SkipTaps.STEP_SECONDS} detik di kiri, maju ${SkipTaps.STEP_SECONDS} detik di kanan",
    "Tahan" to "Putar dengan kecepatan ${speedLabel(fastSpeed)} selama ditahan",
    "Geser ke kiri atau kanan" to "Mundur atau maju",
    if (isDrama) "Geser ke atas atau bawah" to "Episode berikutnya atau sebelumnya" else null,
)
