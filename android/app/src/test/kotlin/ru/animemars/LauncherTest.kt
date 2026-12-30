package ru.animemars

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** На рабочем столе должен быть ровно один значок. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherTest {
    @Test
    fun singleLauncherIcon() {
        val context = ApplicationProvider.getApplicationContext<App>()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        val found = context.packageManager.queryIntentActivities(intent, 0)
        assertEquals(listOf("ru.animemars.IconMars"), found.map { it.activityInfo.name })
    }
}
