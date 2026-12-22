package app.sakinalauncher.ui.view

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.core.view.children
import androidx.core.view.isVisible
import app.sakinalauncher.R
import app.sakinalauncher.helper.GlassBlur

/**
 * A message card laid over a screen in the same window. While it is visible, the views
 * drawn before it are blurred and its card (the only child) is glass, like the dialogs.
 *
 * Window blur cannot do this: it reaches what is behind the window, not the views in it.
 * Below Android 12 the card keeps the near-opaque background from its layout.
 */
class FrostedOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    override fun onFinishInflate() {
        super.onFinishInflate()
        if (GlassBlur.isSupported) getChildAt(0)?.setBackgroundResource(R.drawable.bg_dialog_glass)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (GlassBlur.isSupported) blurSiblings(isVisible)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun blurSiblings(on: Boolean) {
        val siblings = (parent as? ViewGroup)?.children ?: return
        val radius = GlassBlur.RADIUS_CHROME_DP * resources.displayMetrics.density
        val effect = if (on) RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP) else null
        siblings.takeWhile { it !== this }.forEach { it.setRenderEffect(effect) }
    }
}
