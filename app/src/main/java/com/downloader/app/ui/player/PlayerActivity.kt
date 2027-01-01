package com.downloader.app.ui.player

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.areNavigationBarsVisible
import androidx.compose.foundation.layout.areStatusBarsVisible
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.downloader.app.DownloaderApp
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.downloads.openInOtherApp
import kotlinx.coroutines.delay

/** Its own activity, so it can turn the screen and hide the system bars without touching the tabs behind it. */
class PlayerActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels {
        viewModelFactory {
            initializer {
                val outside = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }
                val source = if (outside != null) {
                    VideoSource.Outside(outside.toString(), intent.type ?: "video/*")
                } else {
                    VideoSource.Download(intent.getStringExtra(EXTRA_URI).orEmpty())
                }
                PlayerViewModel(applicationContext, (application as DownloaderApp).container, source, saved = createSavedStateHandle())
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!mayPlay(intent.action, intent.data?.scheme)) {
            showMessage("Video ini tidak bisa dibuka di Simpanin")
            finish()
            // Without a view model: Android skips onStart and onStop after this.
            return
        }
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val systemBars = WindowCompat.getInsetsController(window, window.decorView)
        // With transient bars, the first swipe from the edge would only show the bars instead of going back.
        systemBars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        systemBars.hide(WindowInsetsCompat.Type.systemBars())
        setContent {
            // areSystemBarsVisible also asks for a caption bar, which phones do not have.
            val barsVisible = WindowInsets.areStatusBarsVisible || WindowInsets.areNavigationBarsVisible
            LaunchedEffect(barsVisible) {
                if (barsVisible) {
                    delay(BARS_MS)
                    systemBars.hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            val screen by viewModel.screen.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { viewModel.messages.collect(::showMessage) }
            DownloaderTheme(ThemeMode.DARK) {
                when (val shown = screen) {
                    PlayerScreen.Loading -> Unit
                    PlayerScreen.Missing -> LaunchedEffect(Unit) {
                        showMessage("File sudah tidak ada di HP ini")
                        finish()
                    }
                    is PlayerScreen.Drama -> DramaPlayer(
                        shown,
                        viewModel,
                        onBack = ::finish,
                        onOpenInOtherApp = ::openInOther,
                        onTurn = { landscape -> turn(landscape, ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT) },
                    )
                    is PlayerScreen.Video -> VideoPlayer(
                        title = shown.title,
                        poster = shown.uri,
                        viewModel = viewModel,
                        onBack = ::finish,
                        onOpenInOtherApp = ::openInOther,
                        onTurn = { landscape -> turn(landscape, ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT) },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as DownloaderApp).container.library.check()
        viewModel.onStart()
    }

    override fun onStop() {
        viewModel.onStop()
        super.onStop()
    }

    /** Only for keys that nothing on the screen used, such as a focused button. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER ->
                // A key that is held down repeats.
                if (event.repeatCount == 0) viewModel.togglePlay()
            KeyEvent.KEYCODE_DPAD_LEFT -> viewModel.skip(-KEY_SKIP_SECONDS)
            KeyEvent.KEYCODE_DPAD_RIGHT -> viewModel.skip(KEY_SKIP_SECONDS)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_TAB -> {
                viewModel.onKey()
                return super.onKeyDown(keyCode, event)
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        viewModel.onKey()
        return true
    }

    private fun turn(landscape: Boolean, upright: Int) {
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else upright
    }

    private fun openInOther() {
        viewModel.clipForOtherApp()?.let { openInOtherApp(this, it.uri, it.mimeType, ::showMessage) }
    }

    private fun showMessage(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val EXTRA_URI = "uri"
        private const val BARS_MS = 3_000L
        private const val KEY_SKIP_SECONDS = 5

        fun open(context: Context, media: StoredMedia) =
            context.startActivity(Intent(context, PlayerActivity::class.java).putExtra(EXTRA_URI, media.uri))
    }
}

/** Other apps can start the player directly, past the intent filter. A file:// address could not be passed on to another player. */
internal fun mayPlay(action: String?, scheme: String?): Boolean = action != Intent.ACTION_VIEW || scheme == "content"
