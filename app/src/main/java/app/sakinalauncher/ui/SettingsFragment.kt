package app.sakinalauncher.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.bundleOf
import androidx.core.os.LocaleListCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import app.sakinalauncher.BuildConfig
import app.sakinalauncher.MainActivity
import app.sakinalauncher.MainViewModel
import app.sakinalauncher.R
import app.sakinalauncher.data.AppGroupStore
import app.sakinalauncher.data.ConfigBackup
import app.sakinalauncher.data.Constants
import app.sakinalauncher.data.NotePanelMode
import app.sakinalauncher.data.Prefs
import app.sakinalauncher.data.muslim.GlobalPrayerLocation
import app.sakinalauncher.data.muslim.HijriDate
import app.sakinalauncher.data.muslim.PrayerApiClient
import app.sakinalauncher.data.muslim.PrayerCity
import app.sakinalauncher.data.muslim.PrayerProvider
import app.sakinalauncher.data.muslim.PrayerTimeRepository
import app.sakinalauncher.data.muslim.PrayerTimeStore
import app.sakinalauncher.databinding.FragmentSettingsBinding
import app.sakinalauncher.helper.FontHelper
import app.sakinalauncher.helper.ScreenTimeGoal
import app.sakinalauncher.helper.addPressScale
import app.sakinalauncher.helper.addSystemBarInsetsPadding
import app.sakinalauncher.helper.animateAlpha
import app.sakinalauncher.helper.appUsagePermissionGranted
import app.sakinalauncher.helper.applyGlassInk
import app.sakinalauncher.helper.frostWallpaperWhileResumed
import app.sakinalauncher.helper.getColorFromAttr
import app.sakinalauncher.helper.isAccessServiceEnabled
import app.sakinalauncher.helper.isEinkDisplay
import app.sakinalauncher.helper.isSakinaDefault
import app.sakinalauncher.helper.isTablet
import app.sakinalauncher.helper.openAppInfo
import app.sakinalauncher.helper.openUrl
import app.sakinalauncher.helper.PrayerLocationHelper
import app.sakinalauncher.helper.showToast
import app.sakinalauncher.listener.DeviceAdmin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.abs

class SettingsFragment : Fragment(), View.OnClickListener, View.OnLongClickListener {

    private lateinit var prefs: Prefs
    private lateinit var groupDialogs: AppGroupDialogs
    private lateinit var prayerStore: PrayerTimeStore
    private lateinit var prayerRepository: PrayerTimeRepository
    private lateinit var viewModel: MainViewModel
    private lateinit var deviceManager: DevicePolicyManager
    private lateinit var componentName: ComponentName
    private var cachedKemenagCities: List<PrayerCity>? = null

    private val exportLauncher =
        registerForResultKeepingScreen(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data ?: return@registerForResultKeepingScreen
            if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForResultKeepingScreen
            lifecycleScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        requireContext().contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(ConfigBackup(requireContext()).exportJson().toByteArray())
                        } != null
                    }.getOrDefault(false)
                }
                if (isAdded) {
                    if (ok) requireContext().showToast(R.string.export_config_done)
                    else requireContext().showToast(R.string.export_config_failed)
                }
            }
        }

    private val importLauncher =
        registerForResultKeepingScreen(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data ?: return@registerForResultKeepingScreen
            if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForResultKeepingScreen
            showImportConfirm(uri)
        }

    private val locationPermissionLauncher =
        registerForResultKeepingScreen(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted.values.any { it }) {
                autoDetectPrayerRegion()
            } else {
                prayerStore.autoDetectLocation = false
                populatePrayerRegion()
                requireContext().showToast(getString(R.string.location_permission_denied))
            }
        }

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        frostWallpaperWhileResumed()
        prefs = Prefs(requireContext())
        groupDialogs = AppGroupDialogs(this, prefs)
        prayerStore = PrayerTimeStore(requireContext())
        prayerRepository = PrayerTimeRepository(PrayerApiClient.api, PrayerApiClient.aladhanApi, prayerStore)
        viewModel = activity?.run {
            ViewModelProvider(this)[MainViewModel::class.java]
        } ?: throw Exception("Invalid Activity")
        viewModel.isSakinaDefault()

        deviceManager = requireContext().getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        componentName = ComponentName(requireContext(), DeviceAdmin::class.java)
        checkAdminPermission()

        // Once the user has reached Settings, the first-run home tips have served
        // their purpose. Clear the flag so the tips never appear again.
        prefs.firstSettingsOpen = false

        binding.homeAppsNum.text = prefs.homeAppsNum.toString()
        populateAppGroups()
        binding.hiddenAppsValue.text = prefs.hiddenApps.size.toString()
        populateProMessage()
        populateKeyboardText()
        populateScreenTimeOnOff()
        populateMindfulSettings()
        populateOverlayPermission()
        populateScreenTimeGoal()
        populateLockSettings()
        populateHomeButtonRecents()
        populateWallpaperText()
        populateSolidBackground()
        populateAppThemeText()
        populateLanguage()
        populateTextSize()
        populateFontText()
        populateAlignment()
        populateStatusBar()
        populateDateTime()
        populateSwipeApps()
        populatePrayerRegion()
        populateSwipeDownAction()
        populateActionHints()
        populateProductiveSettings()
        initClickListeners()
        initObservers()
        binding.settingsContent.addSystemBarInsetsPadding(applyBottom = false)
        binding.scrollView.addSystemBarInsetsPadding(applyTop = false, applySides = false)
        initSectionTabs(openAt = arguments?.getInt(Constants.Key.SETTINGS_TAB))
        // Only for the first visit: on the way back from another screen the user keeps their place.
        arguments?.remove(Constants.Key.SETTINGS_TAB)

        FontHelper.applyFont(binding.root, prefs)

        // Fade the dim overlay in when entering settings, and fade it back out
        // on exit. Duration is deliberately long enough to be clearly visible.
        binding.settingsDim.alpha = 0f
        binding.settingsDim.animate()
            .alpha(1f)
            .setDuration(SETTINGS_DIM_DURATION)
            .start()

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            val dim = _binding?.settingsDim
            if (dim == null) {
                isEnabled = false
                requireActivity().onBackPressedDispatcher.onBackPressed()
                return@addCallback
            }
            // Disable callback first to prevent recursion, then fade out dim
            // and pop back simultaneously so text + dim disappear together
            isEnabled = false
            dim.animate()
                .alpha(0f)
                .setDuration(SETTINGS_DIM_DURATION)
                .start()
            // Pop immediately so the fragment exit transition overlaps with dim fade
            if (isAdded) findNavController().popBackStack()
        }
    }

    override fun onStart() {
        super.onStart()
        // Not in onViewCreated: when the activity is recreated here, that runs before its
        // window has content, and touching the bars then crashes.
        applyStatusBar()
    }

    private fun sectionTabs(): List<Pair<TextView, View>> = listOf(
        binding.tabHome to binding.sectionHome,
        binding.tabAppearance to binding.sectionAppearance,
        binding.tabGestures to binding.sectionGestures,
        binding.tabMuslim to binding.sectionMuslim,
        binding.tabProductive to binding.sectionProductive,
        binding.tabMindful to binding.sectionMindful,
        binding.tabGeneral to binding.sectionGeneral,
    )

    /**
     * The tabs jump to a section, and follow the list when it scrolls. A short last section
     * cannot reach the top, so the tapped tab stays selected until the next scroll.
     */
    @SuppressLint("ClickableViewAccessibility") // only watches; the ScrollView still handles the touch
    private fun initSectionTabs(openAt: Int?) {
        var jumpingTo: Int? = null
        fun jump(section: View) = section.jumpTop().also { jumpingTo = it.takeIf { it != binding.scrollView.scrollY } }
        sectionTabs().forEach { (tab, section) ->
            tab.addPressScale(0.95f)
            tab.setOnClickListener {
                onClick(tab) // closes an open picker
                selectTab(tab)
                binding.scrollView.smoothScrollTo(0, jump(section))
            }
        }
        binding.scrollView.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_MOVE) jumpingTo = null
            false
        }
        binding.scrollView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            when (jumpingTo) {
                null -> selectTab(tabInView())
                scrollY -> jumpingTo = null
            }
        }
        binding.scrollView.doOnLayout {
            val binding = _binding ?: return@doOnLayout
            val target = sectionTabs().firstOrNull { it.first.id == openAt }
            if (target != null) binding.scrollView.scrollTo(0, jump(target.second))
            selectTab(target?.first ?: tabInView(), animate = false)
        }
    }

    /** Leaves the heading just clear of the list's faded top edge. */
    private fun View.jumpTop(): Int {
        val list = binding.scrollView
        val end = binding.scrollLayout.height + list.paddingTop + list.paddingBottom - list.height
        return (top - list.verticalFadingEdgeLength).coerceIn(0, end.coerceAtLeast(0))
    }

    private fun tabInView(): TextView {
        val list = binding.scrollView
        val atEnd = list.scrollY > 0 && !list.canScrollVertically(1)
        val line = list.scrollY + list.height / 4
        return sectionTabs().run { if (atEnd) last() else last { it.second.top <= line || it == first() } }.first
    }

    private fun selectTab(selected: TextView, animate: Boolean = true) {
        if (selected.isSelected) return
        sectionTabs().forEach { (tab, _) ->
            tab.isSelected = tab == selected
            tab.setBackgroundResource(if (tab == selected) R.drawable.bg_segment_thumb else 0)
            tab.applyGlassInk(tab == selected, animate = animate)
        }
        val strip = binding.sectionTabsScroll
        strip.smoothScrollTo(selected.left - (strip.width - selected.width) / 2, 0)
    }

    override fun onClick(view: View) {
        binding.appsNumSelectLayout.visibility = View.GONE
        binding.appsNumLabel.visibility = View.VISIBLE
        binding.homeAppsNum.visibility = View.VISIBLE
        binding.appThemeSelectLayout.visibility = View.GONE
        binding.swipeDownSelectLayout.visibility = View.GONE
        // Expanding picker grids replace the row they sit in (FrameLayout stacking):
        // the row label and value must go with them or the three layers overlap.
        showThemeRow(true)
        showSwipeDownRow(true)
        if (view.id != R.id.textSizeMinus && view.id != R.id.textSizePlus) {
            if (binding.textSizesLayout.isVisible) {
                binding.textSizesLayout.visibility = View.GONE
                applyTextSizeScale()
            }
            showTextSizeRow(true)
        }
        if (view.id != R.id.alignmentBottom)
            binding.alignmentSelectLayout.visibility = View.GONE
        showAlignmentRow(true)

        when (view.id) {
            R.id.btnBack -> requireActivity().onBackPressedDispatcher.onBackPressed()
            R.id.hiddenAppsValue -> showHiddenApps()
            R.id.moreFeatures -> requireContext().openUrl("https://github.com/Bsraccc1/Sakina-Launcher")
            R.id.screenTimeOnOff -> viewModel.showDialog.postValue(Constants.Dialog.DIGITAL_WELLBEING)
            R.id.mindfulLaunchToggle -> toggleMindfulLaunch()
            R.id.overlayPermissionValue -> openOverlayPermission()
            R.id.mindfulLaunchDelay -> showMindfulDelayPicker()
            R.id.mindfulAppsValue -> showMindfulAppsPicker()
            R.id.screenTimeGoalValue -> showScreenTimeGoalPicker()
            R.id.exportConfig -> exportConfig()
            R.id.importConfig -> importConfig()
            R.id.appInfo -> openAppInfo(requireContext(), Process.myUserHandle(), BuildConfig.APPLICATION_ID)
            R.id.setLauncher -> viewModel.resetLauncherLiveData.call()
            R.id.toggleLock -> toggleLockMode()
            R.id.homeButtonRecents -> toggleHomeButtonRecents()
            R.id.autoShowKeyboard -> toggleKeyboardText()
            R.id.homeAppsNum -> {
                // The numbers grid expands into the same space the label and value
                // occupy; hide them while it is open or the three render on top of
                // each other (same pattern as the alignment/theme pickers).
                binding.appsNumLabel.visibility = View.GONE
                binding.homeAppsNum.visibility = View.GONE
                binding.appsNumSelectLayout.visibility = View.VISIBLE
            }
            R.id.dailyWallpaperUrl -> requireContext().openUrl(prefs.dailyWallpaperUrl)
            R.id.dailyWallpaper -> toggleDailyWallpaperUpdate()
            R.id.solidBackground -> toggleSolidBackground()
            R.id.alignment -> {
                binding.alignmentSelectLayout.visibility = View.VISIBLE
                showAlignmentRow(false)
            }
            R.id.alignmentLeft -> viewModel.updateHomeAlignment(Gravity.START)
            R.id.alignmentCenter -> viewModel.updateHomeAlignment(Gravity.CENTER)
            R.id.alignmentRight -> viewModel.updateHomeAlignment(Gravity.END)
            R.id.alignmentBottom -> updateHomeBottomAlignment()
            R.id.statusBar -> toggleStatusBar()
            R.id.homeClock -> toggleClockOrDate(clock = true)
            R.id.homeDate -> toggleClockOrDate(clock = false)
            R.id.homeHijriDate -> showHijriDatePicker()
            R.id.homeNextPrayer -> toggleNextPrayer()
            R.id.appThemeText -> {
                binding.appThemeSelectLayout.visibility = View.VISIBLE
                showThemeRow(false)
            }
            R.id.themeLight -> updateTheme(AppCompatDelegate.MODE_NIGHT_NO)
            R.id.themeDark -> updateTheme(AppCompatDelegate.MODE_NIGHT_YES)
            R.id.themeSystem -> updateTheme(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            R.id.textSizeValue -> {
                binding.textSizesLayout.visibility = View.VISIBLE
                showTextSizeRow(false)
            }

            R.id.maxApps0 -> updateHomeAppsNum(0)
            R.id.maxApps1 -> updateHomeAppsNum(1)
            R.id.maxApps2 -> updateHomeAppsNum(2)
            R.id.maxApps3 -> updateHomeAppsNum(3)
            R.id.maxApps4 -> updateHomeAppsNum(4)
            R.id.maxApps5 -> updateHomeAppsNum(5)
            R.id.maxApps6 -> updateHomeAppsNum(6)
            R.id.maxApps7 -> updateHomeAppsNum(7)
            R.id.maxApps8 -> updateHomeAppsNum(8)
            R.id.maxApps9 -> updateHomeAppsNum(9)
            R.id.maxApps10 -> updateHomeAppsNum(10)

            R.id.textSizeMinus -> adjustTextSizePreview(-0.1f)
            R.id.textSizePlus -> adjustTextSizePreview(0.1f)

            R.id.swipeLeftApp -> showSwipeTargetPicker(isLeft = true)
            R.id.swipeRightApp -> showSwipeTargetPicker(isLeft = false)
            R.id.swipeDownAction -> {
                binding.swipeDownSelectLayout.visibility = View.VISIBLE
                showSwipeDownRow(false)
            }
            R.id.notifications -> updateSwipeDownAction(Constants.SwipeDownAction.NOTIFICATIONS)
            R.id.search -> updateSwipeDownAction(Constants.SwipeDownAction.SEARCH)
            R.id.prayerRegion -> showPrayerRegionPicker()
            R.id.prayerProvider -> showPrayerProviderPicker()
            R.id.prayerAutoDetect -> autoDetectPrayerRegion()
            R.id.appGroupsValue -> groupDialogs.manageAll { populateAppGroups() }
            R.id.languageText -> showLanguagePicker()
            R.id.fontText -> showFontPicker()
            R.id.productiveDialogWidth -> showProductiveDialogWidthPicker()
            R.id.productiveModuleNotes -> toggleProductiveModule(NotePanelMode.NOTES)
            R.id.productiveModuleTodo -> toggleProductiveModule(NotePanelMode.TODO)
            R.id.productiveModuleTimer -> toggleProductiveModule(NotePanelMode.TIMER)
            R.id.productiveModuleWidgets -> toggleProductiveModule(NotePanelMode.WIDGETS)

            R.id.aboutSakina -> {
                prefs.aboutClicked = true
                viewModel.showDialog.postValue(Constants.Dialog.ABOUT)
            }
        }
    }

    override fun onLongClick(view: View): Boolean {
        when (view.id) {
            R.id.alignment -> {
                prefs.appLabelAlignment = prefs.homeAlignment
                findNavController().navigate(R.id.action_settingsFragment_to_appListFragment)
                requireContext().showToast(getString(R.string.alignment_changed))
            }

            R.id.dailyWallpaper -> removeWallpaper()
            R.id.swipeLeftApp -> showSwipeAppList(isLeft = true)
            R.id.swipeRightApp -> showSwipeAppList(isLeft = false)
            R.id.toggleLock -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        return true
    }

    private fun initClickListeners() {
        binding.btnBack.setOnClickListener(this)
        binding.btnBack.addPressScale(0.9f)
        binding.hiddenAppsValue.setOnClickListener(this)
        binding.scrollLayout.setOnClickListener(this)
        binding.appInfo.setOnClickListener(this)
        binding.setLauncher.setOnClickListener(this)
        binding.aboutSakina.setOnClickListener(this)
        binding.moreFeatures.setOnClickListener(this)
        binding.autoShowKeyboard.setOnClickListener(this)
        binding.toggleLock.setOnClickListener(this)
        binding.homeButtonRecents.setOnClickListener(this)
        binding.homeAppsNum.setOnClickListener(this)
        binding.screenTimeOnOff.setOnClickListener(this)
        binding.mindfulLaunchToggle.setOnClickListener(this)
        binding.overlayPermissionValue.setOnClickListener(this)
        binding.mindfulLaunchDelay.setOnClickListener(this)
        binding.mindfulAppsValue.setOnClickListener(this)
        binding.screenTimeGoalValue.setOnClickListener(this)
        binding.exportConfig.setOnClickListener(this)
        binding.importConfig.setOnClickListener(this)
        binding.dailyWallpaperUrl.setOnClickListener(this)
        binding.dailyWallpaper.setOnClickListener(this)
        binding.solidBackground.setOnClickListener(this)
        binding.alignment.setOnClickListener(this)
        binding.alignmentLeft.setOnClickListener(this)
        binding.alignmentCenter.setOnClickListener(this)
        binding.alignmentRight.setOnClickListener(this)
        binding.alignmentBottom.setOnClickListener(this)
        binding.statusBar.setOnClickListener(this)
        binding.swipeLeftApp.setOnClickListener(this)
        binding.swipeRightApp.setOnClickListener(this)
        binding.prayerRegion.setOnClickListener(this)
        binding.prayerProvider.setOnClickListener(this)
        binding.prayerAutoDetect.setOnClickListener(this)
        binding.swipeDownAction.setOnClickListener(this)
        binding.search.setOnClickListener(this)
        binding.notifications.setOnClickListener(this)
        binding.appThemeText.setOnClickListener(this)
        binding.appGroupsValue.setOnClickListener(this)
        binding.languageText.setOnClickListener(this)
        binding.fontText.setOnClickListener(this)
        binding.productiveDialogWidth.setOnClickListener(this)
        binding.productiveModuleNotes.setOnClickListener(this)
        binding.productiveModuleTodo.setOnClickListener(this)
        binding.productiveModuleTimer.setOnClickListener(this)
        binding.productiveModuleWidgets.setOnClickListener(this)
        binding.themeLight.setOnClickListener(this)
        binding.themeDark.setOnClickListener(this)
        binding.themeSystem.setOnClickListener(this)
        binding.textSizeValue.setOnClickListener(this)

        binding.maxApps0.setOnClickListener(this)
        binding.maxApps1.setOnClickListener(this)
        binding.maxApps2.setOnClickListener(this)
        binding.maxApps3.setOnClickListener(this)
        binding.maxApps4.setOnClickListener(this)
        binding.maxApps5.setOnClickListener(this)
        binding.maxApps6.setOnClickListener(this)
        binding.maxApps7.setOnClickListener(this)
        binding.maxApps8.setOnClickListener(this)
        binding.maxApps9.setOnClickListener(this)
        binding.maxApps10.setOnClickListener(this)

        binding.textSizeMinus.setOnClickListener(this)
        binding.textSizePlus.setOnClickListener(this)

        binding.dailyWallpaper.setOnLongClickListener(this)
        binding.alignment.setOnLongClickListener(this)
        binding.swipeLeftApp.setOnLongClickListener(this)
        binding.swipeRightApp.setOnLongClickListener(this)
        binding.toggleLock.setOnLongClickListener(this)

        listOf(
            binding.homeAppsNum, binding.appGroupsValue, binding.hiddenAppsValue, binding.autoShowKeyboard,
            binding.screenTimeOnOff, binding.screenTimeGoalValue, binding.homeClock,
            binding.homeDate, binding.homeHijriDate, binding.homeNextPrayer,
            binding.alignment, binding.statusBar, binding.dailyWallpaper, binding.solidBackground,
            binding.appThemeText, binding.languageText, binding.fontText, binding.textSizeValue,
            binding.swipeLeftApp, binding.swipeRightApp, binding.swipeDownAction,
            binding.toggleLock, binding.homeButtonRecents, binding.mindfulLaunchToggle,
            binding.mindfulLaunchDelay, binding.mindfulAppsValue, binding.overlayPermissionValue,
            binding.exportConfig, binding.importConfig, binding.setLauncher,
            binding.aboutSakina, binding.moreFeatures, binding.appInfo,
        ).forEach { useWholeRow(it) }
    }

    /** The label becomes part of the touch target, and TalkBack reads it with the value. */
    private fun useWholeRow(value: View) {
        val row = value.parent as View
        row.setOnClickListener { onClick(value) }
        if (value.isLongClickable) row.setOnLongClickListener { onLongClick(value) }
        value.isClickable = false
        value.isLongClickable = false
    }

    private fun initObservers() {
        viewModel.isSakinaDefault.observe(viewLifecycleOwner) {
            if (it) {
                binding.setLauncher.text = getString(R.string.change_default_launcher)
                prefs.toShowHintCounter += 1
            }
        }
        viewModel.homeAppAlignment.observe(viewLifecycleOwner) {
            populateAlignment()
        }
        viewModel.updateSwipeApps.observe(viewLifecycleOwner) {
            populateSwipeApps()
        }
    }

    private fun toggleSwipeLeft() {
        prefs.swipeLeftTarget = if (prefs.swipeLeftTarget == Constants.SwipeTarget.OFF) {
            Constants.SwipeTarget.PRODUCTIVE
        } else {
            Constants.SwipeTarget.OFF
        }
        populateSwipeApps()
    }

    private fun toggleSwipeRight() {
        prefs.swipeRightTarget = if (prefs.swipeRightTarget == Constants.SwipeTarget.OFF) {
            Constants.SwipeTarget.MUSLIM_CENTER
        } else {
            Constants.SwipeTarget.OFF
        }
        populateSwipeApps()
    }

    private fun toggleStatusBar() {
        prefs.showStatusBar = !prefs.showStatusBar
        populateStatusBar()
        applyStatusBar()
    }

    private fun populateStatusBar() {
        binding.statusBar.text = onOff(prefs.showStatusBar)
    }

    private fun applyStatusBar() = if (prefs.showStatusBar) showStatusBar() else hideStatusBar()

    private fun toggleClockOrDate(clock: Boolean) {
        // Their defaults depend on this setting; switching the clock must not change them.
        prefs.showHijriDate = prefs.showHijriDate
        prefs.showNextPrayer = prefs.showNextPrayer
        val shown = prefs.dateTimeVisibility
        prefs.dateTimeVisibility = Constants.DateTime.of(
            time = Constants.DateTime.isTimeVisible(shown) != clock,
            date = Constants.DateTime.isDateVisible(shown) == clock,
        )
        dateTimeChanged()
    }

    private fun toggleNextPrayer() {
        prefs.showNextPrayer = !prefs.showNextPrayer
        if (prefs.showNextPrayer && !prayerRepository.isPlaceKnown)
            requireContext().showToast(R.string.prayer_need_location)
        dateTimeChanged()
    }

    /** Offers the neighbouring days too: the user picks the date their community is on. */
    private fun showHijriDatePicker() {
        val offsets = listOf(-1, 0, 1)
        val now = System.currentTimeMillis()
        val labels = listOf(getString(R.string.off)) + offsets.map { HijriDate.of(now, it).label(resources) }
        val current = if (prefs.showHijriDate) offsets.indexOf(prefs.hijriDateOffset) + 1 else 0
        showScreenListDialog(getString(R.string.hijri_date), labels, current) { which ->
            prefs.showHijriDate = which > 0
            if (which > 0) prefs.hijriDateOffset = offsets[which - 1]
            dateTimeChanged()
        }
    }

    private fun dateTimeChanged() {
        populateDateTime()
        viewModel.toggleDateTime()
    }

    private fun populateDateTime() {
        binding.homeClock.text = onOff(Constants.DateTime.isTimeVisible(prefs.dateTimeVisibility))
        binding.homeDate.text = onOff(Constants.DateTime.isDateVisible(prefs.dateTimeVisibility))
        binding.homeHijriDate.text = onOff(prefs.showHijriDate)
        binding.homeNextPrayer.text = onOff(prefs.showNextPrayer)
    }

    private fun showStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            requireActivity().window.insetsController?.show(WindowInsets.Type.statusBars())
        else
            @Suppress("DEPRECATION", "InlinedApi")
            requireActivity().window.decorView.apply {
                systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            }
    }

    private fun hideStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            requireActivity().window.insetsController?.hide(WindowInsets.Type.statusBars())
        else {
            @Suppress("DEPRECATION")
            requireActivity().window.decorView.apply {
                systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE or View.SYSTEM_UI_FLAG_FULLSCREEN
            }
        }
    }

    private fun showHiddenApps() {
        if (prefs.hiddenApps.isEmpty()) {
            requireContext().showToast(getString(R.string.no_hidden_apps))
            return
        }
        viewModel.getHiddenApps()
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to Constants.FLAG_HIDDEN_APPS)
        )
    }

    private fun checkAdminPermission() {
        val isAdmin: Boolean = deviceManager.isAdminActive(componentName)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P)
            prefs.lockModeOn = isAdmin
    }

    private fun showAccessibilityDialog() {
        val action = if (isAccessServiceEnabled(requireContext())) R.string.disable else R.string.enable
        val dialog = screenMessageDialog(
            getString(R.string.double_tap_lock),
            getString(R.string.accessibility_disclosure),
            getString(action),
            onAction = ::openAccessibilityService,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dialog.findViewById<TextView>(R.id.dialogLink).apply {
                isVisible = true
                setText(R.string.not_working)
                setOnClickListener { requireContext().openUrl(Constants.URL_DOUBLE_TAP) }
            }
        }
        dialog.show()
    }

    private fun openAccessibilityService() {
        // prefs.lockModeOn = true
        populateLockSettings()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun toggleLockMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (!prefs.lockModeOn && !isAccessServiceEnabled(requireContext())) {
                showAccessibilityDialog()
                return
            }
            prefs.lockModeOn = !prefs.lockModeOn
        } else {
            val isAdmin: Boolean = deviceManager.isAdminActive(componentName)
            if (isAdmin) {
                removeActiveAdmin("Admin permission removed.")
                prefs.lockModeOn = false
            } else {
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName)
                intent.putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    getString(R.string.admin_permission_message)
                )
                requireActivity().startActivityForResult(intent, Constants.REQUEST_CODE_ENABLE_ADMIN)
            }
        }
        populateLockSettings()
    }

    private fun removeActiveAdmin(toastMessage: String? = null) {
        try {
            deviceManager.removeActiveAdmin(componentName) // for backward compatibility
            requireContext().showToast(toastMessage)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun removeWallpaper() {
        if (!prefs.dailyWallpaper) return
        prefs.dailyWallpaper = false
        populateWallpaperText()
        viewModel.cancelWallpaperWorker()
    }

    private fun toggleDailyWallpaperUpdate() {
        if (prefs.dailyWallpaper.not() && prefs.appTheme == AppCompatDelegate.MODE_NIGHT_YES && viewModel.isSakinaDefault.value == false) {
            requireContext().showToast(R.string.set_as_default_launcher_first)
            return
        }
        prefs.dailyWallpaper = !prefs.dailyWallpaper
        populateWallpaperText()
        if (prefs.dailyWallpaper) {
            viewModel.setWallpaperWorker()
            showWallpaperToasts()
        } else viewModel.cancelWallpaperWorker()
    }

    private fun showWallpaperToasts() {
        if (isSakinaDefault(requireContext()))
            requireContext().showToast(getString(R.string.your_wallpaper_will_update_shortly))
        else
            requireContext().showToast(getString(R.string.sakina_is_not_default_launcher), Toast.LENGTH_LONG)
    }

    private fun toggleSolidBackground() {
        prefs.solidBackground = !prefs.solidBackground
        populateSolidBackground()
        (activity as? MainActivity)?.applySolidBackground()
    }

    private fun populateSolidBackground() {
        binding.solidBackground.text = getString(
            if (prefs.solidBackground) R.string.on else R.string.off
        )
    }

    private fun updateHomeAppsNum(num: Int) {
        binding.homeAppsNum.text = num.toString()
        binding.appsNumSelectLayout.visibility = View.GONE
        binding.appsNumLabel.visibility = View.VISIBLE
        binding.homeAppsNum.visibility = View.VISIBLE
        prefs.homeAppsNum = num
        viewModel.refreshHome(true)
    }

    /**
     * The picker rows (alignment, theme, text size) are FrameLayouts:
     * the expanding grid stacks on top of the row's label and value. Show the row
     * chrome again when the grid closes, hide it while the grid is open — the same
     * contract the numbers grid already follows.
     */
    private fun showAlignmentRow(show: Boolean) {
        binding.alignmentLabel.visibility = if (show) View.VISIBLE else View.GONE
        binding.alignment.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showSwipeDownRow(show: Boolean) {
        binding.swipeDownLabel.visibility = if (show) View.VISIBLE else View.GONE
        binding.swipeDownAction.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showThemeRow(show: Boolean) {
        binding.appThemeLabel.visibility = if (show) View.VISIBLE else View.GONE
        binding.appThemeText.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showTextSizeRow(show: Boolean) {
        binding.textSizeLabel.visibility = if (show) View.VISIBLE else View.GONE
        binding.textSizeValue.visibility = if (show) View.VISIBLE else View.GONE
    }

    private var pendingTextSizeScale: Float = -1f

    private fun adjustTextSizePreview(delta: Float) {
        val maxScale = if (isTablet(requireContext())) 2.0f else 1.5f
        val current = if (pendingTextSizeScale > 0) pendingTextSizeScale else prefs.textSizeScale
        val newScale = Math.round((current + delta) * 10f) / 10f
        val clamped = newScale.coerceIn(0.5f, maxScale)
        if (clamped == current) return
        pendingTextSizeScale = clamped
        val formatted = String.format(Locale.getDefault(), "%.1f", clamped)
        binding.textSizeValue.text = formatted
        binding.textSizeCurrent.text = formatted
    }

    private fun applyTextSizeScale() {
        if (pendingTextSizeScale < 0 || prefs.textSizeScale == pendingTextSizeScale) {
            pendingTextSizeScale = -1f
            return
        }
        prefs.textSizeScale = pendingTextSizeScale
        pendingTextSizeScale = -1f
        requireActivity().recreate()
    }

    private fun toggleKeyboardText() {
        if (prefs.autoShowKeyboard && prefs.keyboardMessageShown.not()) {
            viewModel.showDialog.postValue(Constants.Dialog.KEYBOARD)
            prefs.keyboardMessageShown = true
        } else {
            prefs.autoShowKeyboard = !prefs.autoShowKeyboard
            populateKeyboardText()
        }
    }

    private fun updateTheme(appTheme: Int) {
        if (AppCompatDelegate.getDefaultNightMode() == appTheme) return
        prefs.appTheme = appTheme
        populateAppThemeText(appTheme)
        setAppTheme(appTheme)
    }

    private fun setAppTheme(theme: Int) {
        if (AppCompatDelegate.getDefaultNightMode() == theme) return
        if (prefs.dailyWallpaper) {
            viewModel.setWallpaperWorker()
        }
        requireActivity().recreate()
    }

    private fun populateAppThemeText(appTheme: Int = prefs.appTheme) {
        binding.appThemeText.text = when (appTheme) {
            AppCompatDelegate.MODE_NIGHT_YES -> getString(R.string.dark)
            AppCompatDelegate.MODE_NIGHT_NO -> getString(R.string.light)
            // "Automatic" alone does not tell the user which theme is actually in effect,
            // so the resolved one is named too. Read from the live configuration rather
            // than the pref, because that is what the user is looking at.
            else -> {
                val night = resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                getString(
                    R.string.theme_automatic_resolved,
                    getString(if (night) R.string.dark else R.string.light),
                )
            }
        }
    }

    private fun populateAppGroups() {
        binding.appGroupsValue.text = AppGroupStore(prefs).getGroups().size.toString()
    }

    private fun populateLanguage() {
        binding.languageText.text = if (isIndonesian()) {
            getString(R.string.language_indonesian)
        } else {
            getString(R.string.language_english)
        }
    }

    private fun isIndonesian(): Boolean {
        val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        return tag.startsWith("in") || tag.startsWith("id")
    }

    private fun showLanguagePicker() {
        val tags = arrayOf("en", "in")
        val labels = listOf(getString(R.string.language_english), getString(R.string.language_indonesian))
        showScreenListDialog(getString(R.string.language), labels, if (isIndonesian()) 1 else 0) { which ->
            // setApplicationLocales restarts the activity on API 33+, and the restart can
            // land before this lambda finishes. Touching `binding` afterwards then hit a
            // destroyed view (NPE in populateLanguage); the recreated fragment repopulates
            // the row in onViewCreated anyway.
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[which]))
            if (isAdded) requireActivity().recreate()
        }
    }

    private fun populateFontText() {
        binding.fontText.text = FontHelper.labelFor(requireContext(), prefs.fontFamily)
    }

    private fun populateProductiveSettings() {
        binding.productiveDialogWidthValue.text = when {
            prefs.productiveDialogWidthScale >= 0.995f -> getString(R.string.dialog_width_100)
            prefs.productiveDialogWidthScale >= 0.85f -> getString(R.string.dialog_width_90)
            prefs.productiveDialogWidthScale >= 0.75f -> getString(R.string.dialog_width_80)
            else -> getString(R.string.dialog_width_70)
        }
        binding.productiveModuleNotesValue.text = onOff(prefs.productiveWidgetNotes)
        binding.productiveModuleTodoValue.text = onOff(prefs.productiveWidgetTodo)
        binding.productiveModuleTimerValue.text = onOff(prefs.productiveWidgetTimer)
        binding.productiveModuleWidgetsValue.text = onOff(prefs.productiveWidgetWidgets)
    }

    private fun onOff(enabled: Boolean): String =
        getString(if (enabled) R.string.on else R.string.off)

    private fun showProductiveDialogWidthPicker() {
        val scales = floatArrayOf(0.70f, 0.80f, 0.90f, 1.0f)
        val labels = listOf(
            getString(R.string.dialog_width_70),
            getString(R.string.dialog_width_80),
            getString(R.string.dialog_width_90),
            getString(R.string.dialog_width_100),
        )
        val current = scales.indices.minBy { abs(scales[it] - prefs.productiveDialogWidthScale) }
        showScreenListDialog(getString(R.string.productive_dialog_width), labels, current) { which ->
            prefs.productiveDialogWidthScale = scales[which]
            populateProductiveSettings()
            // Immediate preview so the chosen % is obviously different.
            previewProductiveDialogWidth(scales[which])
        }
    }

    /** Opens a short-lived Productive-styled dialog at [scale] so width is visible. */
    private fun previewProductiveDialogWidth(scale: Float) {
        val view = layoutInflater.inflate(R.layout.dialog_app_input, null)
        view.findViewById<TextView>(R.id.dialogTitle).text =
            getString(R.string.productive_dialog_width_preview, (scale * 100).toInt())
        view.findViewById<LinearLayout>(R.id.dialogInputContainer).isVisible = false
        val positive = view.findViewById<TextView>(R.id.dialogPositive)
        val negative = view.findViewById<TextView>(R.id.dialogNegative)
        positive.setText(R.string.close)
        negative.isVisible = false
        val dialog = screenDialog(view, widthScale = scale)
        positive.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun toggleProductiveModule(mode: NotePanelMode) {
        val currently = prefs.isProductiveModeEnabled(mode)
        if (!prefs.setProductiveModuleEnabled(mode, !currently)) {
            requireContext().showToast(getString(R.string.productive_keep_one_widget))
            return
        }
        populateProductiveSettings()
    }

    private fun showFontPicker() {
        val values = intArrayOf(
            Constants.FontFamily.SYSTEM,
            Constants.FontFamily.POPPINS,
            Constants.FontFamily.OUTFIT,
            Constants.FontFamily.SERIF,
            Constants.FontFamily.MONOSPACE,
        )
        val labels = values.map { inItsOwnFont(it) }
        showScreenListDialog(getString(R.string.font), labels, values.indexOf(prefs.fontFamily)) { which ->
            if (prefs.fontFamily != values[which]) {
                prefs.fontFamily = values[which]
                populateFontText()
                requireActivity().recreate()
            }
        }
    }

    private fun inItsOwnFont(fontFamily: Int): CharSequence {
        val name = FontHelper.labelFor(requireContext(), fontFamily)
        val typeface = FontHelper.typefaceFor(requireContext(), fontFamily)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || typeface == null) return name
        return SpannableString(name).apply {
            setSpan(TypefaceSpan(typeface), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun populateTextSize() {
        val formatted = String.format(Locale.getDefault(), "%.1f", prefs.textSizeScale)
        binding.textSizeValue.text = formatted
        binding.textSizeCurrent.text = formatted
    }

    private fun populateScreenTimeOnOff() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (requireContext().appUsagePermissionGranted()) binding.screenTimeOnOff.text = getString(R.string.on)
            else binding.screenTimeOnOff.text = getString(R.string.off)
        } else binding.screenTimeLayout.visibility = View.GONE
    }

    /** Populate the mindful-launch section (B1) rows from prefs. */
    private fun populateMindfulSettings() {
        binding.mindfulLaunchToggle.text = onOff(prefs.mindfulLaunchEnabled)
        binding.mindfulLaunchDelay.text = when (prefs.mindfulDelaySeconds.coerceIn(
            Constants.MINDFUL_DELAY_MIN_SECONDS,
            Constants.MINDFUL_DELAY_MAX_SECONDS,
        )) {
            4 -> getString(R.string.mindful_launch_delay_4)
            5 -> getString(R.string.mindful_launch_delay_5)
            else -> getString(R.string.mindful_launch_delay_3)
        }
        binding.mindfulAppsValue.text = prefs.mindfulApps.size
            .coerceAtLeast(0)
            .toString()
    }

    private fun toggleMindfulLaunch() {
        prefs.mindfulLaunchEnabled = !prefs.mindfulLaunchEnabled
        populateMindfulSettings()
    }

    private fun populateOverlayPermission() {
        binding.overlayPermissionValue.text = onOff(
            Settings.canDrawOverlays(requireContext())
        )
    }

    private fun openOverlayPermission() {
        if (Settings.canDrawOverlays(requireContext())) {
            requireContext().showToast(R.string.overlay_already_enabled)
            return
        }
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${requireContext().packageName}"),
            )
            startActivity(intent)
        } catch (_: Exception) {
            // Some OEMs lack the deep link; open the generic list.
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    private fun showMindfulDelayPicker() {
        val values = intArrayOf(3, 4, 5)
        val labels = listOf(
            getString(R.string.mindful_launch_delay_3),
            getString(R.string.mindful_launch_delay_4),
            getString(R.string.mindful_launch_delay_5),
        )
        showScreenListDialog(getString(R.string.mindful_launch_delay), labels, values.indexOf(prefs.mindfulDelaySeconds)) { which ->
            prefs.mindfulDelaySeconds = values[which]
            populateMindfulSettings()
        }
    }

    /** Opens a drawer picker to mark apps for mindful launch. */
    private fun showMindfulAppsPicker() {
        viewModel.getAppList(includeHiddenApps = true)
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to Constants.FLAG_SET_MINDFUL_APP)
        )
    }

    /** Populate the daily screen-time goal row (B2). */
    private fun populateScreenTimeGoal() {
        if (prefs.dailyScreenTimeGoalMinutes <= 0) {
            binding.screenTimeGoalValue.text = getString(R.string.screen_time_goal_off)
        } else {
            binding.screenTimeGoalValue.text = ScreenTimeGoal.formatGoal(prefs.dailyScreenTimeGoalMinutes)
        }
    }

    private fun showScreenTimeGoalPicker() {
        val options = listOf(
            getString(R.string.screen_time_goal_off),
            "30m", "1h", "1h 30m", "2h", "3h", "4h", "5h", "6h"
        )
        val minutes = listOf(0, 30, 60, 90, 120, 180, 240, 300, 360)
        val current = minutes.indexOf(prefs.dailyScreenTimeGoalMinutes)
        showScreenListDialog(getString(R.string.screen_time_goal_target), options, current) { which ->
            val selected = minutes[which]
            prefs.dailyScreenTimeGoalMinutes = selected
            populateScreenTimeGoal()
            viewModel.syncScreenTimeGoalWorker()
        }
    }

    /** C2: write the configuration to a user-chosen file via ACTION_CREATE_DOCUMENT. */
    private fun exportConfig() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "sakina-launcher-backup.json")
        }
        if (!exportLauncher.launch(intent)) requireContext().showToast(R.string.export_config_failed)
    }

    /** C2: pick a backup file via ACTION_OPEN_DOCUMENT, then confirm before applying. */
    private fun importConfig() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        if (!importLauncher.launch(intent)) requireContext().showToast(R.string.import_config_no_picker)
    }

    private fun showImportConfirm(uri: Uri) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_app_input, null)
        dialogView.findViewById<TextView>(R.id.dialogTitle).text =
            getString(R.string.import_config_confirm_title)
        val inputContainer = dialogView.findViewById<LinearLayout>(R.id.dialogInputContainer)
        inputContainer.isVisible = false
        val message = dialogView.findViewById<TextView>(R.id.dialogMessage)
        message.isVisible = true
        message.text = getString(R.string.import_config_confirm_message)

        val positive = dialogView.findViewById<TextView>(R.id.dialogPositive)
        val negative = dialogView.findViewById<TextView>(R.id.dialogNegative)
        positive.setText(R.string.import_config_confirm_import)
        negative.setText(R.string.close)
        val dialog = screenDialog(dialogView)
        positive.setOnClickListener {
            dialog.dismiss()
            performImport(uri)
        }
        negative.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun performImport(uri: Uri) {
        lifecycleScope.launch {
            val json = withContext(Dispatchers.IO) {
                runCatching {
                    requireContext().contentResolver.openInputStream(uri)?.use { input ->
                        BufferedReader(InputStreamReader(input)).use { it.readText() }
                    }
                }.getOrNull()
            }
            if (json.isNullOrBlank() || !isAdded) {
                if (isAdded) requireContext().showToast(R.string.import_config_invalid)
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                ConfigBackup(requireContext()).importJson(json)
            }
            if (!isAdded) return@launch
            if (ok) {
                requireContext().showToast(R.string.import_config_done)
                requireActivity().recreate()
            } else {
                requireContext().showToast(R.string.import_config_invalid)
            }
        }
    }

    private fun populateKeyboardText() {
        if (prefs.autoShowKeyboard) binding.autoShowKeyboard.text = getString(R.string.on)
        else binding.autoShowKeyboard.text = getString(R.string.off)
    }

    override fun onResume() {
        super.onResume()
        // Returning from the mindful picker must refresh the count of selected apps
        // immediately — without this the number only updates after leaving Settings
        // and coming back (populateMindfulSettings runs on create only).
        if (_binding != null) {
            populateMindfulSettings()
            // Overlay permission may have been granted while Settings was paused
            // (user toggled it in the system panel) — refresh the value.
            populateOverlayPermission()
        }
    }

    private fun populateWallpaperText() {
        if (prefs.dailyWallpaper) binding.dailyWallpaper.text = getString(R.string.on)
        else binding.dailyWallpaper.text = getString(R.string.off)
    }

    private fun updateHomeBottomAlignment() {
        if (viewModel.isSakinaDefault.value != true) {
            requireContext().showToast(getString(R.string.please_set_sakina_as_default_first), Toast.LENGTH_LONG)
            return
        }
        prefs.homeBottomAlignment = !prefs.homeBottomAlignment
        populateAlignment()
        viewModel.updateHomeAlignment(prefs.homeAlignment)
    }

    private fun populateAlignment() {
        when (prefs.homeAlignment) {
            Gravity.START -> binding.alignment.text = getString(R.string.left)
            Gravity.CENTER -> binding.alignment.text = getString(R.string.center)
            Gravity.END -> binding.alignment.text = getString(R.string.right)
        }
        binding.alignmentBottom.text = if (prefs.homeBottomAlignment)
            getString(R.string.bottom_on)
        else getString(R.string.bottom_off)
    }

    private fun toggleHomeButtonRecents() {
        if (!prefs.homeButtonShowRecents && !isAccessServiceEnabled(requireContext())) {
            showAccessibilityDialog()
            return
        }
        prefs.homeButtonShowRecents = !prefs.homeButtonShowRecents
        populateHomeButtonRecents()
    }

    private fun populateHomeButtonRecents() {
        binding.homeButtonRecents.text = getString(
            if (prefs.homeButtonShowRecents && isAccessServiceEnabled(requireContext())) R.string.on
            else R.string.off
        )
    }

    private fun populateLockSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            binding.toggleLock.text = getString(
                if (prefs.lockModeOn && isAccessServiceEnabled(requireContext())) R.string.on
                else R.string.off
            )
        } else {
            binding.toggleLock.text = getString(
                if (prefs.lockModeOn) R.string.on
                else R.string.off
            )
        }
    }

    private fun populateSwipeDownAction() {
        binding.swipeDownAction.text = when (prefs.swipeDownAction) {
            Constants.SwipeDownAction.NOTIFICATIONS -> getString(R.string.notifications)
            else -> getString(R.string.search)
        }
    }

    private fun updateSwipeDownAction(swipeDownFor: Int) {
        if (prefs.swipeDownAction == swipeDownFor) return
        prefs.swipeDownAction = swipeDownFor
        populateSwipeDownAction()
    }

    private fun populateSwipeApps() {
        binding.swipeLeftApp.text = swipeTargetSummary(isLeft = true)
        binding.swipeRightApp.text = swipeTargetSummary(isLeft = false)
        binding.swipeLeftApp.setTextColor(
            requireContext().getColorFromAttr(
                if (prefs.swipeLeftTarget == Constants.SwipeTarget.OFF) R.attr.primaryColorTrans80
                else R.attr.primaryColor
            )
        )
        binding.swipeRightApp.setTextColor(
            requireContext().getColorFromAttr(
                if (prefs.swipeRightTarget == Constants.SwipeTarget.OFF) R.attr.primaryColorTrans80
                else R.attr.primaryColor
            )
        )
    }

    private fun showSwipeTargetPicker(isLeft: Boolean) {
        val targetValues = intArrayOf(
            Constants.SwipeTarget.PRODUCTIVE,
            Constants.SwipeTarget.TODO,
            Constants.SwipeTarget.TIMER,
            Constants.SwipeTarget.MUSLIM_CENTER,
            Constants.SwipeTarget.APP,
            Constants.SwipeTarget.OFF,
        )
        val labels = targetValues.map { swipeTargetLabel(it) }
        showScreenListDialog(
            getString(if (isLeft) R.string.swipe_left_for else R.string.swipe_right_for),
            labels,
            targetValues.indexOf(if (isLeft) prefs.swipeLeftTarget else prefs.swipeRightTarget),
        ) { which ->
            if (isLeft) {
                prefs.swipeLeftTarget = targetValues[which]
            } else {
                prefs.swipeRightTarget = targetValues[which]
            }
            populateSwipeApps()
            when (targetValues[which]) {
                Constants.SwipeTarget.OFF -> { /* nothing */ }
                else -> showSwipeAppList(isLeft)
            }
        }
    }

    private fun swipeTargetSummary(isLeft: Boolean): String {
        val target = if (isLeft) prefs.swipeLeftTarget else prefs.swipeRightTarget
        val appName = if (isLeft) prefs.appNameSwipeLeft else prefs.appNameSwipeRight
        if (target == Constants.SwipeTarget.APP) {
            return appName.ifBlank { swipeTargetLabel(target) }
        }
        if (target == Constants.SwipeTarget.OFF) {
            return swipeTargetLabel(target)
        }
        return "${swipeTargetLabel(target)} / ${appName.ifBlank { swipeTargetLabel(Constants.SwipeTarget.APP) }}"
    }

    private fun swipeTargetLabel(target: Int): String {
        return getString(
            when (target) {
                Constants.SwipeTarget.APP -> R.string.app
                Constants.SwipeTarget.PRODUCTIVE -> R.string.productive
                Constants.SwipeTarget.NOTES -> R.string.notes
                Constants.SwipeTarget.TODO -> R.string.todo
                Constants.SwipeTarget.TIMER -> R.string.timer
                Constants.SwipeTarget.MUSLIM_CENTER -> R.string.muslim
                else -> R.string.off
            }
        )
    }

    private fun populatePrayerRegion() {
        binding.prayerProviderValue.text = getString(
            when (prayerStore.provider) {
                PrayerProvider.KEMENAG -> R.string.prayer_provider_kemenag
                PrayerProvider.GLOBAL -> R.string.prayer_provider_global
            }
        )
        binding.prayerRegionValue.text = when (prayerStore.provider) {
            PrayerProvider.KEMENAG -> {
                val fallbackCity = prayerStore.cityQuery.replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                }
                prayerStore.cityLabel.ifBlank { fallbackCity }
            }
            PrayerProvider.GLOBAL -> listOf(prayerStore.globalLocationLabel, prayerStore.globalCountry)
                .filter { it.isNotBlank() }
                .joinToString(", ")
        }
        binding.prayerAutoDetectValue.text = getString(
            if (prayerStore.autoDetectLocation) R.string.on else R.string.off
        )
    }

    private fun showPrayerProviderPicker() {
        val providers = arrayOf(PrayerProvider.KEMENAG, PrayerProvider.GLOBAL)
        val labels = listOf(getString(R.string.prayer_provider_kemenag), getString(R.string.prayer_provider_global))
        showScreenListDialog(getString(R.string.prayer_source_setting), labels, providers.indexOf(prayerStore.provider)) { which ->
            prayerStore.provider = providers[which]
            prayerStore.autoDetectLocation = false
            populatePrayerRegion()
            refreshSelectedPrayerProvider()
        }
    }

    private fun refreshSelectedPrayerProvider() {
        viewLifecycleOwner.lifecycleScope.launch {
            when (prayerStore.provider) {
                PrayerProvider.KEMENAG -> prayerRepository.refreshToday()
                // The stored default is Mecca; never adopt it as if the user had chosen it.
                PrayerProvider.GLOBAL -> if (!prayerRepository.isPlaceKnown) showPrayerRegionPicker() else prayerRepository.selectGlobalLocation(
                    GlobalPrayerLocation(
                        label = prayerStore.globalLocationLabel,
                        country = prayerStore.globalCountry,
                        latitude = prayerStore.globalLatitude,
                        longitude = prayerStore.globalLongitude,
                        timeZoneId = prayerStore.globalTimeZoneId,
                        method = prayerStore.globalMethod,
                    )
                )
            }
        }
    }

    private fun showPrayerRegionPicker() {
        when (prayerStore.provider) {
            PrayerProvider.KEMENAG -> showKemenagRegionPicker()
            PrayerProvider.GLOBAL -> showGlobalRegionPicker()
        }
    }

    private fun showKemenagRegionPicker() {
        val presetQueries = arrayOf("jakarta", "bandung", "surabaya", "yogyakarta", "medan", "makassar")
        viewLifecycleOwner.lifecycleScope.launch {
            requireContext().showToast(getString(R.string.loading_locations))
            val cities = cachedKemenagCities ?: prayerRepository.allCities().ifEmpty {
                presetQueries.mapNotNull { query ->
                    prayerRepository.searchCities(query).firstOrNull()
                }.distinctBy { it.id }
            }.also { cachedKemenagCities = it }
            if (cities.isEmpty()) {
                requireContext().showToast(getString(R.string.unable_to_load_prayer_times))
                return@launch
            }

            val dialogView = layoutInflater.inflate(R.layout.dialog_prayer_city_picker, null)
            val searchInput = dialogView.findViewById<android.widget.EditText>(R.id.searchInput)
            val cityList = dialogView.findViewById<android.widget.ListView>(R.id.cityList)
            val emptyView = dialogView.findViewById<android.widget.TextView>(R.id.emptyView)

            val adapter = android.widget.ArrayAdapter(
                requireContext(),
                R.layout.adapter_prayer_location,
                cities.map { it.label }.toMutableList()
            )
            cityList.adapter = adapter

            val dialog = screenDialog(dialogView, matchHeight = true)

            searchInput.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    val query = s?.toString()?.lowercase() ?: ""
                    val filtered = if (query.isEmpty()) {
                        cities
                    } else {
                        cities.filter {
                            it.label.lowercase().contains(query)
                        }
                    }

                    if (filtered.isEmpty()) {
                        cityList.visibility = View.GONE
                        emptyView.visibility = View.VISIBLE
                    } else {
                        cityList.visibility = View.VISIBLE
                        emptyView.visibility = View.GONE
                        adapter.clear()
                        adapter.addAll(filtered.map { it.label })
                        adapter.notifyDataSetChanged()
                    }
                }
            })

            cityList.setOnItemClickListener { _, _, position, _ ->
                val query = searchInput.text.toString().lowercase()
                val filtered = if (query.isEmpty()) {
                    cities
                } else {
                    cities.filter {
                        it.label.lowercase().contains(query)
                    }
                }
                if (position < filtered.size) {
                    selectPrayerCity(filtered[position], autoDetected = false)
                    dialog.dismiss()
                }
            }

            dialog.show()
            searchInput.requestFocus()
        }
    }

    private fun showGlobalRegionPicker() {
        val locations = PrayerTimeRepository.globalPresetLocations
        val dialogView = layoutInflater.inflate(R.layout.dialog_prayer_city_picker, null)
        val searchInput = dialogView.findViewById<android.widget.EditText>(R.id.searchInput)
        val cityList = dialogView.findViewById<android.widget.ListView>(R.id.cityList)
        val emptyView = dialogView.findViewById<android.widget.TextView>(R.id.emptyView)
        val adapter = android.widget.ArrayAdapter(
            requireContext(),
            R.layout.adapter_prayer_location,
            locations.map { "${it.label}, ${it.country}" }.toMutableList()
        )
        cityList.adapter = adapter
        val dialog = screenDialog(dialogView, matchHeight = true)
        fun filteredLocations(): List<GlobalPrayerLocation> {
            val query = searchInput.text.toString().lowercase()
            return if (query.isBlank()) locations else locations.filter {
                "${it.label} ${it.country}".lowercase().contains(query)
            }
        }
        searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val filtered = filteredLocations()
                cityList.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
                emptyView.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
                adapter.clear()
                adapter.addAll(filtered.map { "${it.label}, ${it.country}" })
                adapter.notifyDataSetChanged()
            }
        })
        cityList.setOnItemClickListener { _, _, position, _ ->
            val filtered = filteredLocations()
            if (position < filtered.size) {
                selectGlobalPrayerLocation(filtered[position], autoDetected = false)
                dialog.dismiss()
            }
        }
        dialog.show()
        searchInput.hint = getString(R.string.search_city_country)
        searchInput.requestFocus()
    }

    private fun autoDetectPrayerRegion() {
        if (!PrayerLocationHelper.hasLocationPermission(requireContext())) {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            )
            return
        }
        if (prayerStore.provider == PrayerProvider.GLOBAL) {
            detectGlobalPrayerRegionFromLocation()
        } else {
            detectPrayerRegionFromLocation()
        }
    }

    private fun detectPrayerRegionFromLocation() {
        viewLifecycleOwner.lifecycleScope.launch {
            val detected = PrayerLocationHelper.detectLocation(requireContext())
            if (detected == null) {
                requireContext().showToast(getString(R.string.location_not_found))
                return@launch
            }
            prayerStore.autoDetectLocation = true
            prayerRepository.adoptDetectedLocation(
                label = detected.cityQuery,
                country = detected.country,
                latitude = detected.latitude,
                longitude = detected.longitude,
                timeZoneId = detected.timeZoneId,
                countryCode = detected.countryCode,
            )
            // Outside Indonesia this also switches the prayer source to worldwide times.
            populatePrayerRegion()
            requireContext().showToast(
                if (prayerStore.provider == PrayerProvider.KEMENAG) prayerStore.cityLabel
                else prayerStore.globalLocationLabel
            )
        }
    }

    private fun detectGlobalPrayerRegionFromLocation() {
        viewLifecycleOwner.lifecycleScope.launch {
            val detected = PrayerLocationHelper.detectLocation(requireContext())
            if (detected == null) {
                requireContext().showToast(getString(R.string.location_not_found))
                return@launch
            }
            selectGlobalPrayerLocation(
                GlobalPrayerLocation(
                    label = detected.cityQuery.ifBlank {
                        PrayerTimeRepository.coordinateLabel(detected.latitude, detected.longitude)
                    },
                    country = detected.country,
                    latitude = detected.latitude,
                    longitude = detected.longitude,
                    timeZoneId = detected.timeZoneId,
                    method = 3,
                ),
                autoDetected = true,
            )
        }
    }

    private fun selectPrayerCity(city: PrayerCity, autoDetected: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            prayerStore.autoDetectLocation = autoDetected
            prayerRepository.selectCity(city)
            populatePrayerRegion()
            requireContext().showToast(city.label)
        }
    }

    private fun selectGlobalPrayerLocation(location: GlobalPrayerLocation, autoDetected: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            prayerStore.autoDetectLocation = autoDetected
            prayerRepository.selectGlobalLocation(location)
            populatePrayerRegion()
            requireContext().showToast(listOf(location.label, location.country).filter { it.isNotBlank() }.joinToString(", "))
        }
    }


    private fun showSwipeAppList(isLeft: Boolean) {
        val flag = if (isLeft) Constants.FLAG_SET_SWIPE_LEFT_APP else Constants.FLAG_SET_SWIPE_RIGHT_APP
        viewModel.getAppList(true)
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to flag)
        )
    }

    private fun populateActionHints() {
        if (prefs.aboutClicked.not())
            binding.aboutSakina.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_info, 0)
    }

    private fun populateProMessage() {
        if (prefs.proMessageShown.not() && prefs.userState == Constants.UserState.SHARE) {
            prefs.proMessageShown = true
            viewModel.showDialog.postValue(Constants.Dialog.PRO_MESSAGE)
        }
    }

    override fun onDestroyView() {
        groupDialogs.dismiss()
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        viewModel.checkForMessages.call()
        super.onDestroy()
    }

    companion object {
        private const val SETTINGS_DIM_DURATION = 450L
    }
}
