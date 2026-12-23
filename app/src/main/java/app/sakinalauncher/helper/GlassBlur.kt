package app.sakinalauncher.helper

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.sakinalauncher.R
import java.util.function.Consumer

/**
 * Real backdrop blur for the glass surfaces.
 *
 * Until now "glass" here meant a flat alpha tint: correct for contrast, but the
 * frosted read depends entirely on whether the wallpaper behind it happens to have
 * detail. Over a smooth gradient a tinted panel is indistinguishable from a solid
 * one, which is why the panels looked flat in review.
 *
 * [android.graphics.RenderEffect] (API 31+) blurs whatever is drawn *behind* a view
 * inside the same window, so applying it to the scrim under a panel gives a genuine
 * frosted backdrop at no cost in contrast — the alpha tokens still carry legibility.
 *
 * On API < 31 there is no cheap equivalent (RenderScript is deprecated and a
 * software blur of a full-screen wallpaper drops frames on low-end devices), so
 * those devices keep the tint-only look. That is a deliberate graceful
 * degradation, not a missing feature: min SDK here is 24.
 */
object GlassBlur {

    /** Blur radii in dp, tuned so text stays crisp while the backdrop dissolves. */
    const val RADIUS_PANEL_DP = 28f
    const val RADIUS_CHROME_DP = 18f
    const val RADIUS_DIALOG_DP = 32f

    private const val DIALOG_DIM = 0.55f

    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * Whether the compositor will actually honour a window blur *right now*.
     *
     * API level alone is not enough: a device can ship with
     * `ro.surface_flinger.supports_background_blur=0`, and battery saver / "reduce
     * transparency" turn cross-window blur off at runtime. Writing `window.attributes`
     * costs a full WindowManager relayout, so asking first is cheaper than asking for a
     * blur that will be dropped — and it lets the caller keep the tint-only look
     * instead of a panel that silently loses its frost.
     */
    fun isWindowBlurAvailable(window: Window): Boolean {
        if (!isSupported) return false
        val wm = window.context.getSystemService(WindowManager::class.java) ?: return false
        return wm.isCrossWindowBlurEnabled
    }

    /**
     * Frosts everything drawn *behind the window*, which for a launcher is the system
     * wallpaper.
     *
     * This is the only approach that actually works here. A [android.graphics.RenderEffect]
     * can blur views inside our own hierarchy, but when Sakinah is the default launcher the
     * wallpaper is composited by the system *behind* our translucent window, so it is
     * not in our view tree at all and no in-app effect can touch it.
     *
     * Silently degrades: the device must be API 31+ and the compositor must report blur
     * support — see [isWindowBlurAvailable]. The alpha tokens carry legibility on their
     * own, so losing the blur costs polish, not usability.
     */
    fun applyToWindow(window: Window, radiusDp: Float) {
        if (!isSupported) return
        applyWindowBlur(window, radiusDp)
    }

    fun clearWindow(window: Window) {
        if (!isSupported) return
        applyWindowBlur(window, 0f)
    }

    /**
     * Makes a dialog glass, and follows the system's blur setting while it is up. Only the
     * dialog itself is blurred: its window must be exactly the size of its [card], and the
     * screen around it stays sharp. A full-screen dialog has no card and blurs everything.
     *
     * Without blur the text behind would show through glass, so the card then keeps the
     * near-opaque background from its layout. Call before the dialog is shown.
     */
    fun frostDialog(window: Window, card: View?) {
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setDimAmount(DIALOG_DIM)
        if (isSupported) followBlurSetting(window, card)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun followBlurSetting(window: Window, card: View?) {
        val windowManager = window.context.getSystemService(WindowManager::class.java) ?: return
        val solid = card?.background
        val glassDim = ResourcesCompat.getFloat(window.context.resources, R.dimen.dialog_glass_dim)
        val apply = Consumer<Boolean> { blurred ->
            if (card == null) {
                window.attributes = window.attributes.apply { blurBehind(window.context, blurred) }
            } else {
                // The system rounds the blur to the corners of the window's own background, so
                // the glass has to be drawn there and not by the card.
                card.background = if (blurred) null else solid
                window.setBackgroundDrawable(
                    if (blurred) ResourcesCompat.getDrawable(card.resources, R.drawable.bg_dialog_glass, card.context.theme)
                    else ColorDrawable(Color.TRANSPARENT)
                )
                window.setBackgroundBlurRadius(if (blurred) dialogRadius(window.context) else 0)
            }
            window.setDimAmount(if (blurred) glassDim else DIALOG_DIM)
        }
        apply.accept(windowManager.isCrossWindowBlurEnabled)
        window.decorView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) =
                windowManager.addCrossWindowBlurEnabledListener(apply)

            override fun onViewDetachedFromWindow(v: View) =
                windowManager.removeCrossWindowBlurEnabledListener(apply)
        })
    }

    private fun dialogRadius(context: Context) =
        (RADIUS_DIALOG_DP * context.resources.displayMetrics.density).toInt()

    /**
     * Glass for a full-screen popup added straight to the window manager with [params], which
     * can only blur everything behind it. Call before adding it; it keeps the look it starts with.
     */
    fun frostPopup(params: WindowManager.LayoutParams, card: View) {
        if (!isSupported) return
        val windowManager = card.context.getSystemService(WindowManager::class.java) ?: return
        if (!windowManager.isCrossWindowBlurEnabled) return
        card.setBackgroundResource(R.drawable.bg_dialog_glass)
        params.blurBehind(card.context, true)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun WindowManager.LayoutParams.blurBehind(context: Context, on: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        flags = if (on) flags or flag else flags and flag.inv()
        blurBehindRadius = if (on) dialogRadius(context) else 0
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyWindowBlur(window: Window, radiusDp: Float) {
        val density = window.context.resources.displayMetrics.density
        val px = (radiusDp * density).toInt().coerceAtLeast(0)
        if (window.attributes.blurBehindRadius == px) return
        // Two different APIs, and both are needed.
        //
        // setBackgroundBlurRadius blurs what is behind the window *within the window's
        // own bounds* — that is the one that frosts the wallpaper under a full-screen
        // panel. blurBehindRadius + FLAG_BLUR_BEHIND blurs everything behind the window
        // including outside its bounds, which is what makes the edges of the panel
        // dissolve instead of ending on a hard line.
        window.setBackgroundBlurRadius(px)
        window.attributes = window.attributes.apply { blurBehindRadius = px }
        if (px > 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }
}

/**
 * Frosts the wallpaper for as long as this fragment is resumed, and restores the clear
 * wallpaper when it is not.
 *
 * Panels (Productive, Muslim Center, dhikr reader) want a frosted backdrop; the home
 * screen wants the user's wallpaper untouched, so this is opt-in per fragment and is
 * tied to the resume/pause pair rather than view creation — otherwise a panel left on
 * the back stack would keep the blur on while the home screen is showing.
 */
fun Fragment.frostWallpaperWhileResumed(radiusDp: Float = GlassBlur.RADIUS_PANEL_DP) {
    if (!GlassBlur.isSupported) return
    viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onResume(owner: LifecycleOwner) {
            activity?.window?.let { window ->
                // Re-checked per resume, not once: battery saver can flip cross-window
                // blur off while the panel sits on the back stack.
                if (GlassBlur.isWindowBlurAvailable(window)) {
                    GlassBlur.applyToWindow(window, radiusDp)
                }
            }
        }

        override fun onPause(owner: LifecycleOwner) {
            activity?.window?.let { GlassBlur.clearWindow(it) }
        }
    })
}
