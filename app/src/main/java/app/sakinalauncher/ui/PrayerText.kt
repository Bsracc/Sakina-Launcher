package app.sakinalauncher.ui

import android.content.Context
import app.sakinalauncher.R
import app.sakinalauncher.data.muslim.PrayerName

fun Context.prayerLabel(name: PrayerName): String = getString(
    when (name) {
        PrayerName.FAJR -> R.string.prayer_fajr
        PrayerName.DHUHR -> R.string.prayer_dhuhr
        PrayerName.ASR -> R.string.prayer_asr
        PrayerName.MAGHRIB -> R.string.prayer_maghrib
        PrayerName.ISHA -> R.string.prayer_isha
    }
)

fun Context.durationLabel(minutes: Int): String =
    if (minutes >= 60) getString(R.string.duration_h_m, minutes / 60, minutes % 60)
    else getString(R.string.duration_m, minutes)
