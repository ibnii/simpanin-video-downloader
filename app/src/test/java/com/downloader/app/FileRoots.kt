package com.downloader.app

import android.net.Uri
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowContentResolver

/**
 * FileProvider remembers its folders in a static field, but Robolectric gives every test new ones. Creating the
 * provider again makes it forget them.
 */
fun forgetFileRoots() {
    ShadowContentResolver.getProvider(Uri.parse("content://${RuntimeEnvironment.getApplication().packageName}.files"))
}
