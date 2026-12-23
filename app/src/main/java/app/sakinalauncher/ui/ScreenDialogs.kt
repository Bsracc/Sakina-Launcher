package app.sakinalauncher.ui

import android.app.Dialog
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.sakinalauncher.helper.AppDialog
import app.sakinalauncher.helper.messageDialog
import app.sakinalauncher.helper.showAppListDialog

/**
 * [AppDialog.create], closed together with this screen. The launcher can return to Home
 * while a dialog is up, and its buttons would then act on a screen that is gone.
 */
fun Fragment.screenDialog(
    contentView: View,
    matchHeight: Boolean = false,
    widthScale: Float? = null,
    onShow: ((Dialog) -> Unit)? = null,
): Dialog = AppDialog.create(requireContext(), contentView, matchHeight, widthScale, onShow)
    .also { closeWithScreen(it) }

/** [showAppListDialog], closed together with this screen like [screenDialog]. */
fun Fragment.showScreenListDialog(
    title: CharSequence,
    options: List<CharSequence>,
    current: Int? = null,
    onSelected: (Int) -> Unit,
): Dialog = requireContext().showAppListDialog(title, options, current, onSelected = onSelected)
    .also { closeWithScreen(it) }

/** [messageDialog] with a Close button, closed together with this screen like [screenDialog]. */
fun Fragment.screenMessageDialog(
    title: CharSequence,
    message: CharSequence,
    action: CharSequence,
    onAction: () -> Unit,
): Dialog = requireContext().messageDialog(title, message, action, closable = true, onAction)
    .also { closeWithScreen(it) }

private fun Fragment.closeWithScreen(dialog: Dialog) {
    viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = dialog.dismiss()
    })
}
