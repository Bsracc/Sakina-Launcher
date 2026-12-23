package app.sakinalauncher

import android.app.Dialog
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import app.sakinalauncher.data.Constants
import app.sakinalauncher.data.muslim.HijriDate
import app.sakinalauncher.data.muslim.PrayerProvider
import app.sakinalauncher.data.muslim.PrayerTimeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The lines above the apps on Home, and their switches in Settings. */
@GraphicsMode(GraphicsMode.Mode.NATIVE) // measures text with the real fonts
class HomeDateTest : LauncherFlowTest() {

    private fun line(id: Int) = activity.findViewById<TextView>(id)
    private fun hijri(offset: Int = 0) = HijriDate.of(System.currentTimeMillis(), offset).label(activity.resources)
    private fun shown() = listOf(R.id.clock, R.id.date, R.id.hijriDate).map { line(it).isShown }

    private fun inSettings(block: () -> Unit) {
        navController().navigate(R.id.settingsFragment)
        settle()
        block()
        navController().popBackStack()
        settle()
    }

    private fun tapRow(value: Int) {
        (line(value).parent as View).performClick()
        settle()
    }

    private fun Dialog.tapOption(label: String) {
        findViewById<LinearLayout>(R.id.dialogOptions).children
            .first { (it as TextView).text.toString() == label }.performClick()
        settle()
    }

    private fun reopen() {
        controller.recreate()
        settle()
    }

    @Test
    fun homeShowsBothDates() {
        assertEquals(listOf(true, true, true), shown())
        assertTrue(line(R.id.hijriDate).text.startsWith(hijri()))
    }

    @Test
    fun eachLineHasItsOwnSwitch() {
        inSettings { tapRow(R.id.homeDate) }
        assertEquals(listOf(true, false, true), shown())

        inSettings { tapRow(R.id.homeClock) }
        assertEquals(listOf(false, false, true), shown())

        inSettings {
            tapRow(R.id.homeHijriDate)
            dialog().tapOption("Off")
        }
        assertEquals(listOf(false, false, false), shown())
        assertFalse(activity.findViewById<View>(R.id.dateTimeLayout).isVisible)

        inSettings { tapRow(R.id.homeDate) }
        assertEquals(listOf(false, true, false), shown())
    }

    @Test
    fun aNeighbouringHijriDayCanBeChosen() {
        inSettings {
            tapRow(R.id.homeHijriDate)
            dialog().tapOption(hijri(-1))
        }
        assertTrue(line(R.id.hijriDate).text.startsWith(hijri(-1)))
    }

    @Test
    fun oldDateOnlySettingStillMeansNoClock() {
        prefs.dateTimeVisibility = 2
        reopen()
        assertEquals(listOf(false, true, true), shown())
    }

    @Test
    fun anUpdateDoesNotBringDatesBackForSomeoneWhoHidThem() {
        PrayerTimeStore(app).cityLabel = "KOTA BANDUNG"
        prefs.dateTimeVisibility = Constants.DateTime.OFF
        reopen()
        assertFalse(activity.findViewById<View>(R.id.dateTimeLayout).isVisible)
    }

    @Test
    fun theGlobalSourceAloneIsNotAPlace() {
        PrayerTimeStore(app).provider = PrayerProvider.GLOBAL
        reopen()
        assertFalse(line(R.id.nextPrayerLine).isShown)
    }

    @Test
    fun theNextPrayerWaitsForAKnownPlaceAndOpensTheMuslimCenter() {
        assertFalse(line(R.id.nextPrayerLine).isShown)

        PrayerTimeStore(app).cityLabel = "KOTA BANDUNG"
        reopen()
        assertTrue(line(R.id.nextPrayerLine).isShown)
        assertTrue(line(R.id.nextPrayerLine).text.matches(Regex("(Fajr|Dhuhr|Asr|Maghrib|Isha) in (\\d+h )?\\d+m")))

        line(R.id.nextPrayerLine).performClick()
        settle()
        assertEquals(R.id.muslimCenterFragment, navController().currentDestination?.id)
        navController().popBackStack()
        settle()

        inSettings { tapRow(R.id.homeNextPrayer) }
        assertFalse(line(R.id.nextPrayerLine).isShown)
    }

    @Test
    fun tenAppsFitUnderTheDates() = assertAppsFit(apps = 10)

    @Test
    fun longAppNamesClearTheScreenTimeLines() {
        prefs.dailyScreenTimeGoalMinutes = 120
        (1..8).forEach { prefs.setHomeSlot(it, "Google Messenger", "com.mail") }
        assertAppsFit(apps = 8)
        assertTrue(line(R.id.tvScreenTimeGoal).isShown)
    }

    @Test
    fun appsFitUnderTheDatesAtLargeText() = assertAppsFit(apps = 8, textSize = 1.5f)

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-hdpi")
    fun appsFitBesideTheClockInLandscape() {
        listOf(Gravity.START, Gravity.CENTER, Gravity.END).forEach {
            prefs.homeAlignment = it
            assertAppsFit(apps = 7)
        }
    }

    private fun boundsOf(view: View) = Rect().also { view.getGlobalVisibleRect(it) }

    private fun assertAppsFit(apps: Int, textSize: Float = 1f) {
        prefs.homeAppsNum = apps
        prefs.textSizeScale = textSize
        PrayerTimeStore(app).cityLabel = "KOTA BANDUNG"
        reopen()
        val list = activity.findViewById<ViewGroup>(R.id.homeAppsLayout)
        val rows = list.children.filter { it.isVisible }.toList()
        assertEquals(apps, rows.size)
        assertEquals("squashed rows", setOf(rows.first().height), rows.map { it.height }.toSet())
        assertTrue("top ${rows.first().top}", rows.first().top >= 0)
        assertTrue("bottom ${rows.last().bottom} of ${list.height}", rows.last().bottom <= list.height)
        listOf(R.id.dateTimeLayout, R.id.tvScreenTime, R.id.tvScreenTimeGoal).map { activity.findViewById<View>(it) }.filter { it.isShown }
            .forEach { above ->
                rows.forEach { assertFalse("$above over $it", Rect.intersects(boundsOf(above), boundsOf(it))) }
            }
    }
}
