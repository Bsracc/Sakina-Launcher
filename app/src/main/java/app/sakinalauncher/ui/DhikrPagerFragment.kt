package app.sakinalauncher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import app.sakinalauncher.R
import app.sakinalauncher.data.Constants
import app.sakinalauncher.data.muslim.DhikrContent
import app.sakinalauncher.data.muslim.DhikrPeriod
import app.sakinalauncher.databinding.FragmentDhikrPagerBinding
import app.sakinalauncher.helper.addPressScale
import app.sakinalauncher.helper.addSystemBarInsetsPadding
import app.sakinalauncher.helper.applyGlassInk
import app.sakinalauncher.helper.frostWallpaperWhileResumed
import app.sakinalauncher.listener.OnSwipeTouchListener

class DhikrPagerFragment : Fragment() {

    private var period = DhikrPeriod.MORNING
    private var index = 0
    private val countMap = mutableMapOf<Int, Int>() // Track count per card index
    private lateinit var prefs: app.sakinalauncher.data.Prefs
    private var pendingAdvance: Runnable? = null
    private var pendingCountSave: Runnable? = null
    private val pendingCountSaveIndices = mutableSetOf<Int>()

    private var _binding: FragmentDhikrPagerBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDhikrPagerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        frostWallpaperWhileResumed()
        period = readPeriod(
            savedInstanceState?.getString(KEY_PERIOD)
                ?: arguments?.getString(Constants.Key.DHIKR_PERIOD)
        )
        prefs = app.sakinalauncher.data.Prefs(requireContext())
        index = savedInstanceState?.getInt(KEY_INDEX, 0) ?: 0
        loadCountProgress()
        initSwipe()
        initTasbihCounter()
        initNavButtons()
        initTabs()
        render()
        binding.scrollView.addSystemBarInsetsPadding()
        app.sakinalauncher.helper.FontHelper.applyFont(binding.root, prefs)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_PERIOD, period.name)
        outState.putInt(KEY_INDEX, index)
        super.onSaveInstanceState(outState)
    }

    private fun initSwipe() {
        val listener = object : OnSwipeTouchListener(requireContext()) {
            override fun onSwipeLeft() {
                showNext()
            }

            override fun onSwipeRight() {
                showPrevious()
            }
        }
        // Attach to contentCard instead of rootLayout so ScrollView doesn't intercept
        binding.contentCard.setOnTouchListener(listener)
    }

    private fun initTasbihCounter() {
        binding.tasbihCounter.setOnClickListener {
            incrementCounter()
        }
    }

    private fun initNavButtons() {
        binding.btnPrev.setOnClickListener { showPrevious() }
        binding.btnNext.setOnClickListener { showNext() }
        binding.btnPrev.addPressScale(0.9f)
        binding.btnNext.addPressScale(0.9f)
        // Before this there was no visible way out of the dhikr reader at all —
        // only the system back gesture, which is invisible to a first-time user.
        binding.btnBack.setOnClickListener { closeReader() }
        binding.btnBack.addPressScale(0.9f)
    }

    private fun closeReader() {
        flushCountProgress()
        runCatching {
            if (!findNavController().popBackStack()) {
                findNavController().navigate(R.id.muslimCenterFragment)
            }
        }
    }

    private fun initTabs() {
        binding.tabMorning.text = getString(R.string.dhikr_tab_morning)
        binding.tabEvening.text = getString(R.string.dhikr_tab_evening)
        binding.tabAfterPrayer.text = getString(R.string.dhikr_tab_after_prayer)
        tabViews().forEach { (tabPeriod, tab) ->
            tab.setOnClickListener { selectPeriod(tabPeriod) }
            tab.addPressScale(0.95f)
        }
    }

    private fun tabViews(): List<Pair<DhikrPeriod, View>> = listOf(
        DhikrPeriod.MORNING to binding.tabMorning,
        DhikrPeriod.EVENING to binding.tabEvening,
        DhikrPeriod.AFTER_PRAYER to binding.tabAfterPrayer,
    )

    private fun selectPeriod(next: DhikrPeriod) {
        if (next == period) return
        flushCountProgress()
        pendingAdvance?.let { _binding?.tasbihCounter?.removeCallbacks(it) }
        pendingAdvance = null
        period = next
        index = 0
        countMap.clear()
        loadCountProgress()
        render()
        _binding?.scrollView?.smoothScrollTo(0, 0)
    }

    private fun renderTabs() {
        tabViews().forEach { (tabPeriod, tab) ->
            val selected = tabPeriod == period
            tab.setBackgroundResource(if (selected) R.drawable.bg_segment_thumb else 0)
            (tab as? TextView)?.applyGlassInk(selected)
        }
    }

    private fun themeColor(attr: Int): Int {
        val value = android.util.TypedValue()
        requireContext().theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) {
            androidx.core.content.ContextCompat.getColor(requireContext(), value.resourceId)
        } else {
            value.data
        }
    }

    private fun periodTitleRes(): Int = when (period) {
        DhikrPeriod.MORNING -> R.string.dzikir_pagi
        DhikrPeriod.EVENING -> R.string.dzikir_petang
        DhikrPeriod.AFTER_PRAYER -> R.string.dzikir_setelah_shalat
    }
    private fun incrementCounter() {
        val cards = DhikrContent.cardsFor(period)
        if (cards.isEmpty()) return
        val card = cards[index]
        val cardIndex = index
        
        val currentCount = countMap.getOrDefault(cardIndex, 0)
        val newCount = currentCount + 1
        
        if (newCount >= card.repetitionCount) {
            countMap[cardIndex] = card.repetitionCount
            renderCounterProgress(card, card.repetitionCount)
            scheduleCountProgressSave(cardIndex)
            animateCounter()
            pendingAdvance?.let { binding.tasbihCounter.removeCallbacks(it) }
            pendingAdvance = Runnable {
                val currentBinding = _binding ?: return@Runnable
                countMap[cardIndex] = 0
                scheduleCountProgressSave(cardIndex)
                if (index == cardIndex) showNext() else currentBinding.root.post { render() }
            }
            binding.tasbihCounter.postDelayed(pendingAdvance, 300)
        } else {
            countMap[cardIndex] = newCount
            renderCounterProgress(card, newCount)
            scheduleCountProgressSave(cardIndex)
            animateCounter()
        }
    }

    private fun loadCountProgress() {
        val cards = DhikrContent.cardsFor(period)
        cards.indices.forEach { idx ->
            val key = "dhikr_count_${period.name}_$idx"
            val count = prefs.getInt(key, 0)
            if (count > 0) {
                countMap[idx] = count
            }
        }
    }

    private fun saveCountProgress(index: Int, count: Int) {
        val key = "dhikr_count_${period.name}_$index"
        prefs.putInt(key, count)
    }

    private fun scheduleCountProgressSave(index: Int) {
        pendingCountSaveIndices.add(index)
        pendingCountSave?.let { _binding?.root?.removeCallbacks(it) }
        pendingCountSave = Runnable { flushCountProgress() }
        _binding?.root?.postDelayed(pendingCountSave, COUNT_SAVE_DEBOUNCE_MS)
    }

    private fun flushCountProgress() {
        pendingCountSave?.let { _binding?.root?.removeCallbacks(it) }
        pendingCountSave = null
        val indices = pendingCountSaveIndices.toList()
        pendingCountSaveIndices.clear()
        indices.forEach { idx ->
            saveCountProgress(idx, countMap.getOrDefault(idx, 0))
        }
    }

    private fun render() {
        val cards = DhikrContent.cardsFor(period)
        if (cards.isEmpty()) return
        index = index.coerceIn(0, cards.lastIndex)
        val card = cards[index]
        binding.title.text = getString(periodTitleRes())
        binding.counter.text = getString(R.string.dhikr_position, index + 1, cards.size)
        renderTabs()
        binding.cardTitle.text = card.title()
        binding.arabic.text = card.arabic
        binding.latin.text = card.latin
        binding.meaning.text = card.meaning()
        
        val currentCount = countMap.getOrDefault(index, 0)
        binding.repetition.text = resources.getQuantityString(
            R.plurals.dhikr_repetition, card.repetitionCount, card.repetitionCount
        )
        renderCounterProgress(card, currentCount)
    }

    private fun renderCounterProgress(card: app.sakinalauncher.data.muslim.DhikrCard, count: Int) {
        val boundedCount = count.coerceIn(0, card.repetitionCount)
        binding.tasbihCounter.text = getString(R.string.dhikr_counter, boundedCount, card.repetitionCount)
        binding.progressBar.progress = (boundedCount.toFloat() / card.repetitionCount.toFloat() * 100).toInt()
    }

    private fun animateCounter() {
        val counter = _binding?.tasbihCounter ?: return
        counter.animate().cancel()
        counter.alpha = 0.4f
        counter.animate()
            .alpha(1.0f)
            .setDuration(250)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun showNext() {
        flushCountProgress()
        val cards = DhikrContent.cardsFor(period)
        index = if (index == cards.lastIndex) 0 else index + 1
        render()
    }

    private fun showPrevious() {
        flushCountProgress()
        val cards = DhikrContent.cardsFor(period)
        index = if (index == 0) cards.lastIndex else index - 1
        render()
    }

    private fun readPeriod(value: String?): DhikrPeriod {
        return value?.let { runCatching { DhikrPeriod.valueOf(it) }.getOrNull() } ?: DhikrPeriod.MORNING
    }

    override fun onDestroyView() {
        pendingAdvance?.let { _binding?.tasbihCounter?.removeCallbacks(it) }
        flushCountProgress()
        pendingAdvance = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val KEY_PERIOD = "dhikr_period"
        private const val KEY_INDEX = "dhikr_index"
        private const val COUNT_SAVE_DEBOUNCE_MS = 350L
    }
}
