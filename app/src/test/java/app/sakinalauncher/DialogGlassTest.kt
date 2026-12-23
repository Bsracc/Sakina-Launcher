package app.sakinalauncher

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import app.sakinalauncher.data.Constants
import app.sakinalauncher.helper.AppDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.Executor
import java.util.function.Consumer

/** Lets a test switch the system's window blur on and off, as battery saver does. */
@Implements(className = "android.view.CrossWindowBlurListeners", isInAndroidSdk = false)
class SwitchableBlur {
    @Implementation
    protected fun isCrossWindowBlurEnabled(): Boolean = enabled

    @Implementation
    protected fun addListener(executor: Executor, listener: Consumer<Boolean>) {
        listeners += listener
    }

    @Implementation
    protected fun removeListener(listener: Consumer<Boolean>) {
        listeners -= listener
    }

    companion object {
        private var enabled = false
        val listeners = mutableListOf<Consumer<Boolean>>()

        fun reset(on: Boolean) {
            enabled = on
            listeners.clear()
        }

        fun switchTo(on: Boolean) {
            enabled = on
            listeners.toList().forEach { it.accept(on) }
        }
    }
}

/** Dialogs are glass while the system can blur behind them, and near-opaque while it cannot. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [RecordingLauncherApps::class, SwitchableBlur::class])
class DialogGlassTest : LauncherFlowTest() {

    companion object {
        private val systemBlur = Class.forName("android.view.CrossWindowBlurListeners")

        /** One object per process: another test class may have made it without the shadow. */
        @BeforeClass
        @JvmStatic
        fun giveTheDeviceBlur() {
            ReflectionHelpers.setStaticField(systemBlur, "sInstance", null)
            ReflectionHelpers.setStaticField(systemBlur, "CROSS_WINDOW_BLUR_SUPPORTED", true)
        }

        @AfterClass
        @JvmStatic
        fun takeItAway() {
            ReflectionHelpers.setStaticField(systemBlur, "sInstance", null)
            ReflectionHelpers.setStaticField(systemBlur, "CROSS_WINDOW_BLUR_SUPPORTED", false)
        }
    }

    private fun openFontChoices(blur: Boolean) {
        SwitchableBlur.reset(blur)
        navController().navigate(R.id.settingsFragment)
        settle()
        SwitchableBlur.listeners.clear()
        activity.findViewById<View>(R.id.fontText).performClick()
        settle()
    }

    private fun card() = dialog().findViewById<View>(R.id.dialogCard)

    /** The glass is the window's background, so the card must not paint one over it. */
    private fun assertGlass() {
        assertTrue(ReflectionHelpers.getField<Int>(dialog().window, "mBackgroundBlurRadius") > 0)
        assertNull(card().background)
        assertScreenAroundIsSharp()
    }

    private fun assertSolid() {
        assertEquals(0, ReflectionHelpers.getField<Int>(dialog().window, "mBackgroundBlurRadius"))
        val alpha = Color.alpha((card().background as GradientDrawable).color!!.defaultColor)
        assertTrue("alpha $alpha", alpha > 230)
    }

    private fun assertScreenAroundIsSharp() =
        assertEquals(0, dialog().window!!.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND)

    @Test
    fun dialogIsGlassWhenTheSystemCanBlur() {
        openFontChoices(blur = true)
        assertGlass()
    }

    @Test
    fun dialogStaysNearOpaqueWithoutBlur() {
        openFontChoices(blur = false)
        assertSolid()
    }

    @Test
    fun openDialogFollowsTheBlurSetting() {
        openFontChoices(blur = true)
        SwitchableBlur.switchTo(false)
        assertSolid()

        SwitchableBlur.switchTo(true)
        assertGlass()
    }

    @Test
    fun closedDialogStopsListening() {
        openFontChoices(blur = true)
        assertTrue(SwitchableBlur.listeners.isNotEmpty())
        dialog().dismiss()
        settle()
        assertEquals(0, SwitchableBlur.listeners.size)
    }

    /** The blur fills the window, so a tall dialog's window may not reach past its card. */
    @Test
    fun tallDialogIsOnlyAsLargeAsItsCard() {
        SwitchableBlur.reset(true)
        val view = activity.layoutInflater.inflate(R.layout.dialog_group_apps, null)
        val dialog = AppDialog.create(activity, view, matchHeight = true)
        dialog.show()
        settle()
        assertGlass()
        val screen = activity.resources.displayMetrics
        assertTrue(dialog.window!!.attributes.width in 1 until screen.widthPixels)
        assertTrue(dialog.window!!.attributes.height in 1 until screen.heightPixels)
        val margins = card().layoutParams as ViewGroup.MarginLayoutParams
        assertEquals(0, margins.leftMargin + margins.topMargin + margins.rightMargin + margins.bottomMargin)
    }

    @Test
    fun choiceListMarksOnlyTheCurrentChoice() {
        prefs.fontFamily = Constants.FontFamily.OUTFIT
        openFontChoices(blur = true)
        val rows = dialog().findViewById<ViewGroup>(R.id.dialogOptions).children.map { it as TextView }.toList()
        val marked = rows.filter { it.isSelected }
        assertEquals(listOf(activity.getString(R.string.font_outfit)), marked.map { it.text.toString() })
        assertEquals(marked, rows.filter { it.compoundDrawablesRelative[2] != null })
    }

    @Test
    fun aboutIsAGlassDialogThatHomeCloses() {
        SwitchableBlur.reset(true)
        ViewModelProvider(activity)[MainViewModel::class.java].showDialog.value = Constants.Dialog.ABOUT
        settle()
        assertGlass()
        val open = dialog()
        controller.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        settle()
        assertFalse(open.isShowing)
    }

    @Test
    fun accessibilityNoticeIsAGlassDialog() {
        SwitchableBlur.reset(true)
        navController().navigate(R.id.settingsFragment)
        settle()
        activity.findViewById<View>(R.id.toggleLock).performClick()
        settle()
        assertGlass()
        assertTrue(dialog().findViewById<View>(R.id.dialogLink).isVisible)
    }

    @Test
    fun lightGlassIsReadableOnAnyWallpaper() = assertReadable(Configuration.UI_MODE_NIGHT_NO, Color.BLACK)

    @Test
    fun darkGlassIsReadableOnAnyWallpaper() = assertReadable(Configuration.UI_MODE_NIGHT_YES, Color.WHITE)

    @Test
    fun lightPanelsAreReadableOnAnyWallpaper() = assertPanelsReadable(Configuration.UI_MODE_NIGHT_NO)

    @Test
    fun darkPanelsAreReadableOnAnyWallpaper() = assertPanelsReadable(Configuration.UI_MODE_NIGHT_YES)

    /** Every full-screen panel, bare and with a card or a well on it, down to dimmed text. */
    private fun assertPanelsReadable(night: Int) {
        val context = themed(night)
        listOf(Color.BLACK, Color.WHITE).forEach { wallpaper ->
            val panel = ColorUtils.compositeColors(themeColor(context, R.attr.glassScrim), wallpaper)
            val card = ColorUtils.compositeColors(themeColor(context, R.attr.glassRaised), panel)
            val well = ColorUtils.compositeColors(themeColor(context, R.attr.glassSunken), panel)
            listOf(panel, card, well).forEach {
                assertContrast(4.5, themeColor(context, R.attr.primaryColorTrans80), it)
            }
        }
    }

    /** Blur leaves flat colour, so black and white are the two ends of what can be behind. */
    private fun assertReadable(night: Int, ink: Int) {
        val context = themed(night)
        assertEquals(ink, themeColor(context, R.attr.primaryColor))
        val glass = ContextCompat.getColor(context, R.color.dialogGlass)
        val dim = ResourcesCompat.getFloat(context.resources, R.dimen.dialog_glass_dim)
        val shade = Color.argb((dim * 255).toInt(), 0, 0, 0)
        listOf(Color.BLACK, Color.WHITE).forEach { wallpaper ->
            val card = ColorUtils.compositeColors(glass, ColorUtils.compositeColors(shade, wallpaper))
            assertContrast(7.0, themeColor(context, R.attr.primaryColor), card)
            assertContrast(4.5, themeColor(context, R.attr.primaryColorTrans80), card)
        }
    }

    private fun themed(night: Int): Context {
        val config = Configuration(app.resources.configuration).apply { uiMode = night }
        return ContextThemeWrapper(app.createConfigurationContext(config), R.style.AppTheme)
    }

    private fun assertContrast(least: Double, ink: Int, card: Int) {
        val contrast = ColorUtils.calculateContrast(ink, card)
        assertTrue("$contrast on ${Integer.toHexString(card)}", contrast >= least)
    }

    private fun themeColor(context: Context, attr: Int): Int {
        val value = TypedValue()
        assertTrue(context.theme.resolveAttribute(attr, value, true))
        return value.data
    }
}
