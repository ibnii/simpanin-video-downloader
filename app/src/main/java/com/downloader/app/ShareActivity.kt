package com.downloader.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Takes a shared link to the tabs. Without it, sharing could open a second copy of the tabs inside the other app's task. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(MainActivity.openIntent(this, intent.getStringExtra(Intent.EXTRA_TEXT)))
        finish()
    }
}
