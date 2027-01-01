package com.downloader.app.ui.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.lifecycleScope
import com.downloader.app.DownloaderApp
import com.downloader.app.MainActivity
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.downloads.openInOtherApp
import com.downloader.app.ui.downloads.shareMediaIntent
import kotlinx.coroutines.launch

/** Shows what [AudioService] plays. Leaving it does not stop the music. */
class AudioActivity : ComponentActivity() {
    private val container get() = (application as DownloaderApp).container

    private val viewModel: AudioViewModel by viewModels {
        viewModelFactory {
            initializer {
                AudioViewModel(applicationContext, container, intent.getStringExtra(EXTRA_URI), saved = createSavedStateHandle())
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent {
            val screen by viewModel.screen.collectAsStateWithLifecycle()
            DownloaderTheme(ThemeMode.DARK) {
                when (val shown = screen) {
                    AudioScreen.Loading -> AudioBackground {}
                    is AudioScreen.Closed -> LaunchedEffect(Unit) {
                        shown.message?.let(::showMessage)
                        finish()
                    }
                    is AudioScreen.Ready -> AudioPlayer(shown, viewModel, onBack = ::finish, onShare = ::share, onOpenInOtherApp = ::openInOther)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_URI)?.let(viewModel::open)
    }

    override fun onStart() {
        super.onStart()
        container.library.check()
    }

    private fun share() = lifecycleScope.launch {
        viewModel.trackToShare()?.let { shareMediaIntent(this@AudioActivity, it.uri, it.mimeType, it.title, ::showMessage) }
    }

    private fun openInOther() = lifecycleScope.launch {
        viewModel.trackForOtherApp()?.let { openInOtherApp(this@AudioActivity, it.uri, it.mimeType, ::showMessage) }
    }

    private fun showMessage(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val EXTRA_URI = "uri"

        fun open(context: Context, media: StoredMedia) =
            context.startActivity(Intent(context, AudioActivity::class.java).putExtra(EXTRA_URI, media.uri))

        /** For what is already open. */
        internal fun openCurrent(context: Context) = context.startActivity(Intent(context, AudioActivity::class.java))

        /** For the notification. With the tabs below it, so that Back leads there and the app icon recognises the task. */
        internal fun sessionIntent(context: Context): PendingIntent = PendingIntent.getActivities(
            context,
            0,
            arrayOf(MainActivity.openIntent(context), Intent(context, AudioActivity::class.java)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
