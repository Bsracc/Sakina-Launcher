package app.sakinalauncher

import android.Manifest
import android.os.Looper
import android.view.View
import androidx.navigation.findNavController
import androidx.work.Configuration
import androidx.work.WorkManager
import app.sakinalauncher.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * Android shows a permission question as another activity and tells the launcher the user
 * is leaving. The screen that asked must still be there to act on the answer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionPromptLifecycleTest {

    private lateinit var controller: ActivityController<MainActivity>
    private lateinit var activity: MainActivity

    @Before
    fun openLauncher() {
        val app = RuntimeEnvironment.getApplication()
        runCatching { WorkManager.initialize(app, Configuration.Builder().build()) }
        Prefs(app).firstOpen = false
        shadowOf(app).denyPermissions(
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        activity = controller.get()
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun open(destination: Int) {
        activity.findNavController(R.id.nav_host_fragment).navigate(destination)
        idle()
    }

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        idle()
    }

    private fun currentDestination() =
        activity.findNavController(R.id.nav_host_fragment).currentDestination?.id

    @Test
    fun theTimerStaysOpenBehindTheNotificationQuestion() {
        open(R.id.notePanelFragment)
        click(R.id.timerTab)
        click(R.id.timerStart)

        controller.userLeaving().pause()
        idle()

        assertEquals(R.id.notePanelFragment, currentDestination())
    }

    @Test
    fun settingsStaysOpenBehindTheLocationQuestion() {
        open(R.id.settingsFragment)
        click(R.id.prayerAutoDetect)

        controller.userLeaving().pause()
        idle()

        assertEquals(R.id.settingsFragment, currentDestination())
    }
}
