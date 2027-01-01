package com.downloader.app.ui.common

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.downloader.app.core.WaitReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Short messages at the bottom of the main screen. A new one takes the place of the one before. */
class Messages(private val scope: CoroutineScope, val host: SnackbarHostState = SnackbarHostState()) {
    fun show(text: String) {
        show(text, null) {}
    }

    /** [onAction] runs when the user presses [actionLabel], for example to undo what [text] tells. */
    fun show(text: String, actionLabel: String?, onAction: () -> Unit) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val duration = if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Long
            if (host.showSnackbar(text, actionLabel, duration = duration) == SnackbarResult.ActionPerformed) onAction()
        }
    }
}

/** Null outside the main screen, for example in previews. */
val LocalMessages = staticCompositionLocalOf<Messages?> { null }

/** Why queued downloads are not running. Narrow it down with [WaitReason.of]. */
val LocalNetworkWait = compositionLocalOf { WaitReason.TURN }
