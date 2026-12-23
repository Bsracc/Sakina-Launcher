package app.sakinalauncher

import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.provider.Settings
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** Asking to become the default launcher. */
class DefaultLauncherFlowTest : LauncherFlowTest() {

    @Before
    fun makeAnotherLauncherTheDefault() {
        val other = ComponentName("com.other", "com.other.Home")
        shadowOf(app.packageManager).run {
            addActivityIfNotPresent(other)
            addIntentFilterForActivity(
                other,
                IntentFilter(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addCategory(Intent.CATEGORY_DEFAULT)
                    priority = 1
                },
            )
        }
    }

    /** Returns the screens opened because of the refusal. */
    private fun askAndRefuseAfter(millis: Long): List<String?> {
        val roles = app.getSystemService(Context.ROLE_SERVICE) as RoleManager
        shadowOf(roles).addAvailableRole(RoleManager.ROLE_HOME)
        ViewModelProvider(activity)[MainViewModel::class.java].resetLauncherLiveData.call()
        val request = shadowOf(activity).nextStartedActivityForResult
        assertEquals("android.app.role.action.REQUEST_ROLE", request.intent.action)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
        generateSequence { shadowOf(activity).nextStartedActivity }.count() // forget the request itself
        shadowOf(activity).receiveResult(request.intent, Activity.RESULT_CANCELED, null)
        return generateSequence { shadowOf(activity).nextStartedActivity }.map { it.action }.toList()
    }

    @Test
    fun whenAndroidNoLongerAsksTheSettingsScreenOpensInstead() {
        assertEquals(listOf(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), askAndRefuseAfter(50))
    }

    @Test
    fun aRefusalByTheUserIsRespected() {
        assertEquals(emptyList<String>(), askAndRefuseAfter(3_000))
    }
}
