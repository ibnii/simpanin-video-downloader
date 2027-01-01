package com.downloader.app

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.downloader.app.ui.common.VideoFrameFetcher
import com.downloader.app.ui.common.VideoFrameKeyer
import kotlinx.coroutines.launch

class DownloaderApp : Application(), SingletonImageLoader.Factory {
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

    override fun newImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(VideoFrameKeyer())
            add(VideoFrameFetcher.Factory())
        }
        .build()
}
