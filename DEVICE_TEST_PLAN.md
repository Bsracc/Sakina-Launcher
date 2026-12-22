# Device Test Plan

**Status: no test in this plan has been run.** Evidence, severity and source files are in
`BUG_TRIAGE.md`, using the same IDs.

Result values: `NOT RUN`, `PASS`, `FAIL`, `BLOCKED`. Replace `NOT RUN` only after carrying out the
step. Describe what was seen, and attach a recording or logcat to each `FAIL`. "Expected" is what a
user should get, not a prediction.

## 1. Safety

**Do not run tests marked [DESTRUCTIVE] on anyone's primary phone.** Use an emulator or a spare
device with nothing to lose.

- [DESTRUCTIVE] tests clear app data, change the system date, or may leave the app unable to start.
- Keep another launcher installed. During V-03, keep it as the default.
- Always use the debug build (`app.sakinalauncher.debug`), which has its own data. Check the package
  name before any `pm clear`.

## 2. Setup

### Devices

| Device | Android (API) | Needed for |
|---|---|---|
| A, emulator with Google Play | 14 (34) | All tests |
| B, emulator or spare phone | 16 (36), or 15 (35) | V-07, V-08: newer service and overlay rules |
| C, emulator | 9 (28) | V-10d: launcher flow without the role dialog |
| D, spare phone, ideally not a Pixel | 13 (33) or newer | V-02, V-06, V-07: manufacturer differences |

### Build

- JDK 17 or 21 and Android SDK 36, then `.\gradlew.bat installDebug`.
- Repeat every `FAIL`, plus V-02 and V-05, on a locally built release APK, because R8 changes that
  build. Use a spare device without the published app: a different signature blocks the install, and
  uninstalling the published app deletes its data.
- Building locally publishes nothing. Pushing to `master` does.

### Test apps

| Purpose | App |
|---|---|
| Mindful target | An ordinary app such as Chrome (not Settings or Phone, which are exempt) |
| Pinned shortcut control | Chrome, "Add to Home screen" |
| Pinned widget source | Any app with its own "add widget" button. Check that it works on the stock launcher first |
| Second launcher | The stock launcher |

### Test data

- Three notes (one with emoji, one multi-line) and three todos (one done).
- Four Home slots filled, one hidden app, one renamed app.
- Prayer places: `KOTA JAKARTA` (control), `KAB. ACEH BARAT` and `KAB. SLEMAN` (believed missing from
  the offline table), `KOTA SOLOK` (believed to match `SOLO`).
- Official Kemenag times for each place, for today and tomorrow.

### Permissions and settings

- Start each test from the permissions it lists.
- Set "Display over other apps" by hand in system settings.
- Turn off Do Not Disturb and battery saver for V-07 and V-08.

### Commands (Git Bash)

```bash
export MSYS_NO_PATHCONV=1
PKG=app.sakinalauncher.debug
adb devices                                     # check which device is connected first
adb logcat -c                                   # before a test
adb logcat -d | grep -A20 "FATAL EXCEPTION"     # after a test
adb shell run-as $PKG cat shared_prefs/app.sakinalauncher.xml
adb shell run-as $PKG cat shared_prefs/app.sakinalauncher.muslim_center.xml
adb shell run-as $PKG cat shared_prefs/app.sakinalauncher.productive_widgets.xml
adb shell dumpsys notification --noredact | grep -A15 $PKG
adb shell am start -n $PKG/app.sakinalauncher.MainActivity
adb shell pm clear $PKG                         # [DESTRUCTIVE] erases the debug app's data
```

## 3. Recommended order

1. Build, and run the existing unit tests.
2. V-04a (no device needed).
3. V-02, because its result decides how V-03 is run.
4. V-03, on an emulator only.
5. V-05, on an emulator or spare device.
6. V-01.
7. V-07 and V-08 together.
8. V-10, then V-06 (needs Sakinah as the default launcher), then V-09.
9. Repeat failures, plus V-02 and V-05, on a release build.
10. Update `BUG_TRIAGE.md`.

## 4. Tests

### V-01 Mindful launch

Preconditions: mindful launch on, 3 seconds, Chrome opted in. Chrome is in slot 1 and is also the
swipe-left app, with the swipe-left target set to "App". "Restart" means force-stop and reopen.

| ID | Steps | Expected | Actual |
|---|---|---|---|
| V-01a | Tap slot 1 on Home. Wait 10 s | Countdown, then Chrome opens | NOT RUN |
| V-01b | Restart. Swipe left on Home. Wait 10 s | Countdown, then Chrome opens | NOT RUN |
| V-01c | Restart. Tap slot 1. If nothing happens, swipe up to open the drawer | No countdown for the earlier tap | NOT RUN |
| V-01d | Restart. Tap Chrome in the drawer and wait | Countdown, then Chrome opens | NOT RUN |
| V-01e | Tap Chrome in the drawer, wait 1 s, tap Cancel | "Launch cancelled"; no crash | NOT RUN |
| V-01f | As V-01e, but press Back | Countdown closes; no crash | NOT RUN |
| V-01g | Start a countdown, then press the Home button | Record only: product decision | NOT RUN |
| V-01h | Control: mindful launch off, tap slot 1 | Chrome opens at once | NOT RUN |
| V-01i | Mindful launch on, tap a Chrome pinned shortcut in slot 2 | Record only: product decision | NOT RUN |

### V-02 Backup export and import

Preconditions: test data loaded. Write down the text size, theme and slots. Use text size 1.1 and
dialog width 90% here, so that V-03 cannot affect the result.

| ID | Steps | Expected | Actual |
|---|---|---|---|
| V-02a | Settings > Export settings, save to Downloads | "Settings exported"; Settings still open | NOT RUN |
| V-02b | Open the saved file | Valid JSON, larger than 0 bytes | NOT RUN |
| V-02c | Settings > Import settings, pick a valid backup | Confirmation dialog appears | NOT RUN |
| V-02d | Confirm the import | "Settings imported"; settings, notes and todos match the backup | NOT RUN |
| V-02e | Export. Then set a value that is missing from the file, and import the file | Record whether the new value is kept: product decision | NOT RUN |
| V-02f | Import a random text file | "Not a valid backup" message; nothing changes | NOT RUN |
| V-02g | Open the import picker and press Back | Settings still open; nothing changes | NOT RUN |

- If V-02a or V-02c fails, record which screen shows after the picker closes.
- If the confirmation dialog never appears, mark V-02d to V-02f `BLOCKED`.

### V-03 Backup value types [DESTRUCTIVE] (emulator only)

This may make the app crash on every start. Recover with `adb shell pm clear $PKG`. Keep the stock
launcher as the default.

Preconditions: set text size to 1.1 and tap another row to apply it. Then set it back to 1.0 and
apply. The preferences file must show `<float name="TEXT_SIZE_SCALE" value="1.0" />`.

The stages are separate. A result for one says nothing about the others.

| ID | Stage | Steps | Expected | Actual |
|---|---|---|---|---|
| V-03a | Serialisation | Export, then open the file | `TEXT_SIZE_SCALE` keeps its decimal type; record `1.0` or `1` | NOT RUN |
| V-03b | Saved type | Import that file, then read the preferences file | Still `<float>`, not `<int>` | NOT RUN |
| V-03c | Reading | After V-03b, start the app | Starts normally | NOT RUN |
| V-03d | All, dialog width | Repeat with dialog width at 100%, then open Settings | Settings opens | NOT RUN |
| V-03e | Control | Repeat with text size 1.1 | Starts normally | NOT RUN |

If V-02 blocks importing, mark V-03b `BLOCKED` and test reading alone:

```bash
adb shell am force-stop $PKG
adb exec-out run-as $PKG cat shared_prefs/app.sakinalauncher.xml > prefs.xml
# In prefs.xml, change the TEXT_SIZE_SCALE line to:
#   <int name="TEXT_SIZE_SCALE" value="1" />
adb push prefs.xml /data/local/tmp/prefs.xml
adb shell run-as $PKG cp /data/local/tmp/prefs.xml shared_prefs/app.sakinalauncher.xml
adb shell am start -n $PKG/app.sakinalauncher.MainActivity
```

| ID | Stage | Expected | Actual |
|---|---|---|---|
| V-03f | Reading only, with an edited file | Starts normally | NOT RUN |

A crash in V-03f shows what a wrong type does. It does not show that import creates one.

### V-04 Kemenag monthly schedule

API check, from any computer:

```bash
ID=58a2fc6ed39fd083f55d4182bf88826d   # KOTA JAKARTA on 2026-12-22
B=https://api.myquran.com/v3/sholat/jadwal
curl -s -w '\n%{http_code}\n' "$B/$ID/2026/12?tz=Asia/Jakarta"   # format the app uses
curl -s -w '\n%{http_code}\n' "$B/$ID/2026-12?tz=Asia/Jakarta"
```

| ID | Steps | Expected | Actual |
|---|---|---|---|
| V-04a | Run both calls. Record the status and whether `jadwal` is an object or a list | The app's format returns 200, in the structure its parser expects | NOT RUN on a device. API observation 2026-12-22: the app's format returned 404; `2026-12` returned 200 with `jadwal` as an object |
| V-04b | Online, source Kemenag: select KOTA JAKARTA, open Muslim Center | Today's times match the official schedule | NOT RUN |
| V-04c | Read the muslim_center preferences file and compare the `source` of each stored day | Days after today also came from Kemenag | NOT RUN |

### V-05 Prayer locations [DESTRUCTIVE] (changes the system date)

Preconditions: emulator or spare device, online, source Kemenag, automatic date and time on. Use a
place not selected before, or clear app data first.

**A. Coordinates (V-05.1, V-05.2, V-05.3)**

| ID | Problem | Steps | Expected | Actual |
|---|---|---|---|---|
| V-05a | Missing coordinates, Jakarta fallback | Select KAB. ACEH BARAT. Turn on airplane mode, set the date to tomorrow, reopen Muslim Center | Close to official times, or clearly marked as approximate | NOT RUN |
| V-05b | Missing coordinates, Jakarta fallback | As V-05a with KAB. SLEMAN | As V-05a | NOT RUN |
| V-05c | Wrong substring match | As V-05a with KOTA SOLOK. Also compare with Surakarta's times | Solok's times, not Surakarta's | NOT RUN |
| V-05d | Control | As V-05a with KOTA JAKARTA | Within a few minutes of official times | NOT RUN |
| V-05e | Default place | Clear data. Open Muslim Center without choosing a place | User can tell that Jakarta is a default | NOT RUN |

**B. Stale cached schedules (V-05.4)**

| ID | Steps | Expected | Actual |
|---|---|---|---|
| V-05f | Online: select KAB. ACEH BARAT and compare today's times | Match the official schedule | NOT RUN |
| V-05g | Stay online, set the date to tomorrow, reopen Muslim Center | Match tomorrow's official times | NOT RUN |
| V-05h | As V-05g, but note the source line and the stored `source` for that day | Times came from Kemenag, not from on-device computation | NOT RUN |
| V-05i | As V-05g with the date 6 days ahead | Match the official times | NOT RUN |

- If secure connections fail after changing the date, note it. That is a side effect of the test.
- Estimate: Aceh Barat is about 11 degrees west of Jakarta in the same time zone, so Jakarta-based
  Dhuhr would be roughly 40 minutes early. That makes it the easiest place to judge.
- Restore automatic date and time afterwards.

### V-06 Widgets pinned by other apps

Preconditions: Android 8 or newer, Sakinah debug build set as the default launcher.

| ID | Route | Steps | Expected | Actual |
|---|---|---|---|---|
| V-06a | Pinned by another app | In the widget app, use its own "add widget" button | Clear success or failure message | NOT RUN |
| V-06b | Pinned by another app | Open Productive > Widgets | The widget is there and shows content | NOT RUN |
| V-06c | Pinned by another app | Read the productive_widgets preferences file | The widget is listed | NOT RUN |
| V-06d | Control: Productive panel | Productive > Widgets > "Add widget", same widget | It appears, works, and is still there after a restart | NOT RUN |
| V-06e | Control: pinned shortcut | Add a Chrome shortcut to Home | It appears in the app drawer | NOT RUN |

A pass in V-06d says nothing about V-06a to V-06c, because they use different code.

### V-07 Timer finishes without overlay permission

Preconditions: 15-second timer. Start it, move to the state listed, and wait.

| ID | Overlay | Notifications | State | Expected | Actual |
|---|---|---|---|---|---|
| V-07a | Off | Allowed | Another app open | Noticeable alert | NOT RUN |
| V-07b | Off | Allowed | Screen locked | Noticeable alert | NOT RUN |
| V-07c | Off | Denied | Another app open | User is told, or was warned beforehand | NOT RUN |
| V-07d | Off | Allowed | Sakinah Home | Noticeable alert | NOT RUN |
| V-07e | On | Allowed | Another app open (control) | Full-screen "Time's up" | NOT RUN |
| V-07f | Off | Allowed | Timer tab open (control) | "Time's up" dialog in the panel | NOT RUN |

Record each of these: heads-up, sound, vibration, screen woken, shade entry only, or nothing. Where
a notification appears, tap it: the "Time's up" dialog should open.

### V-08 Timer "Add time"

| ID | Steps | Expected | Actual |
|---|---|---|---|
| V-08a | Finish with the Timer tab open, tap Add time | Duration dialog | NOT RUN |
| V-08b | Overlay off, finish in another app, tap the notification, tap Add time | Timer tab with the duration dialog | NOT RUN |
| V-08c | As V-08b, but switch to the Notes tab before leaving the app | Timer tab, not Notes | NOT RUN |
| V-08d | Overlay on, finish in another app, tap Add time | Timer restarts; notification returns; no crash | NOT RUN |
| V-08e | As V-08d with a timer longer than 1 minute, on devices A and B | As V-08d | NOT RUN |

After V-08d and V-08e, check logcat for `ForegroundServiceStartNotAllowedException`.

### V-09 Panel size

| ID | Steps | Expected | Actual |
|---|---|---|---|
| V-09a | Screenshot Productive at Compact, Comfortable and Full | Three visibly different sizes | NOT RUN |
| V-09b | Repeat in landscape, if the device allows it | As V-09a | NOT RUN |

### V-10 Default launcher feedback [DESTRUCTIVE] (clears app data)

Preconditions: Sakinah is not the default. Clear the debug app's data between tests.

| ID | Device | Steps | Expected | Actual |
|---|---|---|---|---|
| V-10a | A | Tap "Set as default launcher", then dismiss the request | The button stays. Record any message: product decision | NOT RUN |
| V-10b | A | Decline until Android stops asking, then tap again | Something visible happens | NOT RUN |
| V-10c | A | Accept Sakinah | Goes to Home, with no extra settings page | NOT RUN |
| V-10d | C | Tap "Set as default launcher" | A launcher chooser or settings page opens | NOT RUN |

## 5. Test runs

| Date | Device | Android | Build | Tester | Tests run | Notes |
|---|---|---|---|---|---|---|
| | | | | | | |
