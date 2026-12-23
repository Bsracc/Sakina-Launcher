package app.sakinalauncher

import android.content.Intent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pressing Home closes the screen. A dialog left behind would crash on its next button. */
class ScreenDialogTest : LauncherFlowTest() {

    private fun openScreen(destination: Int) {
        navController().navigate(destination)
        settle()
    }

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        settle()
    }

    private fun assertHomeCloses() {
        val open = dialog()
        assertTrue(open.isShowing)

        controller.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        settle()

        assertEquals(R.id.mainFragment, navController().currentDestination?.id)
        assertFalse(open.isShowing)
    }

    @Test
    fun homeClosesTheTimerDuration() {
        openScreen(R.id.notePanelFragment)
        click(R.id.timerTab)
        click(R.id.timerValue)
        assertHomeCloses()
    }

    @Test
    fun homeClosesAListOfChoicesInSettings() {
        openScreen(R.id.settingsFragment)
        click(R.id.fontText)
        assertHomeCloses()
    }
}
