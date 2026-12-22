package app.sakinalauncher

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import app.sakinalauncher.data.Constants
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** At the largest text size, a long value must not squeeze its label out of the row. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsTextTest : LauncherFlowTest() {

    @Test
    fun swipeLabelsAreWholeAtLargeText() {
        prefs.textSizeScale = 1.5f
        prefs.appNameSwipeLeft = "Camera"
        prefs.appNameSwipeRight = "Messages"
        prefs.swipeLeftTarget = Constants.SwipeTarget.MUSLIM_CENTER
        prefs.swipeRightTarget = Constants.SwipeTarget.PRODUCTIVE
        controller.recreate()
        navController().navigate(R.id.settingsFragment)
        settle()
        listOf(R.id.swipeLeftApp, R.id.swipeRightApp).forEach { id ->
            val row = activity.findViewById<View>(id).parent as ViewGroup
            row.children.filterIsInstance<TextView>().forEach {
                assertTrue("${it.text}: ${it.layout.height} in ${it.height}", it.layout.height <= it.height)
                assertTrue("${it.text} is broken up", it.lineCount <= it.text.split(" ").size)
            }
        }
    }
}
