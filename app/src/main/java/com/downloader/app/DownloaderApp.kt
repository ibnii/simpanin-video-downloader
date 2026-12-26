package com.downloader.app

import android.app.Application
import kotlinx.coroutines.launch

class DownloaderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.scope.launch {
            container.ready.join()
            container.manager.resume()
        }
    }
}
