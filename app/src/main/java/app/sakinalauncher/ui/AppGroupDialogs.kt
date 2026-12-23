package app.sakinalauncher.ui

import android.app.Dialog
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.view.ViewCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import app.sakinalauncher.R
import app.sakinalauncher.data.AppGroup
import app.sakinalauncher.data.AppGroupMember
import app.sakinalauncher.data.AppGroupStore
import app.sakinalauncher.data.AppModel
import app.sakinalauncher.data.Prefs
import app.sakinalauncher.helper.AppDialog
import app.sakinalauncher.helper.FontHelper.withChosenFont
import app.sakinalauncher.helper.dpToPx
import app.sakinalauncher.helper.getAppsList
import app.sakinalauncher.helper.labelWithProfile
import app.sakinalauncher.helper.pressUp
import app.sakinalauncher.helper.resolveGroupApps
import app.sakinalauncher.helper.showAppListDialog
import app.sakinalauncher.helper.showKeyboard
import app.sakinalauncher.helper.showToast
import app.sakinalauncher.helper.toGroupMember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Every dialog for app groups: open one, create, edit apps, rename, delete. Shared by
 * Home, the App Drawer and Settings.
 *
 * The host fragment must call [dismiss] when its view goes away; the launcher pops to
 * Home while dialogs are up, and they would otherwise outlive the screen that opened them.
 */
class AppGroupDialogs(private val fragment: Fragment, private val prefs: Prefs) {

    private val store = AppGroupStore(prefs)
    private var dialog: Dialog? = null
    private var loadJob: Job? = null

    fun dismiss() {
        loadJob?.cancel()
        dialog?.dismiss()
        dialog = null
    }

    /** Lists the group's apps; [onAppPicked] gets the one the user taps. */
    fun open(groupId: String, onAppPicked: (AppModel.App) -> Unit) {
        // Ignore a second tap while the first is still loading.
        if (dialog?.isShowing == true || loadJob?.isActive == true) return
        val group = store.getGroup(groupId) ?: return
        load({ resolveGroupApps(fragment.requireContext().applicationContext, prefs, group) }) { apps ->
            if (apps.isEmpty()) {
                fragment.requireContext().showToast(R.string.app_group_no_apps)
                chooseApps(group.name, group.members) { store.setMembers(group.id, it) }
            } else {
                val context = fragment.requireContext()
                val labels = apps.map { it.labelWithProfile(context) }
                dialog = context.showAppListDialog(group.name, labels) { onAppPicked(apps[it]) }
            }
        }
    }

    /** Asks for a name, then the apps. Nothing is saved if either step is cancelled. */
    fun create(onCreated: (AppGroup) -> Unit) {
        askName(R.string.app_group_new, initial = "") { name ->
            chooseApps(name, emptyList()) { members -> onCreated(store.create(name, members)) }
        }
    }

    /** Edit apps, rename or delete one group. */
    fun manage(groupId: String, onChanged: () -> Unit) {
        val group = store.getGroup(groupId) ?: return
        val context = fragment.requireContext()
        val actions = listOf(R.string.app_group_edit_apps, R.string.app_group_rename, R.string.app_group_delete)
        dialog = context.showAppListDialog(group.name, actions.map(context::getString)) { which ->
            when (actions[which]) {
                R.string.app_group_edit_apps -> chooseApps(group.name, group.members) {
                    store.setMembers(group.id, it)
                    onChanged()
                }

                R.string.app_group_rename -> askName(R.string.app_group_rename, group.name) {
                    store.rename(group.id, it)
                    onChanged()
                }

                R.string.app_group_delete -> confirmDelete(group, onChanged)
            }
        }
    }

    /** Settings entry point: every group, plus creating a new one. */
    fun manageAll(onChanged: () -> Unit) {
        val groups = store.getGroups()
        if (groups.isEmpty()) {
            create { onChanged() }
            return
        }
        val context = fragment.requireContext()
        dialog = context.showAppListDialog(
            context.getString(R.string.app_groups),
            groups.map { it.name } + context.getString(R.string.app_group_new),
        ) { which ->
            if (which < groups.size) manage(groups[which].id, onChanged) else create { onChanged() }
        }
    }

    private fun askName(title: Int, initial: String, onName: (String) -> Unit) {
        val context = fragment.requireContext()
        val input = AppCompatEditText(context).apply {
            TextViewCompat.setTextAppearance(this, R.style.TextMedium)
            setText(initial)
            setSelectAllOnFocus(true)
            hint = context.getString(R.string.app_group_name_hint)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE
            filters = arrayOf(InputFilter.LengthFilter(MAX_NAME_LENGTH))
            setBackgroundResource(R.drawable.bg_note_composer)
            val pad = 14.dpToPx()
            setPadding(pad, pad, pad, pad)
        }
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_app_input, null)
        view.findViewById<TextView>(R.id.dialogTitle).setText(title)
        view.findViewById<LinearLayout>(R.id.dialogInputContainer).addView(input)
        val positive = view.findViewById<TextView>(R.id.dialogPositive).apply { setText(R.string.save) }
        val negative = view.findViewById<TextView>(R.id.dialogNegative).apply { setText(R.string.close) }

        val nameDialog = AppDialog.create(context, view, onShow = { input.showKeyboard() })
        positive.setOnClickListener {
            val name = input.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                context.showToast(R.string.app_group_name_empty)
            } else {
                nameDialog.dismiss()
                onName(name)
            }
        }
        negative.setOnClickListener { nameDialog.dismiss() }
        input.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_DONE).also { if (it) positive.performClick() }
        }
        nameDialog.show()
        dialog = nameDialog
    }

    private fun chooseApps(
        title: String,
        current: List<AppGroupMember>,
        onChosen: (List<AppGroupMember>) -> Unit,
    ) {
        val appContext = fragment.requireContext().applicationContext
        // Hidden apps are offered too, as when picking a Home app.
        load({
            getAppsList(appContext, prefs, includeRegularApps = true, includeHiddenApps = true)
                .filterIsInstance<AppModel.App>()
        }) { apps ->
            if (apps.isEmpty()) fragment.requireContext().showToast(R.string.app_group_load_failed)
            else showAppChoices(title, apps, current, onChosen)
        }
    }

    private fun showAppChoices(
        title: String,
        apps: List<AppModel.App>,
        current: List<AppGroupMember>,
        onChosen: (List<AppGroupMember>) -> Unit,
    ) {
        val context = fragment.requireContext()
        val selected = LinkedHashSet<AppModel.App>()
        // Not on this device now (uninstalled, paused work profile): keep, don't drop on save.
        val unavailable = mutableListOf<AppGroupMember>()
        current.forEach { member ->
            val app = apps.findMember(member)
            if (app != null) selected.add(app) else unavailable.add(member)
        }
        val choices = AppChoiceAdapter(apps.sortedByDescending { it in selected }, selected)

        fun View.showChosenCount() {
            findViewById<TextView>(R.id.chosenCount).text =
                resources.getQuantityString(R.plurals.app_group_app_count, selected.size, selected.size)
        }

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_group_apps, null)
        view.findViewById<TextView>(R.id.dialogTitle).text = title
        val list = view.findViewById<ListView>(R.id.appChoices)
        val empty = view.findViewById<View>(R.id.emptyView)
        val positive = view.findViewById<TextView>(R.id.dialogPositive).apply { setText(R.string.save) }
        val negative = view.findViewById<TextView>(R.id.dialogNegative).apply { setText(R.string.close) }
        view.showChosenCount()
        list.adapter = choices
        list.setOnItemClickListener { _, row, position, _ ->
            choices.toggle(position, row)
            view.showChosenCount()
        }
        view.findViewById<EditText>(R.id.searchInput).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                choices.filter(s?.toString().orEmpty())
                list.isVisible = !choices.isEmpty
                empty.isVisible = choices.isEmpty
            }
        })

        val choiceDialog = AppDialog.create(context, view, matchHeight = true)
        positive.setOnClickListener {
            val members = selected.map { it.toGroupMember() } + unavailable
            if (members.isEmpty()) {
                context.showToast(R.string.app_group_choose_at_least_one)
            } else {
                choiceDialog.dismiss()
                onChosen(members)
            }
        }
        negative.setOnClickListener { choiceDialog.dismiss() }
        choiceDialog.show()
        dialog = choiceDialog
    }

    private fun confirmDelete(group: AppGroup, onDeleted: () -> Unit) {
        val context = fragment.requireContext()
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_app_input, null)
        view.findViewById<TextView>(R.id.dialogTitle).text = group.name
        view.findViewById<View>(R.id.dialogInputContainer).isVisible = false
        view.findViewById<TextView>(R.id.dialogMessage).apply {
            isVisible = true
            setText(R.string.app_group_delete_message)
        }
        val positive = view.findViewById<TextView>(R.id.dialogPositive).apply { setText(R.string.app_group_delete) }
        val negative = view.findViewById<TextView>(R.id.dialogNegative).apply { setText(R.string.close) }
        val confirmDialog = AppDialog.create(context, view)
        positive.setOnClickListener {
            confirmDialog.dismiss()
            store.delete(group.id)
            onDeleted()
        }
        negative.setOnClickListener { confirmDialog.dismiss() }
        confirmDialog.show()
        dialog = confirmDialog
    }

    /**
     * Runs [work] off the main thread, then [show] once the screen is in front. A tap can
     * land while the screen is still animating in, before the fragment is resumed.
     */
    private fun <T> load(work: suspend () -> T, show: (T) -> Unit) {
        loadJob?.cancel()
        loadJob = fragment.viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { work() }
            fragment.viewLifecycleOwner.withResumed { show(result) }
        }
    }

    /** Prefers the exact activity; falls back to the package, as an update can rename it. */
    private fun List<AppModel.App>.findMember(member: AppGroupMember): AppModel.App? {
        val candidates = filter { it.appPackage == member.packageName && it.user.toString() == member.user }
        return candidates.firstOrNull { it.activityClassName == member.activityClassName }
            ?: candidates.firstOrNull()
    }

    private class AppChoiceAdapter(
        private val apps: List<AppModel.App>,
        private val selected: MutableSet<AppModel.App>,
    ) : BaseAdapter() {

        private var shown = apps

        fun filter(query: String) {
            val text = query.trim()
            shown = if (text.isEmpty()) apps else apps.filter { it.appLabel.contains(text, ignoreCase = true) }
            notifyDataSetChanged()
        }

        fun toggle(position: Int, row: View) {
            val app = shown[position]
            if (!selected.remove(app)) selected.add(app)
            bindCheck(row, app in selected)
            if (app in selected) row.findViewById<View>(R.id.appChoiceCheck).apply {
                scaleX = 0.7f
                scaleY = 0.7f
                pressUp()
            }
        }

        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView ?: LayoutInflater.from(parent.context)
                .inflate(R.layout.item_group_app_choice, parent, false).withChosenFont()
            val app = shown[position]
            row.findViewById<TextView>(R.id.appChoiceLabel).text = app.labelWithProfile(row.context)
            bindCheck(row, app in selected)
            return row
        }

        private fun bindCheck(row: View, checked: Boolean) {
            row.findViewById<View>(R.id.appChoiceLabel).isSelected = checked
            row.findViewById<View>(R.id.appChoiceCheckBg).isSelected = checked
            row.findViewById<View>(R.id.appChoiceCheckGlyph).isInvisible = !checked
            ViewCompat.setStateDescription(
                row,
                row.context.getString(
                    if (checked) R.string.app_group_selected_desc else R.string.app_group_not_selected_desc
                ),
            )
        }
    }

    private companion object {
        const val MAX_NAME_LENGTH = 40
    }
}
