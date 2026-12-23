package app.sakinalauncher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.navigation.findNavController
import androidx.work.Configuration
import androidx.work.WorkManager
import app.sakinalauncher.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * The system file picker is another activity, so opening it stops the launcher. Settings
 * must survive that, or the picked file never reaches it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsBackupLifecycleTest {

    private lateinit var controller: ActivityController<MainActivity>
    private lateinit var activity: MainActivity

    @Before
    fun openSettings() {
        val app = RuntimeEnvironment.getApplication()
        // Robolectric does not run the startup provider that normally initializes
        // WorkManager; it throws if an earlier test already did this.
        runCatching { WorkManager.initialize(app, Configuration.Builder().build()) }
        // A first run would open the launcher chooser and pollute the started activities.
        Prefs(app).firstOpen = false

        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        activity = controller.get()
        idle()
        activity.findNavController(R.id.nav_host_fragment).navigate(R.id.settingsFragment)
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        idle()
    }

    private fun currentDestination() =
        activity.findNavController(R.id.nav_host_fragment).currentDestination?.id

    private fun nextPickerIntent(): Intent =
        shadowOf(activity).nextStartedActivityForResult.intent

    private fun leaveForPicker() {
        controller.userLeaving().pause().stop()
        idle()
    }

    private fun returnFromPicker(picker: Intent, resultCode: Int, data: Intent?) {
        controller.restart()
        if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) controller.start()
        controller.resume()
        shadowOf(activity).receiveResult(picker, resultCode, data)
        idle()
    }

    private fun backupFile() = Intent().setData(Uri.parse("content://app.sakinalauncher.test/backup.json"))

    @Test
    fun settingsStaysOpenBehindTheExportPickerAndReceivesTheResult() {
        click(R.id.exportConfig)
        val picker = nextPickerIntent()
        assertEquals("android.intent.action.CREATE_DOCUMENT", picker.action)

        leaveForPicker()
        assertEquals(R.id.settingsFragment, currentDestination())

        returnFromPicker(picker, Activity.RESULT_OK, backupFile())
        assertFalse(activity.suppressHomeOnBackground)
        assertEquals(R.id.settingsFragment, currentDestination())
    }

    /** File work runs on a background thread and posts its toast back. */
    private fun waitForToast(expected: String) {
        val deadline = System.currentTimeMillis() + 5_000
        while (ShadowToast.getTextOfLatestToast() != expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            idle()
        }
        assertEquals(expected, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun aBackupWrittenThroughThePickerRestoresTheSettingsWhenImported() {
        val app = RuntimeEnvironment.getApplication()
        val uri = Uri.parse("content://app.sakinalauncher.test/backup.json")
        val file = ByteArrayOutputStream()
        shadowOf(app.contentResolver).registerOutputStream(uri, file)
        Prefs(app).homeAppsNum = 7
        Prefs(app).textSizeScale = 1.0f

        click(R.id.exportConfig)
        var picker = nextPickerIntent()
        leaveForPicker()
        returnFromPicker(picker, Activity.RESULT_OK, backupFile())
        waitForToast("Settings exported")

        Prefs(app).homeAppsNum = 2
        shadowOf(app.contentResolver).registerInputStream(uri, ByteArrayInputStream(file.toByteArray()))
        click(R.id.importConfig)
        picker = nextPickerIntent()
        leaveForPicker()
        returnFromPicker(picker, Activity.RESULT_OK, backupFile())
        ShadowDialog.getLatestDialog().findViewById<View>(R.id.dialogPositive).performClick()
        waitForToast("Settings imported")

        assertEquals(7, Prefs(app).homeAppsNum)
        assertEquals(1.0f, Prefs(app).textSizeScale, 0f)
    }

    @Test
    fun leavingTheLauncherClosesThePendingImportQuestion() {
        click(R.id.importConfig)
        val picker = nextPickerIntent()
        leaveForPicker()
        returnFromPicker(picker, Activity.RESULT_OK, backupFile())
        val question = ShadowDialog.getLatestDialog()
        assertTrue(question.isShowing)

        leaveForPicker()

        assertFalse(question.isShowing)
    }

    @Test
    fun cancellingTheExportPickerRestoresReturningHomeOnLeave() {
        click(R.id.exportConfig)
        val picker = nextPickerIntent()
        leaveForPicker()

        returnFromPicker(picker, Activity.RESULT_CANCELED, null)

        assertFalse(activity.suppressHomeOnBackground)
        assertEquals(R.id.settingsFragment, currentDestination())
        leaveForPicker()
        assertEquals(R.id.mainFragment, currentDestination())
    }

    @Test
    fun pickingAFileToImportAsksForConfirmation() {
        click(R.id.importConfig)
        val picker = nextPickerIntent()
        assertEquals("android.intent.action.OPEN_DOCUMENT", picker.action)

        leaveForPicker()
        assertEquals(R.id.settingsFragment, currentDestination())

        returnFromPicker(picker, Activity.RESULT_OK, backupFile())
        assertFalse(activity.suppressHomeOnBackground)
        val title = ShadowDialog.getLatestDialog().findViewById<TextView>(R.id.dialogTitle)
        assertEquals("Import settings?", title.text.toString())
    }

    @Test
    fun cancellingTheImportPickerClearsTheSuppression() {
        click(R.id.importConfig)
        val picker = nextPickerIntent()
        leaveForPicker()

        returnFromPicker(picker, Activity.RESULT_CANCELED, null)

        assertFalse(activity.suppressHomeOnBackground)
        assertEquals(R.id.settingsFragment, currentDestination())
    }

    @Test
    fun missingExportPickerShowsAnExportErrorAndClearsTheSuppression() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)

        click(R.id.exportConfig)

        assertFalse(activity.suppressHomeOnBackground)
        assertEquals("Could not export settings", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun missingImportPickerShowsAPickerErrorAndClearsTheSuppression() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)

        click(R.id.importConfig)

        assertFalse(activity.suppressHomeOnBackground)
        assertEquals("Could not open the file picker", ShadowToast.getTextOfLatestToast())
    }
}
