package app.sakinalauncher

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every control can be hit with a thumb and is announced by TalkBack. */
@GraphicsMode(GraphicsMode.Mode.NATIVE) // measures text with the real fonts
class TouchTargetTest : LauncherFlowTest() {

    private fun View.controls(): List<View> = when {
        !isShown -> emptyList()
        else -> listOf(this).filter { isClickable && hasOnClickListeners() } +
            ((this as? ViewGroup)?.children?.flatMap { it.controls() } ?: emptySequence())
    }

    private fun View.isNamed(): Boolean = !contentDescription.isNullOrBlank() ||
        (this is TextView && (text.isNotBlank() || !hint.isNullOrBlank())) ||
        (this is ViewGroup && children.any { it.isNamed() })

    private fun View.problem(): String? {
        val density = resources.displayMetrics.density
        val name = if (id == View.NO_ID) javaClass.simpleName else resources.getResourceEntryName(id)
        val size = "${(width / density).toInt()}x${(height / density).toInt()}dp"
        return when {
            width < MIN_DP * density || height < MIN_DP * density -> "$name is $size"
            !isNamed() -> "$name has no name"
            else -> null
        }
    }

    private fun assertControlsUsable(screen: String, root: View = activity.window.decorView) {
        val problems = root.controls().mapNotNull { it.problem() }
        assertEquals("$screen: ${problems.joinToString()}", 0, problems.size)
    }

    private fun open(destination: Int) {
        navController().navigate(destination)
        settle()
    }

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        settle()
    }

    @Test
    fun settings() {
        open(R.id.settingsFragment)
        assertControlsUsable("Settings")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-hdpi")
    fun settingsInLandscape() {
        open(R.id.settingsFragment)
        assertControlsUsable("Settings in landscape")
    }

    @Test
    fun tappingALabelChangesItsSetting() {
        open(R.id.settingsFragment)
        val value = activity.findViewById<TextView>(R.id.statusBar)
        val before = value.text.toString()

        (value.parent as View).performClick()

        assertNotEquals(before, value.text.toString())
    }

    @Test
    fun productivePanel() {
        open(R.id.notePanelFragment)
        assertControlsUsable("Notes")
        click(R.id.timerTab)
        assertControlsUsable("Timer")
        click(R.id.timerStart)
        assertControlsUsable("Running timer")
    }

    @Test
    fun muslimCenter() {
        open(R.id.muslimCenterFragment)
        assertControlsUsable("Muslim Center")
        click(R.id.morningDhikrCard)
        assertControlsUsable("Dhikr")
    }

    private companion object {
        const val MIN_DP = 44
    }
}
