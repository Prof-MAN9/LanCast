# Submitting LanCast to F-Droid

This project cannot be submitted to F-Droid automatically because submissions require a GitLab account and a Merge Request against `fdroid/fdroiddata`. The repository licensing, Gradle setup, and Fastlane metadata in `fastlane/metadata/android/en-US/` are prepared below.

## Completed

1. **Open-source license**: Added GNU GPL v3.0 (`LICENSE`) at the repository root (`GPL-3.0-only`).
2. **Removed proprietary plugins & dependency references**:
   - Removed `com.google.gms.google-services`, `com.google.android.libraries.mapsplatform.secrets-gradle-plugin`, and unused KSP plugin declarations.
   - Removed commented-out Firebase, Play Services, Google ID, Credentials, and App Check references from `app/build.gradle.kts` and `gradle/libs.versions.toml`, plus `googleServices.missing.passthrough` from `gradle.properties`.
   - Disabled Play dependency metadata in both APKs and bundles (`dependenciesInfo { includeInApk = false; includeInBundle = false }`).
3. **Standard FOSS repositories**: Restricted `google()` in `settings.gradle.kts` to `com.android.*` and `androidx.*` groups only; all remaining dependencies resolve from `mavenCentral()`.
4. **Fastlane metadata**: `fastlane/metadata/android/en-US/` contains `title.txt`, `short_description.txt`, `full_description.txt`, and `changelogs/11.txt`.

## Remaining Items Before Opening an F-Droid Merge Request

1. **Public repository & release tag**:
   - Repository is set to `Prof-MAN9/LanCast` (`https://github.com/Prof-MAN9/LanCast`) in `fdroid/com.aistudio.lancast.xktqvb.yml`. Push tag `v11.0` matching `versionCode = 11` / `versionName = "11.0"`.
2. **`youtubedl-android` prebuilt native binaries**:
   - `io.github.junkfood02.youtubedl-android:library:0.18.1` is open-source (GPL-3.0), **but** the Maven artifact bundles prebuilt Python/native `.so` binaries and `yt-dlp`. F-Droid's Inclusion Policy rejects prebuilt binaries that are not compiled from source during the F-Droid build.
   - Options: compile the native binaries from source via F-Droid `build:` commands, or add a separate `foss` flavor without embedded `yt-dlp`.
3. **Self-updating `yt-dlp` script & optional CDN fallback**:
   - Settings includes a toggleable weekly `yt-dlp` self-updater (`Auto-update yt-dlp weekly`) that downloads the latest upstream `yt-dlp` Python zipapp; F-Droid prefers updates to be disabled/removed in store builds (`UpstreamNonFree` / self-update policy).
   - `netlify_receiver.html` loads `hls.js` from `cdn.jsdelivr.net` as an optional HLS fallback when browsers lack native HLS playback.
4. **Committed APK binaries in `releases/`**:
   - F-Droid flags prebuilt `.apk` files checked into source control; consider moving release APKs to GitHub Releases or excluding `releases/` from the tagged F-Droid branch.

## Submission Steps

1. Resolve the remaining items above and push the tagged release (`v11.0`) to your public Git repository.
2. Fork [fdroid/fdroiddata](https://gitlab.com/fdroid/fdroiddata) on GitLab.
3. Copy `fdroid/com.aistudio.lancast.xktqvb.yml` into `metadata/com.aistudio.lancast.xktqvb.yml` in your fork.
4. Run F-Droid's linter and build verification locally:
   - `fdroid lint com.aistudio.lancast.xktqvb`
   - `fdroid build --all com.aistudio.lancast.xktqvb`
5. Open a Merge Request on `fdroid/fdroiddata` titled `New App: LanCast`.
6. Once accepted, F-Droid will pull the app title, descriptions, and changelogs from `fastlane/metadata/android/en-US/`. You can also add screenshots under `fastlane/metadata/android/en-US/images/phoneScreenshots/`.
