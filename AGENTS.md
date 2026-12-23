# AGENTS.md

Guidance for coding agents working in this repository.

## Project Overview

**Sakinah Launcher** is a minimal Android home-screen replacement (launcher) with Muslim-focused features (prayer times, dhikr) and a Productive panel (notes, todo, timer, widgets). It is based on the open-source [Olauncher](https://github.com/tanujnotes/Olauncher) foundation, but this repo is **not** upstream Olauncher — app identity, package, and features are Sakinah’s.

| | |
|--|--|
| **App name** | Sakinah Launcher |
| **Package** | `app.sakinalauncher` |
| **Min SDK** | 24 (Android 7.0) |
| **Target / compile SDK** | 36 (Android 16) |
| **Language** | Kotlin 2.1.20 |
| **Build** | Gradle 8.11.1, AGP 8.9.1, JDK 17 or 21 (JDK 25 is rejected) |

`app/build.gradle` and `gradle/libs.versions.toml` are authoritative for versions.

## Build Commands

From the **repo root** (`sakina-launcher` / `Sakina-Launcher`), not an `Olauncher` subfolder:

```bash
# Windows
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
.\gradlew.bat installDebug
.\gradlew.bat clean
.\gradlew.bat check
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lint

# Unix: same tasks
./gradlew assembleDebug
```

Requires `JAVA_HOME` and Android SDK (`local.properties` → `sdk.dir`, or `ANDROID_HOME`).

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`  
Debug `applicationId` suffix: `.debug` (side-by-side with release).

Release builds are minified with R8 and signed with the debug key unless the Gradle properties `releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias` and `releaseKeyPassword` are all set.

## CI and releases

| Workflow | Trigger | Does |
|--|--|--|
| `build-apk.yml` | Manual only | Unit tests, debug APK artifact |
| `release-apk.yml` | **Every push to `master`**, or manual | Unit tests, release APK, public GitHub Release tagged `<versionName>-build.<run number>` |

- Nothing runs on pull requests, and pushing a tag does not trigger a release.
- `versionName` already contains the `v` prefix.
- Files ending in `.yml.disabled` are inactive history.

## Project Structure

Single main Activity (`MainActivity`) + Navigation Component fragments:

- `HomeFragment` — home screen, favourites, swipe gestures  
- `AppDrawerFragment` — full app list + search  
- `SettingsFragment` — configuration  
- `NotePanelFragment` — **Productive** (Notes / Todo / Timer / Widgets)  
- `MuslimCenterFragment` / `DhikrPagerFragment` — Islamic features  

Outside the graph: `PinItemActivity` (pin shortcut/widget requests) and `FakeHomeActivity`.

**Data:** `data/Prefs.kt`, `data/Constants.kt`, `data/NotePanel*`, `data/ProductiveWidgetStore.kt`, `data/ConfigBackup.kt`, `data/muslim/`  
**Timer:** `data/TimerSession.kt` (state), `timer/TimerService.kt` (foreground service)  
**ViewModel:** `MainViewModel.kt`  
**Helpers:** `helper/` (launcher utils, AppDialog, widget host, accessibility, workers, etc.)  
**Tests:** `app/src/test/` only (JUnit + Robolectric); there are no instrumentation tests

## External integrations

| Service | Used for | Where |
|--|--|--|
| `api.myquran.com/v3` | Indonesian cities and prayer times (Kemenag) | `data/muslim/PrayerApi.kt` |
| `api.aladhan.com/v1` | Global prayer times | `data/muslim/PrayerApi.kt` |
| Upstream author's GitHub gist, Unsplash fallback | Daily wallpaper URLs | `data/Constants.kt`, `helper/Utils.kt` |

Location uses the framework `LocationManager` and `Geocoder`; there is no Play Services dependency.

## Key features (short)

- HOME intent launcher; `FakeHomeActivity` for default-launcher chooser  
- 0–10 favourite apps on Home  
- Left/right swipe targets: app, Productive, Todo, Timer, Muslim Center, OFF  
- Productive: dialog width and module toggles in Settings; AppWidget host tab. A panel-size setting is shown but currently has no effect  
- Hidden apps, app rename, private space (API 35+)  
- Screen time and daily goal, mindful launch (countdown before chosen apps)  
- Daily wallpaper, config export/import  
- ViewBinding; R8 on release  

Known problems with these features are listed in `ARCHITECTURE_REVIEW.md`.

## Naming note

Production and test code both use package `app.sakinalauncher`. “Olauncher” remains only in attribution, a code comment and historical docs. The app name is **Sakinah**; the repo, package and some identifiers use the older spelling `Sakina`. Use Sakinah in new user-facing text and docs, and don't rename existing identifiers.

## Agent skills

### Issue tracker

Issues live in GitHub Issues on `Bsraccc1/Sakina-Launcher`, via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Domain docs

Single-context: one `CONTEXT.md` glossary plus `docs/adr/` at the repo root (not created yet; no ADRs exist). See `docs/agents/domain.md`.

### Local build note (Linux machine only)

This applies to one maintainer's Linux checkout, where `gradlew` is not executable and the system JDK is 25, which AGP 8.9.1 rejects. Elsewhere, point `JAVA_HOME` at any JDK 17 or 21. On that machine, run tests as:

```bash
JAVA_HOME=/home/bsracc/jdks/jdk-21.0.12.1+1 sh gradlew testDebugUnitTest
```
