# Bug Triage

Test steps and results: `DEVICE_TEST_PLAN.md`, using the same IDs. Source paths are under
`app/src/main/java/app/sakinalauncher/` unless they start with `app/`.

**State on 2026-12-23:** most entries are fixed in code, see the Status column. Several fixes were
then watched working on an Android 14 emulator (AOSP image, no Google services). No physical phone
has been tested. The Details section describes each problem as it was before its fix.

## How to read this

### Evidence types

| Label | Meaning |
|---|---|
| **Source** | Read in this repo's code, or in the source of a library or Android (named where used) |
| **API** | Seen in a live response, with the date |
| **Test** | Result of an automated test that was run |
| **Device** | Result of a step in `DEVICE_TEST_PLAN.md` |
| **Estimate** | Approximate figure, not produced by the app's own code |
| **Hypothesis** | Expected from the evidence, but not observed |

### Classifications

| Class | Meaning |
|---|---|
| **Confirmed bug** | Shown by a live response, or by source alone where the result does not depend on Android runtime behaviour |
| **Likely bug** | Source strongly suggests it; nobody has observed it |
| **Needs device verification** | Depends on how Android or the device behaves |
| **Product decision** | Works as written; whether that is right is a choice |
| **Documentation-only** | Only the docs are wrong |

Classification and evidence are as first triaged, before any fix.

**Severity:** S1 app unusable or data lost; S2 main feature fails or gives wrong results;
S3 feature degraded; S4 minor. Severity assumes the hypothesis is true.

## Summary

**Fixed, seen** means the fixed behaviour was watched on the emulator. **Fixed** means covered by
automated tests or by reading only. **Open** means undecided or unfixed.

| ID | Issue | Classification | Severity | Evidence so far | Status |
|---|---|---|---|---|---|
| V-01.1 | Mindful apps don't open from Home slots or swipes | Likely bug | S2 | Source | Fixed, seen |
| V-01.2 | Cancelling a countdown started in the drawer crashes | Needs device verification | S2 | Source | Fixed, seen (cancel from a Home group) |
| V-01.3 | Pinned shortcuts skip the countdown | Product decision | S4 | Source | Open |
| V-02.1 | Export and import lose the file picker's result | Likely bug | S1 | Source | Fixed, seen |
| V-02.2 | Import merges settings, but the dialog says "replaces" | Product decision | S3 | Source | Open, seen: a theme left at its default is not restored |
| V-03.1 | Whole-number floats are written without a decimal point | Confirmed bug | S4 alone | Source (app, Android, JSON-java) | Handled on import |
| V-03.2 | Import saves such a value as an Int | Likely bug | S3 alone | Source | Fixed |
| V-03.3 | Reading that value as a float crashes the app | Needs device verification | S1 | Source (app, Android) | Fixed |
| V-04.1 | Kemenag monthly request uses a path the API rejects | Confirmed bug | S3 | Source, API | Fixed |
| V-04.2 | Monthly parser expects a different response structure | Confirmed bug | S3 | Source, API | Fixed |
| V-05.1 | Many places have no offline coordinates | Likely bug | S2 | Source, Estimate | Fixed |
| V-05.2 | Substring matching picks the wrong place | Likely bug | S2 | Source | Fixed |
| V-05.3 | Unmatched places use Jakarta without saying so | Product decision | S2 | Source | Now labelled as Jakarta |
| V-05.4 | Computed days are treated as fresh and shown while online | Likely bug | S2 | Source | Fixed |
| V-06 | Widgets pinned by other apps are not kept | Likely bug | S3 | Source | Fixed |
| V-07 | Timer end is easy to miss without overlay permission | Needs device verification | S2 | Source | Fixed, seen |
| V-08.1 | Launcher "Add time" does not open the duration dialog | Likely bug | S4 | Source | Fixed, seen |
| V-08.2 | Overlay "Add time" fails on newer Android versions | Needs device verification | S2 | Source | Fixed, seen on Android 14 |
| V-08.3 | "Add time" does different things in different places | Product decision | S4 | Source | Open |
| V-09 | Panel size setting has no effect | Confirmed bug | S3 | Source | Setting removed |
| V-10.1 | Failure handling for the default launcher can never run | Confirmed bug | S4 | Source | Fixed |
| V-10.2 | Setup button does nothing once Android stops asking | Needs device verification | S3 | Source | Fixed. The state where Android no longer asks was not reached |
| V-10.3 | No message after the user declines | Product decision | S4 | Source | Open |
| D-01 | `ARCHITECTURE_REVIEW.md` implied JVM tests can't cover V-03 | Documentation-only (corrected) | S4 | Source | Corrected |
| E-01 | A permission question closes the screen that asked it | Confirmed bug | S2 | Device, Test | Fixed, seen |
| E-02 | Auto-detect gives up when the phone cannot name the place | Confirmed bug | S2 | Device, Test | Fixed, seen |
| E-03 | Mindful check mark and message close icon are drawn in the background colour | Confirmed bug | S3 | Device | Fixed, seen |
| E-04 | "Time's up" popup can vanish without a trace | Confirmed bug | S2 | Device, Test | Fixed, seen |
| E-05 | A Productive or Settings dialog outlives its screen and crashes the app | Confirmed bug | S1 | Device, Test | Fixed, seen |
| E-06 | A drawer row can show and open another app while the list changes | Confirmed bug | S2 | Test | Fixed |
| E-07 | Pausing an app below a group or during a search does not show its check mark | Confirmed bug | S3 | Test | Fixed, seen |
| E-08 | Most Settings rows react only on the small value at the right | Confirmed bug | S3 | Device, Test | Fixed, seen |
| E-09 | Field hints, empty checkboxes and small captions are too faint or too small | Confirmed bug | S3 | Measured | Fixed, seen in the light theme |

E entries were found on the emulator on 2026-12-23. E-01: the first timer start and "Auto detect
location" both ended on Home, and the location was never read. E-04: Android's Settings app hides
popups, and Android stops the idle service, popup included, after about a minute. E-05: open the
timer duration, press Home, press Save. E-06 also made the group deletion test fail now and then.

## Details

### V-01 Mindful launch

- **Source:** for a mindful app, `launchApp` posts `mindfulLaunchEvent` and returns without
  launching. Only `AppDrawerFragment` observes that event. Home slots and swipe apps use the same
  function.
- **Source:** the event stays pending until an observer receives it (`SingleLiveEvent`).
- **Source:** the drawer closes itself right after starting the countdown, and Cancel then calls
  `requireContext()` on the drawer.
- **Source:** pinned shortcuts use `launchShortcut`, which has no mindful check.
- **Hypothesis (V-01.1):** nothing opens from Home, and the countdown appears the next time the
  drawer opens.
- **Hypothesis (V-01.2):** Cancel throws, because the drawer is no longer attached.
- **Impact:** apps the user marked appear broken.
- **Files:** `MainViewModel.kt` (`selectedApp`, `launchApp`), `ui/AppDrawerFragment.kt`,
  `ui/HomeFragment.kt`, `helper/MindfulLaunchHelper.kt`, `helper/SwipeLaunchHelper.kt`,
  `helper/SingleLiveEvent.kt`

### V-02 Backup export and import

**V-02.1 Lost result**
- **Source:** `MainActivity` pops to Home in `onStop` and `onUserLeaveHint` unless
  `suppressHomeOnBackground` is set. `SettingsFragment` does not set it. A comment in
  `MainActivity` describes the same failure for the widget flow.
- **Hypothesis:** Settings is destroyed while the file picker is open. Export would leave an empty
  file, and import would never ask for confirmation.
- **Impact:** a user may rely on an empty backup.

**V-02.2 Merge or replace (current behaviour, no decision made)**

| Data | What import does today (Source) |
|---|---|
| Settings present in the backup | Overwritten |
| Settings missing from the backup | Kept |
| Notes and todos | Replaced entirely, even if the backup has none |
| Widgets, prayer settings | Not in the backup; unchanged |

- The dialog says: "This replaces your current settings, notes and to-dos with the contents of the
  backup file." That is accurate for notes and todos, but not for settings missing from the backup.
- Either the wording or the behaviour could change. That decision is open.
- **Files:** `MainActivity.kt`, `ui/SettingsFragment.kt` (`exportLauncher`, `importLauncher`,
  `showImportConfirm`), `data/ConfigBackup.kt`

### V-03 Backup value types

Three separate claims. **Proving one does not prove the next.**

**V-03.1 JSON serialisation**
- **Source (app):** export writes floats with `put(key, value.toDouble())`.
- **Source (Android `org.json`, libcore main branch, read 2026-12-22):** `numberToString` writes a
  whole-number double as an integer, so `1.0` becomes `1`.
- **Source (JSON-java 20240303, used in unit tests):** also removes the trailing `.0`.
- **Not covered today:** the existing round-trip test uses `0.90`, which keeps its decimals.

**V-03.2 Type saved by import**
- **Source (Android `JSONTokener`, same branch):** a number without a decimal point that fits is
  read as an Int.
- **Source (app):** `importJson` saves an Int with `putInt`.
- **Hypothesis:** after import, the preferences file has an `<int>` where the app expects a
  `<float>`.

**V-03.3 Crash on read**
- **Source (app):** `Prefs` calls `getFloat` with no guard.
- **Source (Android `SharedPreferencesImpl`):** `getFloat` casts the stored value to `Float`.
- **Hypothesis:** the cast throws `ClassCastException`. For `TEXT_SIZE_SCALE`, the read is in
  `MainActivity.attachBaseContext`, so the app would crash on every start.

**Scope**
- Affected keys: `TEXT_SIZE_SCALE` at exactly 1.0, and `PRODUCTIVE_DIALOG_WIDTH_SCALE` at 100%.
  These are the only float preferences.
- Only if the user has set the value. Defaults that were never saved are not exported.
- **Impact:** if Sakinah is the default launcher, Home stops working until app data is cleared.
- **Fix order:** V-02.1 may currently prevent anyone reaching this. Fix V-03 before or together
  with V-02.1.
- **Files:** `data/ConfigBackup.kt`, `data/Prefs.kt`, `MainActivity.kt`,
  `app/src/test/java/app/sakinalauncher/data/ConfigBackupCodecTest.kt`

### V-04 Kemenag monthly schedule

**V-04.1 Endpoint format**

| Path after `sholat/jadwal/{cityId}/` | API, 2026-12-22 | Used by the app |
|---|---|---|
| `2026/12` | 404, "Data tidak ditemukan .." | Yes, for the month |
| `2026-12` | 200 | No |
| `today` | 200 | Yes, as the fallback |

**V-04.2 Response structure**

API, 2026-12-22, shortened. `jadwal` is an **object keyed by date**, for both `2026-12` and `today`:

```json
{
  "status": true,
  "message": "success",
  "data": {
    "id": "58a2fc6ed39fd083f55d4182bf88826d",
    "kabko": "KOTA JAKARTA",
    "prov": "DKI JAKARTA",
    "jadwal": {
      "2026-12-01": {
        "tanggal": "Selasa, 01/12/2026",
        "imsak": "03:56", "subuh": "04:06", "terbit": "05:25", "dhuha": "05:54",
        "dzuhur": "11:45", "ashar": "15:10", "maghrib": "17:58", "isya": "19:13"
      }
    }
  }
}
```

| Type | `jadwal` declared as (Source) | Matches the API |
|---|---|---|
| `PrayerScheduleDataDto` (today) | `Map<String, PrayerTimesDto>` | Yes |
| `PrayerMonthlyDataDto` (month) | `List<PrayerTimesDto>` | No |

- **Any fix must change both the path and the response type or parser**, including the code that
  reads the list (`toDomainList`). Correcting only the path would still fail to parse.
- **Source:** the unit-test fake returns a list, so existing tests do not show this.
- **Impact:** low alone, because the app falls back to `today`. Other days are then computed on the
  device, which exposes V-05.
- **Files:** `data/muslim/PrayerApi.kt`, `data/muslim/PrayerTimeRepository.kt`
  (`refreshKemenagMonth`, `toDomainList`),
  `app/src/test/java/app/sakinalauncher/data/muslim/PrayerTimeRepositoryTest.kt`

### V-05 Prayer locations

Four separate problems that can combine. They affect **computed** Kemenag times, not times fetched
from the API.

**V-05.1 Missing offline coordinates**
- **Source:** computed times need coordinates from a fixed table in `PrayerOfflineLocations`.
- **Estimate:** about **383 of 517** places in the live MyQuran list match nothing in it. This came
  from a script that approximates the app's matching. **Do not quote it as fact** until the exact
  `PrayerOfflineLocations.match` has been run over the list.

**V-05.2 Wrong substring match**
- **Source:** `match` accepts a table name contained in the label, or the reverse. `SOLOK` (West
  Sumatra) contains `SOLO` (Central Java), and `BATU BARA` (North Sumatra) contains `BATU` (East
  Java).
- **Hypothesis:** these places get another city's coordinates. They count as matched, so they are
  not part of the V-05.1 estimate.

**V-05.3 Jakarta fallback**
- **Source:** `matchOrJakarta` uses Jakarta's coordinates and time zone when nothing matches. This
  is deliberate and has a unit test, `unknownCityFallsBackToJakartaRatherThanFailing`.
- **Source:** the schedule keeps the chosen city's name, and nothing says the times are Jakarta's.
- **Open decision:** what to show for a place with no coordinates.

**V-05.4 Computed days treated as fresh**
- **Source:** `selectCity` stores 14 computed days, then fetches today. Stored days are stamped with
  the current time and count as fresh for 5 days, so `getOrFetchToday` returns them without a
  network call.
- **Hypothesis:** from the day after choosing a city, computed times are shown even while online.
  For places affected by V-05.1 or V-05.2, those times are wrong.
- This applies to every Kemenag place, but matters less where the coordinates are right.

**Impact:** users may pray at the wrong time with nothing to warn them.

**Files:** `data/muslim/PrayerOfflineLocations.kt`, `data/muslim/PrayerTimeRepository.kt`
(`selectCity`, `getOrFetchToday`, `activePlace`), `data/muslim/PrayerTimeStore.kt`,
`data/muslim/PrayerModels.kt` (`CACHE_TTL_MILLIS`)

### V-06 Widgets pinned by other apps

There are two separate ways to add a widget. **This issue is only about the second.**

| | Added in the Productive panel | Pinned by another app |
|---|---|---|
| Started by | "Add widget" in Productive > Widgets | An "add widget" button in another app, through Android's pin request |
| Handled by | `NotePanelFragment`, `ProductiveWidgetHostHelper` | `PinItemActivity` |
| Widget ID | Allocated and bound by Sakinah's widget host | Never allocated or bound |
| Saved | Yes, in `ProductiveWidgetStore` | Only if the request already contains an ID |
| Triage | No bug recorded here; used as the control test | **V-06** |

- **Source:** `PinItemActivity` accepts the request without giving a widget ID, then looks for one
  in the request's own extras. If none is found, it shows the same message as success.
- **Hypothesis:** those extras hold no usable ID, so the other app is told it worked but no widget
  appears.
- **Files:** `helper/PinItemActivity.kt`, `data/ProductiveWidgetStore.kt`

### V-07 Timer end without overlay permission

- **Source:** the fallback alert uses the `timer_countdown` channel, which has low importance. The
  app never calls `canUseFullScreenIntent()`.
- **Hypothesis:** Android shows only a silent entry in the shade, or nothing if notifications are
  denied. This varies by Android version, manufacturer and user settings.
- **Impact:** a focus timer that ends unnoticed fails at its main job.
- **Files:** `timer/TimerService.kt`, `ui/NotePanelFragment.kt` (`startTimer`)

### V-08 Timer "Add time"

| Where | What the code does (Source) |
|---|---|
| Productive panel | Opens the duration dialog |
| Overlay over other apps | Restarts at the saved focus duration |
| Dialog in the launcher | Opens the panel on its last-used tab, which may or may not be Timer |

- **Source (V-08.1):** a comment in `MainActivity` says the launcher dialog opens the duration
  dialog. The code passes no such instruction.
- **Hypothesis (V-08.2):** the overlay button restarts the foreground service from the background
  after removing the overlay. Newer Android versions may refuse, and the call is not guarded.
- **Files:** `timer/TimerService.kt`, `MainActivity.kt` (`showTimerDoneFromService`),
  `ui/NotePanelFragment.kt` (`showTimerDoneDialog`)

### V-09 Panel size

- **Source:** outside Settings, the saved size is read only in `applyPanelSize`, through
  `topSpacerWeight`, which always returns 0. `contentHeightFraction` has no callers.
- **Source:** a comment shows the layout change was deliberate, so the setting was left behind.
- **Open decision:** remove the setting, or make it work again.
- **Files:** `data/Constants.kt`, `ui/NotePanelFragment.kt` (`applyPanelSize`),
  `ui/SettingsFragment.kt`

### V-10 Default launcher

- **Source (V-10.1):** `launcherResetFailed` is observed but never set, so its fallback to system
  settings cannot run.
- **Source:** `onActivityResult` does nothing when the request is declined.
- **Hypothesis (V-10.2):** Android can stop showing the request after repeated refusals. The button
  would then appear to do nothing.
- **Files:** `MainActivity.kt`, `MainViewModel.kt`, `helper/Extensions.kt`

### D-01 Documentation

`ARCHITECTURE_REVIEW.md` implied that JVM tests could not cover V-03 because they use a different
`org.json`. Both versions drop the decimal, so V-03.1 and the decoding half of V-03.2 can be tested
on the JVM. Corrected on 2026-12-22.

## Automated test options

Ideas from the first triage; many have since been written. JUnit and Robolectric are already set up. Instrumentation and UI tests
would need new dependencies.

| Type | Covers |
|---|---|
| JVM unit | V-03.1 round trip of `1.0f`; V-04.2 parsing a saved real response; V-05.1 and V-05.2 running a saved city list through the real `match` |
| JVM unit, needs a controllable clock | V-05.4 |
| Robolectric | V-01.1, V-02.2, V-03.2, V-03.3, V-09. Useful evidence, but not a device result |
| Instrumentation | V-01.2, V-02.1, V-08.1 |
| API check | V-04.1. Keep it out of the release workflow, so an outage can't block a release |
| Device only | V-06, V-07, V-08.2, V-10.2 |

## Open product decisions

1. Should pinned shortcuts to a mindful app also pause? (V-01.3)
2. Should a countdown continue after the user presses Home? It is now cancelled. (V-01g in the test
   plan)
3. Should import merge or replace settings? (V-02.2)
4. A place with no offline coordinates now shows Jakarta's times under Jakarta's name. Every
   Kemenag place has coordinates, so this needs an unknown name. Is that enough? (V-05.3)
5. What should "Add time" do everywhere? (V-08.3)
6. The countdown has a Close and a Cancel button that do the same thing. Keep one?
7. Should declining the launcher request show a message? (V-10.3)
