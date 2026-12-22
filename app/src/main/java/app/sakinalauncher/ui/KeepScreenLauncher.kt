package app.sakinalauncher.ui

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.fragment.app.Fragment
import app.sakinalauncher.MainActivity

/**
 * Opens something outside the launcher for a result, or asks for a permission, and keeps
 * this screen until the answer arrives.
 *
 * [MainActivity] otherwise returns to Home when the user leaves the launcher, and the
 * result is lost with the screen. Pressing Home still goes Home.
 */
class KeepScreenLauncher<I> internal constructor(
    private val fragment: Fragment,
    private val launcher: ActivityResultLauncher<I>,
) {
    /** Returns false, with nothing left pending, when nothing on the device could open. */
    fun launch(input: I): Boolean {
        fragment.keepScreen(true)
        return runCatching { launcher.launch(input) }
            .onFailure { fragment.keepScreen(false) }
            .isSuccess
    }
}

/**
 * Call while the fragment is being constructed, like `registerForActivityResult`.
 * [onResult] may launch another [KeepScreenLauncher] to continue a chain of requests.
 */
fun <I, O> Fragment.registerForResultKeepingScreen(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit,
): KeepScreenLauncher<I> = KeepScreenLauncher(
    this,
    registerForActivityResult(contract) { result ->
        keepScreen(false)
        onResult(result)
    },
)

private fun Fragment.keepScreen(keep: Boolean) {
    (activity as? MainActivity)?.suppressHomeOnBackground = keep
}
