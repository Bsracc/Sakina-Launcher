package app.sakinalauncher

import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.TextView
import app.sakinalauncher.data.AppGroupMember
import app.sakinalauncher.data.AppGroupStore
import app.sakinalauncher.data.Constants
import app.sakinalauncher.helper.launchSwipeApp
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.util.concurrent.TimeUnit

/** An app marked mindful pauses before opening, wherever it is opened from. */
class MindfulLaunchFlowTest : LauncherFlowTest() {

    private val chat = ComponentName("com.chat", "com.chat.Main")

    @Before
    fun markChatMindful() {
        prefs.mindfulLaunchEnabled = true
        prefs.mindfulApps = mutableSetOf("com.chat")
        prefs.mindfulDelaySeconds = 3
    }

    private fun waitOutCountdown() =
        shadowOf(Looper.getMainLooper()).idleFor(4, TimeUnit.SECONDS)

    private fun assertCountingDownFor(label: String) {
        assertNull(lastLaunched())
        val shown = ShadowDialog.getLatestDialog()
        assertTrue("no countdown", shown != null && shown.isShowing)
        assertEquals(label, shown.findViewById<TextView>(R.id.mindfulTitle).text.toString())
    }

    private fun putOnHome(name: String, packageName: String) {
        prefs.setHomeSlot(1, name, packageName)
        controller.pause().resume()
        settle()
    }

    private fun tapHomeSlot1() {
        tap(activity.findViewById(R.id.homeApp1))
        settle()
    }

    @Test
    fun fromAHomeSlot() {
        putOnHome("Chat", "com.chat")

        tapHomeSlot1()

        assertCountingDownFor("Chat")
        waitOutCountdown()
        assertEquals(chat, lastLaunched())
    }

    @Test
    fun fromAGroupOnHome() {
        val member = AppGroupMember("com.chat", "com.chat.Main", me.toString())
        val group = AppGroupStore(prefs).create("Social", listOf(member))
        putOnHome(group.name, group.slotReference)

        tapHomeSlot1()
        dialog().findViewById<android.widget.LinearLayout>(R.id.dialogOptions).getChildAt(0).performClick()
        shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS)

        assertCountingDownFor("Chat")
        waitOutCountdown()
        assertEquals(chat, lastLaunched())
    }

    @Test
    fun fromASwipe() {
        prefs.appNameSwipeLeft = "Chat"
        prefs.appPackageSwipeLeft = "com.chat"

        launchSwipeApp(activity, ViewModelProvider(activity)[MainViewModel::class.java], prefs, isLeft = true)
        shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS)

        assertCountingDownFor("Chat")
        waitOutCountdown()
        assertEquals(chat, lastLaunched())
    }

    private fun openChatFromDrawer() {
        openDrawer(Constants.FLAG_LAUNCH_APP)
        drawerRows()[0].findViewById<View>(R.id.appTitle).performClick()
        shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)
    }

    @Test
    fun fromTheDrawerWhichHasAlreadyClosed() {
        openChatFromDrawer()

        assertEquals(R.id.mainFragment, navController().currentDestination?.id)
        assertCountingDownFor("Chat")
        waitOutCountdown()
        assertEquals(chat, lastLaunched())
    }

    @Test
    fun cancellingAfterTheDrawerHasClosedSaysSoAndOpensNothing() {
        openChatFromDrawer()

        dialog().findViewById<View>(R.id.mindfulCancel).performClick()
        waitOutCountdown()

        assertEquals(activity.getString(R.string.mindful_launch_cancelled), ShadowToast.getTextOfLatestToast())
        assertNull(lastLaunched())
    }

    @Test
    fun leavingTheLauncherDropsTheCountdown() {
        putOnHome("Chat", "com.chat")
        tapHomeSlot1()
        val countdown = dialog()

        controller.pause().stop()
        waitOutCountdown()

        assertFalse(countdown.isShowing)
        assertNull(lastLaunched())
    }

    @Test
    fun pressingHomeDropsTheCountdown() {
        putOnHome("Chat", "com.chat")
        tapHomeSlot1()
        val countdown = dialog()

        controller.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        waitOutCountdown()

        assertFalse(countdown.isShowing)
        assertNull(lastLaunched())
    }

    @Test
    fun otherAppsOpenStraightAway() {
        putOnHome("Mail", "com.mail")

        tapHomeSlot1()

        assertEquals(ComponentName("com.mail", "com.mail.Main"), lastLaunched())
        assertNull(ShadowDialog.getLatestDialog())
    }
}
