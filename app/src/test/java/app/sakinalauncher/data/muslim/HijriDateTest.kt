package app.sakinalauncher.data.muslim

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HijriDateTest {

    private fun on(date: LocalDate, hour: Int = 0, offset: Int = 0) =
        HijriDate.of(date.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), offset)

    @Test
    fun ramadanStartsOnThePublishedDays() {
        assertEquals(HijriDate(1, 9, 1446), on(LocalDate.of(2025, 3, 1)))
        assertEquals(HijriDate(1, 9, 1447), on(LocalDate.of(2026, 2, 18)))
        assertEquals(HijriDate(1, 9, 1448), on(LocalDate.of(2027, 2, 8)))
    }

    /** Java ships its own Umm al-Qura table; the two must agree on every day. */
    @Test
    fun everyDayAgreesWithJava() {
        val start = LocalDate.of(2025, 1, 1)
        repeat(3650) {
            val date = start.plusDays(it.toLong())
            val java = HijrahDate.from(date)
            val expected = HijriDate(
                java[ChronoField.DAY_OF_MONTH], java[ChronoField.MONTH_OF_YEAR], java[ChronoField.YEAR]
            )
            assertEquals("$date", expected, on(date, hour = it % 24))
        }
    }

    @Test
    fun theCorrectionCrossesAMonth() {
        assertEquals(8, on(LocalDate.of(2027, 2, 8), offset = -1).month)
        assertEquals(HijriDate(2, 9, 1448), on(LocalDate.of(2027, 2, 8), offset = 1))
    }

    @Test
    fun theMonthIsNamedInTheAppLanguage() {
        fun label(language: String): String {
            RuntimeEnvironment.setQualifiers(language)
            return HijriDate(14, 7, 1448).label(RuntimeEnvironment.getApplication().resources)
        }
        assertEquals("14 Rajab 1448", label("en"))
        assertEquals("14 Rajab 1448 H", label("in"))
        assertEquals(true, "رجب" in label("ar"))
    }
}
