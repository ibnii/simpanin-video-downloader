package com.downloader.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.MainScreen
import com.downloader.app.ui.common.DownloaderTheme

class MainActivity : ComponentActivity() {
    private var sharedText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Leaving earlier would flash the default theme before the chosen one.
        var settingsLoaded = false
        splash.setKeepOnScreenCondition { !settingsLoaded }
        // After a rotation the same intent comes back, but its link was already used.
        if (savedInstanceState == null) readSharedText(intent)
        val container = (application as DownloaderApp).container
        if (savedInstanceState == null) container.prepareEngine()
        setContent {
            val loaded by container.loadedSettings.collectAsStateWithLifecycle()
            val settings = loaded ?: return@setContent
            settingsLoaded = true
            val dark = settings.theme == ThemeMode.DARK || (settings.theme == ThemeMode.SYSTEM && isSystemInDarkTheme())
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(style, style)
            }
            DownloaderTheme(settings.theme) {
                MainScreen(container, sharedText, onSharedTextUsed = { sharedText = null })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as DownloaderApp).container.library.check()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readSharedText(intent)
    }

    private fun readSharedText(intent: Intent) {
        sharedTextIn(intent.flags, intent.getStringExtra(Intent.EXTRA_TEXT))?.let { sharedText = it }
    }

    companion object {
        /**
         * Opens the tabs in the app's own task, closing a player above them.
         * Has to match the app icon's intent: Android compares the icon with the last intent its task was opened with,
         * and when they differ it puts a second copy of the tabs on top of the player.
         */
        fun openIntent(context: Context, sharedText: String? = null): Intent =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClass(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Intent.EXTRA_TEXT, sharedText)
    }
}

/** Reopening the finished app from the list of recent apps delivers its last share again, but that link was already used. */
internal fun sharedTextIn(flags: Int, text: String?): String? =
    text.takeIf { (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0 }
