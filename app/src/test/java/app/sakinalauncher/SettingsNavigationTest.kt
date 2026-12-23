package app.sakinalauncher

import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every Settings section is one tap away. */
@GraphicsMode(GraphicsMode.Mode.NATIVE) // needs real heights to scroll
class SettingsNavigationTest : LauncherFlowTest() {

    private val sections = mapOf(
        R.id.tabHome to R.id.sectionHome,
        R.id.tabAppearance to R.id.sectionAppearance,
        R.id.tabGestures to R.id.sectionGestures,
        R.id.tabMuslim to R.id.sectionMuslim,
        R.id.tabProductive to R.id.sectionProductive,
        R.id.tabMindful to R.id.sectionMindful,
        R.id.tabGeneral to R.id.sectionGeneral,
    )

    private fun view(id: Int) = activity.findViewById<View>(id)
    private fun list() = view(R.id.scrollView) as ScrollView
    private fun selected() = sections.keys.filter { view(it).isSelected }

    private fun open() {
        navController().navigate(R.id.settingsFragment)
        settle()
    }

    /** Robolectric draws no frames, and a smooth scroll advances with them. */
    private fun finishScrolling() = repeat(4) {
        settle()
        list().computeScroll()
    }

    private fun assertInView(section: Int) {
        val top = view(section).top - list().scrollY
        assertTrue("section starts at $top of ${list().height}", top in 0 until list().height)
    }

    @Test
    fun aTabBringsItsSectionIntoView() {
        open()
        assertEquals(listOf(R.id.tabHome), selected())
        sections.forEach { (tab, section) ->
            view(tab).performClick()
            finishScrolling()
            assertEquals(listOf(tab), selected())
            assertInView(section)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-hdpi")
    fun tabsWorkInLandscape() = aTabBringsItsSectionIntoView()

    @Test
    fun theSelectionFollowsScrolling() {
        open()
        list().scrollTo(0, view(R.id.sectionGestures).top)
        assertEquals(listOf(R.id.tabGestures), selected())
        list().scrollTo(0, view(R.id.scrollLayout).height)
        assertEquals(listOf(R.id.tabGeneral), selected())
        list().scrollTo(0, 0)
        assertEquals(listOf(R.id.tabHome), selected())
    }

    /** A new theme, font, text size or language restarts the activity. */
    @Test
    fun aRestartKeepsTheUserInTheSameSection() {
        open()
        view(R.id.tabAppearance).performClick()
        finishScrolling()

        controller.recreate()
        settle()

        assertEquals(R.id.settingsFragment, navController().currentDestination?.id)
        assertEquals(listOf(R.id.tabAppearance), selected())
        assertInView(R.id.sectionAppearance)
    }

    @Test
    fun thePrayerCardOpensItsOwnSettings() {
        navController().navigate(R.id.muslimCenterFragment)
        settle()
        view(R.id.prayerCard).performClick()
        settle()
        assertEquals(listOf(R.id.tabMuslim), selected())
        assertInView(R.id.sectionMuslim)

        view(R.id.btnBack).performClick()
        settle()
        assertEquals(R.id.muslimCenterFragment, navController().currentDestination?.id)
    }

    @Test
    fun comingBackFromAnotherScreenKeepsThePlace() {
        prefs.hiddenApps = mutableSetOf("com.mail|$me")
        navController().navigate(R.id.muslimCenterFragment)
        settle()
        view(R.id.prayerCard).performClick()
        settle()
        view(R.id.tabHome).performClick()
        finishScrolling()
        (view(R.id.hiddenAppsValue).parent as View).performClick()
        settle()

        navController().popBackStack()
        settle()

        assertEquals(listOf(R.id.tabHome), selected())
        assertInView(R.id.sectionHome)
    }

    /** TalkBack and a keyboard scroll the list without touching it. */
    @Test
    fun theSelectionFollowsScrollingAfterATabWasTapped() {
        open()
        view(R.id.tabGestures).performClick()
        finishScrolling()
        list().scrollTo(0, view(R.id.scrollLayout).height)
        assertEquals(listOf(R.id.tabGeneral), selected())
    }

    @Test
    fun aLongPressOnTheThemeRowLeavesItReadable() {
        open()
        val value = view(R.id.appThemeText)
        (value.parent as View).performLongClick()
        assertTrue(value.isShown != view(R.id.appThemeSelectLayout).isShown)
    }

    /** Without a city, Global would quietly mean Mecca. */
    @Test
    fun choosingTheGlobalSourceAsksForACity() {
        open()
        view(R.id.prayerProvider).performClick()
        settle()
        dialog().findViewById<ViewGroup>(R.id.dialogOptions).getChildAt(1).performClick()
        settle()
        assertTrue(dialog().isShowing)
        assertTrue(dialog().findViewById<View>(R.id.cityList).isShown)
    }

    @Test
    fun hiddenAppsAndSwipeDownAreOrdinaryRows() {
        prefs.hiddenApps = mutableSetOf("com.mail|$me")
        open()
        assertEquals("1", (view(R.id.hiddenAppsValue) as TextView).text.toString())

        assertTrue(view(R.id.swipeDownAction).isShown)
        (view(R.id.swipeDownAction).parent as View).performClick()
        assertTrue(view(R.id.swipeDownSelectLayout).isShown)
        assertFalse(view(R.id.swipeDownAction).isShown)
        view(R.id.notifications).performClick()
        assertEquals("Notifications", (view(R.id.swipeDownAction) as TextView).text.toString())

        (view(R.id.hiddenAppsValue).parent as View).performClick()
        settle()
        assertEquals(R.id.appListFragment, navController().currentDestination?.id)
    }
}
