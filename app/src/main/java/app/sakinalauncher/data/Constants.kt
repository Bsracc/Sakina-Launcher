package app.sakinalauncher.data

object Constants {

    object Key {
        const val FLAG = "flag"
        const val RENAME = "rename"
        const val NOTE_PANEL_MODE = "note_panel_mode"
        const val EDIT_TIMER_DURATION = "edit_timer_duration"
        const val SWIPE_DIRECTION = "swipe_direction"
        const val DHIKR_PERIOD = "dhikr_period"
    }

    object Dialog {
        const val ABOUT = "ABOUT"
        const val WALLPAPER = "WALLPAPER"
        const val REVIEW = "REVIEW"
        const val RATE = "RATE"
        const val SHARE = "SHARE"
        const val HIDDEN = "HIDDEN"
        const val KEYBOARD = "KEYBOARD"
        const val DIGITAL_WELLBEING = "DIGITAL_WELLBEING"
        const val PRO_MESSAGE = "PRO_MESSAGE"
    }

    object UserState {
        const val START = "START"
        const val WALLPAPER = "WALLPAPER"
        const val REVIEW = "REVIEW"
        const val RATE = "RATE"
        const val SHARE = "SHARE"
    }

    object DateTime {
        const val OFF = 0
        const val ON = 1
        const val DATE_ONLY = 2

        fun isTimeVisible(dateTimeVisibility: Int): Boolean {
            return dateTimeVisibility == ON
        }

        fun isDateVisible(dateTimeVisibility: Int): Boolean {
            return dateTimeVisibility == ON || dateTimeVisibility == DATE_ONLY
        }
    }

    object SwipeDownAction {
        const val SEARCH = 1
        const val NOTIFICATIONS = 2
    }

    object SwipeTarget {
        const val OFF = 0
        const val APP = 1
        const val NOTES = 2
        const val TODO = 3
        const val TIMER = 4
        const val MUSLIM_CENTER = 5
        const val PRODUCTIVE = 6
    }

    object SwipeDirection {
        const val LEFT = "left"
        const val RIGHT = "right"
    }

    object FontFamily {
        const val SYSTEM = 0
        const val POPPINS = 1
        const val SERIF = 2
        const val MONOSPACE = 3
        const val OUTFIT = 4
    }

    /** Height of the Productive (notes/todo/timer) panel overlay. */
    object ProductivePanelSize {
        const val COMPACT = 0
        const val COMFORTABLE = 1
        const val FULL = 2

        /**
         * Fraction of screen height used by Productive content (header + body +
         * composer). Remaining height becomes the top scrim gap — values are
         * intentionally far apart so Compact / Comfortable / Full are obvious.
         */
        fun contentHeightFraction(size: Int): Float = when (size) {
            COMPACT -> 0.72f
            COMFORTABLE -> 0.90f
            else -> 0.98f
        }

        /**
         * Top scrim spacer weight for [fragment_note_panel].
         *
         * Always 0 so the Productive title sits at the same top inset as Muslim
         * Center (header marginTop = productive_header_top / 36dp). Panel size
         * no longer pushes the chrome down the screen.
         */
        @Suppress("UNUSED_PARAMETER")
        fun topSpacerWeight(size: Int): Float = 0f
    }

    object CharacterIndicator {
        const val SHOW = 102
        const val HIDE = 101
    }

    val CLOCK_APP_PACKAGES = arrayOf(
        "com.google.android.deskclock", //Google Clock
        "com.sec.android.app.clockpackage", //Samsung Clock
        "com.oneplus.deskclock", //OnePlus Clock
        "com.miui.clock", //Xiaomi Clock
    )

    const val WALL_TYPE_LIGHT = "light"
    const val WALL_TYPE_DARK = "dark"

//    const val THEME_MODE_DARK = 0
//    const val THEME_MODE_LIGHT = 1
//    const val THEME_MODE_SYSTEM = 2

    const val FLAG_LAUNCH_APP = 100
    const val FLAG_HIDDEN_APPS = 101

    const val FLAG_SET_HOME_APP_1 = 1
    const val FLAG_SET_HOME_APP_2 = 2
    const val FLAG_SET_HOME_APP_3 = 3
    const val FLAG_SET_HOME_APP_4 = 4
    const val FLAG_SET_HOME_APP_5 = 5
    const val FLAG_SET_HOME_APP_6 = 6
    const val FLAG_SET_HOME_APP_7 = 7
    const val FLAG_SET_HOME_APP_8 = 8
    const val FLAG_SET_HOME_APP_9 = 9
    const val FLAG_SET_HOME_APP_10 = 10

    /** Every Home slot. The FLAG_SET_HOME_APP_* values are the slot numbers. */
    val HOME_SLOTS = FLAG_SET_HOME_APP_1..FLAG_SET_HOME_APP_10

    const val FLAG_SET_SWIPE_LEFT_APP = 11
    const val FLAG_SET_SWIPE_RIGHT_APP = 12
    const val FLAG_SET_CLOCK_APP = 13
    const val FLAG_SET_CALENDAR_APP = 14
    const val FLAG_SET_SCREEN_TIME_APP = 15
    const val FLAG_SET_MINDFUL_APP = 16

    const val REQUEST_CODE_ENABLE_ADMIN = 666
    const val REQUEST_CODE_LAUNCHER_SELECTOR = 678

    const val HINT_RATE_US = 15

    const val LONG_PRESS_DELAY_MS = 500L
    const val ONE_DAY_IN_MILLIS = 86400000L
    const val ONE_HOUR_IN_MILLIS = 3600000L
    const val ONE_MINUTE_IN_MILLIS = 60000L

    const val MIN_ANIM_REFRESH_RATE = 30f

    const val URL_ABOUT_SAKINA = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_SAKINA_PRIVACY = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_DOUBLE_TAP = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_SAKINA_GITHUB = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_SAKINA_PLAY_STORE = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_SAKINA_PRO = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_PLAY_STORE_DEV = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_TWITTER_TANUJ = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_WALLPAPERS = "https://gist.githubusercontent.com/tanujnotes/85e2d0343ace71e76615ac346fbff82b/raw"
    const val URL_NTS = "https://play.google.com/store/apps/details?id=com.makenotetoself"
    const val URL_PENTASTIC = "https://play.google.com/store/apps/details?id=app.pentastic"
    const val URL_DEFAULT_DARK_WALLPAPER = "https://images.unsplash.com/photo-1512551980832-13df02babc9e"
    const val URL_DEFAULT_LIGHT_WALLPAPER = "https://images.unsplash.com/photo-1515549832467-8783363e19b6"
    const val URL_DUCK_SEARCH = "https://duck.co/?q="
    const val URL_DIGITAL_WELLBEING_LEARN_MORE = "https://github.com/Bsraccc1/Sakina-Launcher"
    const val URL_DZIKIR_ALMANHAJ = "https://almanhaj.or.id/11518-dzikir-pagi-dan-petang.html#_ftn21"

    /** After-prayer dhikr reference (Hishnul Muslim, Syaikh Sa'ad bin Wahf al-Qahthani). */
    const val URL_DZIKIR_AFTER_PRAYER = "https://rumaysho.com/1997-dzikir-setelah-shalat.html"

    const val DIGITAL_WELLBEING_PACKAGE_NAME = "com.google.android.apps.wellbeing"
    const val DIGITAL_WELLBEING_ACTIVITY = "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity"
    const val DIGITAL_WELLBEING_SAMSUNG_PACKAGE_NAME = "com.samsung.android.forest"
    const val DIGITAL_WELLBEING_SAMSUNG_ACTIVITY = "com.samsung.android.forest.launcher.LauncherActivity"
    const val WALLPAPER_WORKER_NAME = "WALLPAPER_WORKER_NAME"
    const val SCREEN_TIME_GOAL_WORKER_NAME = "SCREEN_TIME_GOAL_WORKER_NAME"

    /** Default mindful countdown seconds, clamped to 3..5 by the UI/helper. */
    const val MINDFUL_DELAY_DEFAULT_SECONDS = 3
    const val MINDFUL_DELAY_MIN_SECONDS = 3
    const val MINDFUL_DELAY_MAX_SECONDS = 5
}
