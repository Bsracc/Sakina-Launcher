# GitHub Actions Setup

This repository builds Android APKs with GitHub Actions.

## Active Workflows

Two workflows are active, both in `.github/workflows/`:

| File | Trigger | What it does |
|--|--|--|
| `release-apk.yml` | Every push to `master`, or manual run | Runs unit tests, builds the release APK, verifies its signature, and publishes a GitHub Release with the APK and a `.sha256` file |
| `build-apk.yml` | Manual run only | Runs unit tests and uploads a debug APK as a workflow artifact |

Nothing runs on pull requests, and pushing a tag does not start a release. The files ending in
`.yml.disabled` are older workflows (tag-triggered releases and pull-request builds) kept for reference.

## Create a Release

1. Update `versionCode` and `versionName` in `app/build.gradle` (`versionName` already includes the `v`):

```gradle
versionCode 114
versionName "v6.6.4"
```

2. Commit and push to `master`:

```bash
git add app/build.gradle
git commit -m "chore: bump version"
git push origin master
```

The workflow creates a release tagged `<versionName>-build.<run number>` (for example
`v6.6.4-build.9`) with the file `Sakinah-Launcher-<versionName>-build.<run number>.apk`. It fails
if that tag already exists. Because every push to `master` publishes, a push without a version
bump still creates a release.

## Manual Build

Open the Actions tab and run **Build & Publish Release APK** (publishes a release) or
**Build Debug APK** (artifact only) with `workflow_dispatch`.

## Signing Note

The project signs release builds with the debug signing config in `app/build.gradle` unless the Gradle properties `releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias` and `releaseKeyPassword` are all set. `release-apk.yml` does not set them, and it generates a debug keystore on the runner when none exists, so GitHub Actions can produce an installable APK without extra secrets.

For Play Store or long-term production distribution, replace this with a private release keystore and configure GitHub Secrets.
