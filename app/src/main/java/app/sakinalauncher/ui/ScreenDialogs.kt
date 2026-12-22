package app.sakinalauncher.ui

import android.app.Dialog
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.sakinalauncher.helper.AppDialog
import app.sakinalauncher.helper.showAppListDialog

/**
 * [AppDialog.create] for a dialog that belongs to this screen: it closes when the screen
 * does. The launcher returns to Home while dialogs are up, and one that stayed open would
 * act on a screen that no longer exists.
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
    onSelected: (Int) -> Unit,
): Dialog = requireContext().showAppListDialog(title, options, onSelected = onSelected)
    .also { closeWithScreen(it) }

private fun Fragment.closeWithScreen(dialog: Dialog) {
    viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = dialog.dismiss()
    })
}
