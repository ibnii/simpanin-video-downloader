package com.downloader.app

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ShareActivityTest {
    private val app = RuntimeEnvironment.getApplication()
    private val link = "https://youtu.be/dQw4w9WgXcQ"
    private val tabs = ComponentName(app, MainActivity::class.java)
    private val appIcon = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(tabs)
    private val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)

    @Test
    fun `a share goes to the tabs in the app's own task`() {
        val activity = Robolectric.buildActivity(ShareActivity::class.java, share).create().get()

        val opened = shadowOf(activity).nextStartedActivity
        assertEquals(tabs, opened.component)
        assertEquals(link, opened.getStringExtra(Intent.EXTRA_TEXT))
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(flags, opened.flags and flags)
        assertTrue(activity.isFinishing)
    }

    /** Otherwise the app icon puts a second copy of the tabs on top of the player. */
    @Test
    fun `the tabs are opened with the same intent as by the app icon`() {
        assertTrue(appIcon.filterEquals(MainActivity.openIntent(app, link)))
        assertTrue(appIcon.filterEquals(MainActivity.openIntent(app)))
    }

    @Test
    fun `the manifest keeps the player under the app icon and shares outside its task`() {
        val main = app.packageManager.getActivityInfo(tabs, 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, main.launchMode)

        val target = app.packageManager.queryIntentActivities(Intent(share).setPackage(app.packageName), 0).single().activityInfo
        assertEquals(ShareActivity::class.java.name, target.name)
        assertNull(target.taskAffinity?.ifEmpty { null })
        assertEquals(app.applicationInfo.loadLabel(app.packageManager).toString(), target.loadLabel(app.packageManager).toString())
    }
}
