package app.sakinalauncher.data.muslim

import android.content.res.Resources
import android.icu.util.IslamicCalendar
import app.sakinalauncher.R
import java.util.Calendar

/**
 * A day in the Umm al-Qura calendar. Months that are announced from a moon sighting can start
 * a day earlier or later, so callers pass the user's own correction as an offset in days.
 */
data class HijriDate(val day: Int, val month: Int, val year: Int) {

    fun label(resources: Resources): String = resources.getString(
        R.string.hijri_date_format, day, resources.getStringArray(R.array.hijri_months)[month - 1], year
    )

    companion object {
        /** The date changes at midnight like the normal one, not at Maghrib. */
        fun of(millis: Long, offsetDays: Int = 0): HijriDate {
            // Noon, so that a clock change cannot move the result to a neighbouring day.
            val noon = Calendar.getInstance().apply {
                timeInMillis = millis
                set(Calendar.HOUR_OF_DAY, 12)
                add(Calendar.DAY_OF_YEAR, offsetDays)
            }
            val hijri = IslamicCalendar().apply {
                calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
                timeInMillis = noon.timeInMillis
            }
            return HijriDate(
                day = hijri.get(IslamicCalendar.DAY_OF_MONTH),
                month = hijri.get(IslamicCalendar.MONTH) + 1,
                year = hijri.get(IslamicCalendar.YEAR),
            )
        }
    }
}
