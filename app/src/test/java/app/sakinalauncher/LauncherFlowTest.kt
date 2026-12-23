package app.sakinalauncher

import android.app.Dialog
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Bundle
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.findNavController
import androidx.recyclerview.widget.RecyclerView
import androidx.work.Configuration
import androidx.work.WorkManager
import app.sakinalauncher.data.Constants
import app.sakinalauncher.data.Prefs
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLauncherApps
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.util.concurrent.TimeUnit

/** Robolectric does not implement launching through LauncherApps; record it instead. */
@Implements(LauncherApps::class)
class RecordingLauncherApps : ShadowLauncherApps() {
    @Implementation
    protected fun startMainActivity(component: ComponentName, user: UserHandle, source: Rect?, opts: Bundle?) {
        launched = component
    }

    companion object {
        var launched: ComponentName? = null
    }
}

/** Runs the real launcher with three installed apps: Mail, Chat and Maps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-hdpi", shadows = [RecordingLauncherApps::class])
abstract class LauncherFlowTest {

    protected val app = RuntimeEnvironment.getApplication()
    protected val prefs = Prefs(app)
    protected val me = Process.myUserHandle()
    protected lateinit var controller: ActivityController<MainActivity>
    protected val activity get() = controller.get()

    @Before
    fun startLauncher() {
        // The factory caches the first Application it sees, and Robolectric makes a new one
        // per test: later view models would read the first test's preferences.
        ReflectionHelpers.setStaticField(
            ViewModelProvider.AndroidViewModelFactory::class.java, "_instance", null
        )
        runCatching { WorkManager.initialize(app, Configuration.Builder().build()) }
        RecordingLauncherApps.launched = null
        prefs.firstOpen = false
        prefs.firstSettingsOpen = false
        install("com.mail", "Mail")
        install("com.chat", "Chat")
        install("com.maps", "Maps")
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle()
    }

    private fun install(packageName: String, label: String) {
        val info = ActivityInfo().apply {
            this.packageName = packageName
            name = "$packageName.Main"
            nonLocalizedLabel = label
            applicationInfo = ApplicationInfo().apply {
                this.packageName = packageName
                uid = Process.myUid()
            }
        }
        val states = ReflectionHelpers.callConstructor(
            Class.forName("android.content.pm.IncrementalStatesInfo"),
            ClassParameter.from(Boolean::class.javaPrimitiveType, false),
            ClassParameter.from(Float::class.javaPrimitiveType, 1f),
            ClassParameter.from(Long::class.javaPrimitiveType, 0L),
        )
        val internalClass = Class.forName("android.content.pm.LauncherActivityInfoInternal")
        val internal = internalClass.declaredConstructors
            .first { it.parameterTypes.size == 3 && it.parameterTypes[0] == ActivityInfo::class.java }
            .apply { isAccessible = true }
            .newInstance(info, states, me)
        val activityInfo = LauncherActivityInfo::class.java.declaredConstructors
            .first { it.parameterTypes.size == 2 }
            .apply { isAccessible = true }
            .newInstance(app, internal) as LauncherActivityInfo
        val launcherApps = app.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        shadowOf(launcherApps).addActivity(me, activityInfo)
    }

    /** Lets background loads post back and screen transitions finish. */
    protected fun settle() = repeat(8) {
        shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS)
        Thread.sleep(25)
    }

    protected fun navController() = activity.findNavController(R.id.nav_host_fragment)

    protected fun openDrawer(flag: Int) {
        navController().navigate(R.id.appListFragment, bundleOf(Constants.Key.FLAG to flag))
        ViewModelProvider(activity)[MainViewModel::class.java].getAppList()
        settle()
    }

    /** Home labels react to touch, not to performClick(). */
    protected fun tap(view: View) {
        val now = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            view.dispatchTouchEvent(MotionEvent.obtain(now, now, action, 5f, 5f, 0))
        }
    }

    protected fun dialog(): Dialog = ShadowDialog.getLatestDialog()
    protected fun drawerRows(): List<View> {
        val list = activity.findViewById<RecyclerView>(R.id.recyclerView)
        list.measure(
            View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY),
        )
        list.layout(0, 0, 540, 1200)
        // Children are in drawing order, which is not list order after a row is added or removed.
        return list.children.toList().sortedBy { list.getChildAdapterPosition(it) }
    }

    protected fun lastLaunched(): ComponentName? = RecordingLauncherApps.launched

    protected fun homeSlot1() = activity.findViewById<TextView>(R.id.homeApp1)
}
