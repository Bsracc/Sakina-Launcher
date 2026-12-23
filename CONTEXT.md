# Sakinah Launcher: domain context

A minimal, distraction-reducing Android home-screen replacement (a *launcher*) with
added Muslim-focused features (prayer times, dzikir) and a Productive panel. Built on
the Olauncher base. There is no qibla feature.

"Sakina" in identifiers and older text is the same product as "Sakinah".

Use these terms consistently across code, commits, and reviews.

## Core launcher domain

- **Launcher**: The app acting as the device home screen. Sakinah is eligible because it
  declares the `HOME` intent category in `AndroidManifest`; the user then picks it as the
  default. `isSakinaDefault()` and `isDefaultLauncher()` are equivalent checks for whether
  it is the current default.
- **Home**: The main launcher screen (`HomeFragment`). Shows the clock, the date, the
  Hijri date and the next prayer (each can be switched off), a short
  list of favourite apps, and reacts to swipe gestures. Backed by `MainViewModel`.
- **App Drawer**: The full, searchable list of installed apps (`AppDrawerFragment` +
  `AppDrawerAdapter`). It omits hidden apps and, on Android 15+, shows private-space apps
  under their own header. The same screen doubles as the app picker for slots, swipes,
  hidden apps and mindful apps, selected by a *flag* (`Constants.FLAG_*`).
- **Favourite Apps / Home Apps**: The apps pinned to Home, up to 10. Persisted in `Prefs`
  as indexed slots (`appName1..10`, `appPackage1..10`, `appActivityClassName1..10`,
  `appUser1..10`). `homeAppsNum` (0–10, default 4) controls how many are shown.
- **App slot / location**: An integer 1..10 addressing a favourite-app slot. `Prefs`
  exposes `getAppName(location)`, `getAppPackage(location)`, etc.
- **App group**: A named set of apps (`AppGroup`, `AppGroupStore`). It is listed first in
  the App Drawer and can fill an app slot, whose package value is then `group:<id>`. An app
  can be in several groups; grouping does not hide it from the drawer.
- **AppModel**: One drawer entry: an app, a pinned shortcut, an app group, or the
  private-space header.
  See `data/AppModel.kt`.
- **Swipe gesture / Swipe target**: A *swipe target* (`Constants.SwipeTarget`) is what a
  left or right swipe on Home opens: an app, Productive, Todo, Timer, the Muslim Center,
  or OFF (a Notes value also exists, but Settings no longer offers it).
  `HomeFragment.openSwipeTarget` routes the target. Swipe up always opens the App Drawer;
  swipe down opens notifications or search (`Constants.SwipeDownAction`). Detection lives
  in `OnSwipeTouchListener` / `ViewSwipeTouchListener`.
- **Swipe app**: The app or shortcut assigned to a swipe direction, launched by
  `SwipeLaunchHelper`. It is used when the target is an app, and also when the user swipes
  again in the same direction inside the panel that the first swipe opened.
- **Shortcut**: A pinned app shortcut (Android `ShortcutInfo`) usable as a favourite or
  swipe app. Slots mirror favourites (`isShortcut1..10`, `shortcutId1..10`).
- **Hidden apps**: Apps the user has hidden from the drawer. Stored as
  `package|userHandle` strings in `Prefs.hiddenApps`; filtered out by `getAppsList()`.
- **Mindful launch**: An optional cancellable countdown before opening apps the user has
  opted in (`Prefs.mindfulApps`). Implemented by `MindfulLaunchHelper`.
- **Screen-time goal**: An optional daily usage goal, checked in the app and by
  `ScreenTimeGoalWorker`.
- **Private Space**: Android 15+ separate, lockable user profile. Apps fetched via
  `getPrivateSpaceApps()`; availability toggled by `ACTION_PROFILE_AVAILABLE/UNAVAILABLE`
  broadcasts handled in `MainActivity`.

## Settings, theming, and presentation

- **Prefs**: The `SharedPreferences` wrapper (`data/Prefs.kt`) for launcher and Productive
  settings, as named, typed properties. The public property names are load-bearing: many
  fragments read/write them directly. Notes/todos, widgets and prayer data (including
  prayer settings) have their own stores.
- **Config backup**: User-triggered JSON export/import of `Prefs` plus notes and todos
  (`ConfigBackup`). Distinct from Android auto-backup, which is configured in
  `res/xml/backup_rules.xml` and `data_extraction_rules.xml`.
- **Constants**: App-wide enums/constants (`data/Constants.kt`): user states, swipe
  targets, date/time visibility, font families, swipe-down actions.
- **AppTheme**: Light/dark/system mode (`AppCompatDelegate` night modes), persisted as
  `Prefs.appTheme`.
- **WallpaperLayer**: A full-screen `ImageView` (`binding.wallpaperLayer`) used to paint
  the wallpaper ourselves when Sakina is *not* the default launcher. When it is default,
  the system composites the wallpaper behind the translucent window and the layer stays
  hidden. Managed by `MainActivity.applySolidBackground()` and `loadUserWallpaperAsync()`.
- **Daily Wallpaper**: Optional auto-changing wallpaper fetched on a schedule by
  `WallpaperWorker` (WorkManager). Toggled by `Prefs.dailyWallpaper`.
- **FontFamily**: Selectable typeface (`Constants.FontFamily`, applied via
  `FontHelper`).

## Muslim Center domain (`data/muslim/`, `ui/MuslimCenterFragment`)

- **Muslim Center**: Hub screen for Islamic features, reachable as a swipe target.
- **PrayerTime**: The five daily prayer times (Fajr, Dhuhr, Asr, Maghrib, Isha).
  Models in `PrayerModels.kt`; served by `PrayerTimeRepository` and stored in
  `PrayerTimeStore`. A schedule is *fetched* from the provider, *cached*, or *computed* on
  the device by `PrayerTimeCalculator`.
- **Prayer provider**: `KEMENAG` (Indonesia, through the MyQuran API) or `GLOBAL`
  (Aladhan).
- **Prayer location**: The place prayer times are for: a Kemenag city, or a global place
  with coordinates. Auto-detected through `PrayerLocationHelper`, or picked in Settings
  (Kemenag city search, or a fixed list of global presets). Defaults to Jakarta.
- **Offline location**: An entry in the built-in Indonesian coordinate table
  (`PrayerOfflineLocations`), used to compute Kemenag schedules. Labels that match nothing
  use Jakarta's coordinates.
- **Hijri date**: Today in the Umm al-Qura calendar (`HijriDate`), shown on Home. The user can
  move it a day either way (`Prefs.hijriDateOffset`) to match a local moon sighting.
- **Dzikir / Dhikr**: Remembrance phrases in three sets (`DhikrPeriod`): morning (*dzikir
  pagi*), evening (*dzikir petang*) and after prayer. Content in `DhikrModels.kt`;
  presented in `DhikrPagerFragment` with a persisted tap counter per card.

## Productive domain (`ui/NotePanelFragment`)

- **Productive / Note Panel**: One panel with four modes (`NotePanelMode`): Notes, Todo,
  Timer and Widgets. "Productive" is the user-facing name; "Note Panel" survives in code.
- **Module**: A mode the user can switch on or off in Settings. At least one stays on.
- **Pomodoro / Focus timer**: A countdown timer. `TimerSession` owns its state, persisted
  in `Prefs` under the `pomodoro*` properties; `TimerService` keeps it running when the
  panel is closed. The end is stored as an `elapsedRealtime` deadline, not wall-clock time.
- **Bound widget**: An Android app widget hosted in the Widgets mode (`BoundWidget`,
  `ProductiveWidgetStore`, `ProductiveWidgetHostHelper`).

## Services & system integration (`helper/`)

- **MyAccessibilityService**: Accessibility service that locks the screen (double tap on
  Home, API 28+) and opens recents. Runs in its own process.
- **DeviceAdmin** (`listener/`): Device-admin receiver; the fallback way to lock the
  screen on double tap.
- **usageStats**: Foreground-time / screen-time tracking (`PACKAGE_USAGE_STATS`).
  `EventLogWrapper` wraps raw usage events with timing.
- **FakeHomeActivity**: Temporary HOME activity used only to force the "choose default
  launcher" chooser dialog, then disabled.
- **PinItemActivity**: Handles requests to pin app shortcuts/widgets.

## Architecture shape

- **MainActivity**: Main entry point; hosts the nav graph, owns the wallpaper layer,
  the profile receiver, and theme/restart bookkeeping.
- **MainViewModel**: Shared `ViewModel` across fragments; owns app-list loading, app
  launching, private-space state, usage stats, and worker scheduling. Communicates via
  `LiveData` and `SingleLiveEvent` (one-shot events).

See `CLAUDE.md` for editing constraints and `ARCHITECTURE_REVIEW.md` for known issues.
