package app.sakinalauncher.helper

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import app.sakinalauncher.R
import app.sakinalauncher.data.ProductiveWidgetStore

/**
 * Answers another app's request to pin a shortcut or a widget.
 *
 * A widget needs an id bound to its provider before the request may be accepted, and both
 * binding and the widget's own setup screen can need an answer from the user. So this
 * activity stays open for those steps, and removes the id again if any of them fails.
 */
class PinItemActivity : AppCompatActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val widgetHost by lazy { ProductiveWidgetHostHelper(this, ProductiveWidgetStore(this)) }

    private val bindLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) configureWidget()
        else failWidget(R.string.widget_bind_denied)
    }

    private val configureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) acceptWidget()
        else failWidget(R.string.widget_add_failed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.setBackgroundDrawable(null)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            showToast(getString(R.string.pin_shortcuts_not_supported))
            finish()
            return
        }

        if (savedInstanceState != null) {
            // Recreated while the bind or setup screen is open; its result is still coming.
            widgetId = savedInstanceState.getInt(KEY_WIDGET_ID)
            return
        }

        val request = pinRequest()
        when (request?.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> {
                handleShortcutRequest(request)
                finish()
            }

            LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> bindWidget(request)

            else -> {
                showToast(getString(R.string.invalid_pin_request))
                finish()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_WIDGET_ID, widgetId)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pinRequest(): LauncherApps.PinItemRequest? =
        getSystemService(LauncherApps::class.java).getPinItemRequest(intent)?.takeIf { it.isValid }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun handleShortcutRequest(pinItemRequest: LauncherApps.PinItemRequest) {
        val shortcutInfo = pinItemRequest.shortcutInfo
        if (shortcutInfo != null) {
            val success = pinItemRequest.accept()
            showToast(
                getString(
                    if (success) R.string.shortcut_pinned else R.string.shortcut_pin_failed,
                ),
            )
        } else {
            showToast(getString(R.string.invalid_pin_request))
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun bindWidget(request: LauncherApps.PinItemRequest) {
        val provider = request.getAppWidgetProviderInfo(this)?.provider
        if (provider == null) {
            failWidget(R.string.widget_add_failed)
            return
        }
        widgetId = widgetHost.allocateId()
        if (widgetHost.tryBind(widgetId, provider)) {
            configureWidget()
        } else {
            launchOrElse(bindLauncher::launch, widgetHost.createBindIntent(widgetId, provider)) {
                failWidget(R.string.widget_add_failed)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun configureWidget() {
        val info = widgetHost.providerInfo(widgetId)
        if (info == null || !widgetHost.needsConfigure(info)) {
            acceptWidget()
            return
        }
        // Same as adding from the panel: a widget whose setup can't be opened is kept as is.
        launchOrElse(configureLauncher::launch, widgetHost.createConfigureIntent(widgetId, info)) {
            acceptWidget()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun acceptWidget() {
        // The other app learns its widget's id from these options.
        val accepted = pinRequest()?.accept(bundleOf(AppWidgetManager.EXTRA_APPWIDGET_ID to widgetId))
        if (accepted == true && widgetHost.persistBound(widgetId)) {
            showToast(getString(R.string.widget_pinned))
            finish()
        } else {
            failWidget(R.string.widget_add_failed)
        }
    }

    private fun failWidget(message: Int) {
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) widgetHost.deleteId(widgetId)
        showToast(getString(message))
        finish()
    }

    private fun launchOrElse(launch: (Intent) -> Unit, intent: Intent, onFailure: () -> Unit) {
        try {
            launch(intent)
        } catch (_: RuntimeException) {
            // No such screen (ActivityNotFoundException), or not open to us (SecurityException).
            onFailure()
        }
    }

    private companion object {
        const val KEY_WIDGET_ID = "widget_id"
    }
}
