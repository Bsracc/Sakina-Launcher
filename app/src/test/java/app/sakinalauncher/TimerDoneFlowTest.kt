package app.sakinalauncher

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.CountDownTimer
import android.view.View
import android.widget.TextView
import app.sakinalauncher.data.NotePanelMode
import app.sakinalauncher.timer.TimerService
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.shadows.ShadowSettings
import org.robolectric.util.ReflectionHelpers

/** What happens when the focus timer runs out while another app is open. */
class TimerDoneFlowTest : LauncherFlowTest() {

    @Test
    fun addTimeInTheLauncherAsksForTheNewDuration() {
        prefs.productiveLastMode = NotePanelMode.NOTES.name
        controller.newIntent(Intent().putExtra(TimerService.EXTRA_SHOW_TIMER_DONE, true))
        settle()

        dialog().findViewById<View>(R.id.dialogPositive).performClick()
        settle()

        assertEquals(R.id.notePanelFragment, navController().currentDestination?.id)
        assertEquals(
            activity.getString(R.string.duration),
            dialog().findViewById<TextView>(R.id.dialogTitle).text.toString(),
        )
    }

    private fun finishTimer(): ServiceController<TimerService> {
        prefs.pomodoroTimerEndElapsedRealtime = 1L // already over
        val service = Robolectric.buildService(TimerService::class.java).create().startCommand(0, 1)
        // Robolectric never runs a CountDownTimer by itself.
        val countdown = ReflectionHelpers.getField<CountDownTimer>(service.get(), "countdown")
        shadowOf(countdown).invokeFinish()
        repeat(2) { settle() }
        return service
    }

    private val manager get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Test
    fun withoutOverlayPermissionTheAlertCanAppearOnScreen() {
        val service = finishTimer()

        val alert = shadowOf(manager).allNotifications.single()
        assertEquals(
            NotificationManager.IMPORTANCE_HIGH,
            manager.getNotificationChannel(alert.channelId).importance,
        )
        service.destroy()
    }

    @Test
    fun aPopupThatAndroidRemovesLeavesANotificationBehind() {
        ShadowSettings.setCanDrawOverlays(true)
        val service = finishTimer()
        assertEquals(1, shadowOf(manager).allNotifications.size)

        // Android stops the idle service after a minute, and the popup goes with it.
        service.destroy()

        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun answeringThePopupRemovesItsNotification() {
        ShadowSettings.setCanDrawOverlays(true)
        val service = finishTimer()
        val popup = ReflectionHelpers.getField<View>(service.get(), "overlayView")

        popup.findViewById<View>(R.id.dialogNegative).performClick()

        assertEquals(0, shadowOf(manager).allNotifications.size)
        service.destroy()
    }
}
