package app.sakinalauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderNode
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        /** One object per process: another test class may have made it without the shadow. */
        @BeforeClass
        @AfterClass
        @JvmStatic
        fun forgetSystemBlur() = ReflectionHelpers.setStaticField(
            Class.forName("android.view.CrossWindowBlurListeners"), "sInstance", null
        )
    }

    private fun openFontChoices(blur: Boolean) {
        SwitchableBlur.reset(blur)
        navController().navigate(R.id.settingsFragment)
        settle()
        SwitchableBlur.listeners.clear()
        activity.findViewById<View>(R.id.fontText).performClick()
        settle()
    }

    private fun blurBehind() = dialog().window!!.attributes.run {
        if (flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0) blurBehindRadius else 0
    }

    private fun cardAlpha(): Int {
        val card = dialog().findViewById<View>(R.id.dialogCard).background as GradientDrawable
        return Color.alpha(card.color!!.defaultColor)
    }

    @Test
    fun dialogIsGlassWhenTheSystemCanBlur() {
        openFontChoices(blur = true)
        assertTrue(blurBehind() > 0)
        assertTrue("alpha ${cardAlpha()}", cardAlpha() < 200)
    }

    @Test
    fun dialogStaysNearOpaqueWithoutBlur() {
        openFontChoices(blur = false)
        assertEquals(0, blurBehind())
        assertTrue("alpha ${cardAlpha()}", cardAlpha() > 230)
    }

    @Test
    fun openDialogFollowsTheBlurSetting() {
        openFontChoices(blur = true)
        SwitchableBlur.switchTo(false)
        assertEquals(0, blurBehind())
        assertTrue(cardAlpha() > 230)

        SwitchableBlur.switchTo(true)
        assertTrue(blurBehind() > 0)
        assertTrue(cardAlpha() < 200)
    }

    @Test
    fun closedDialogStopsListening() {
        openFontChoices(blur = true)
        assertEquals(1, SwitchableBlur.listeners.size)
        dialog().dismiss()
        settle()
        assertEquals(0, SwitchableBlur.listeners.size)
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

    @Test
    fun messageCardOverHomeIsGlass() = assertOverlayFrosts(
        activity.findViewById(R.id.messageLayout), activity.findViewById(R.id.nav_host_fragment)
    )

    @Test
    fun accessibilityCardInSettingsIsGlass() {
        navController().navigate(R.id.settingsFragment)
        settle()
        assertOverlayFrosts(activity.findViewById(R.id.accessibilityLayout), activity.findViewById(R.id.scrollView))
    }

    private fun assertOverlayFrosts(overlay: ViewGroup, behind: View) {
        overlay.visibility = View.VISIBLE
        settle()
        assertTrue(hasEffect(behind))
        val card = overlay.getChildAt(0).background as GradientDrawable
        assertTrue(Color.alpha(card.color!!.defaultColor) < 200)

        // Reading the effect removed it, so show the card again before hiding it.
        overlay.visibility = View.GONE
        overlay.visibility = View.VISIBLE
        overlay.visibility = View.GONE
        settle()
        assertFalse(hasEffect(behind))
    }

    /** Views have no getter for it; the node reports whether removing it changed anything. Removes it. */
    private fun hasEffect(view: View): Boolean {
        val node = ReflectionHelpers.getField<RenderNode>(view, "mRenderNode")
        return node.setRenderEffect(null)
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
