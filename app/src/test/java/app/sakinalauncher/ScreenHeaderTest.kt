package app.sakinalauncher

import android.graphics.Rect
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.sakinalauncher.data.Constants
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Back is in the same place on every screen behind Home, and leads to where the user came from. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenHeaderTest : LauncherFlowTest() {

    private fun bounds(id: Int) = Rect().also { activity.findViewById<View>(id).getGlobalVisibleRect(it) }

    @Test
    fun everyScreenHasTheSameHeader() {
        val headers = listOf(
            R.id.settingsFragment, R.id.notePanelFragment, R.id.muslimCenterFragment, R.id.dhikrPagerFragment,
        ).map { screen ->
            navController().navigate(screen)
            settle()
            val header = Triple(bounds(R.id.btnBack), bounds(R.id.title).left, bounds(R.id.title).centerY())
            activity.findViewById<View>(R.id.btnBack).performClick()
            settle()
            assertEquals(R.id.mainFragment, navController().currentDestination?.id)
            header
        }
        assertEquals(headers.toString(), 1, headers.toSet().size)
    }

    @Test
    fun everyScreenUsesTheChosenFont() {
        prefs.fontFamily = Constants.FontFamily.SERIF
        listOf(R.id.settingsFragment, R.id.notePanelFragment, R.id.muslimCenterFragment, R.id.dhikrPagerFragment).forEach {
            navController().navigate(it)
            settle()
            assertEquals(Typeface.SERIF, activity.findViewById<TextView>(R.id.title).typeface)
            navController().popBackStack()
            settle()
        }
    }

    @Test
    fun theDrawerAndDialogsUseTheChosenFontToo() {
        prefs.fontFamily = Constants.FontFamily.SERIF
        openDrawer(Constants.FLAG_LAUNCH_APP)
        assertSerif(drawerRows().first().findViewById(R.id.appTitle))

        navController().navigate(R.id.settingsFragment)
        settle()
        (activity.findViewById<View>(R.id.homeHijriDate).parent as View).performClick()
        settle()
        assertSerif(dialog().findViewById(R.id.dialogTitle))
        assertSerif(dialog().findViewById<ViewGroup>(R.id.dialogOptions).getChildAt(0) as TextView)
    }

    /** In any weight. */
    private fun assertSerif(view: TextView) =
        assertEquals(Typeface.create(Typeface.SERIF, view.typeface.style), view.typeface)

    /** As when the phone turns dark while the launcher follows the system theme. */
    @Test
    fun everyScreenSurvivesARestart() {
        listOf(R.id.settingsFragment, R.id.notePanelFragment, R.id.muslimCenterFragment, R.id.dhikrPagerFragment, R.id.appListFragment).forEach {
            navController().navigate(it)
            settle()
            controller.recreate()
            settle()
            assertEquals(it, navController().currentDestination?.id)
            navController().popBackStack(R.id.mainFragment, false)
            settle()
        }
    }

    @Test
    fun theProductiveTitleStaysWhileTheTabsChange() {
        navController().navigate(R.id.notePanelFragment)
        settle()
        listOf(R.id.todoTab, R.id.timerTab, R.id.notesTab).forEach {
            activity.findViewById<View>(it).performClick()
            settle()
            assertEquals("Productive", activity.findViewById<TextView>(R.id.title).text.toString())
        }
    }
}
