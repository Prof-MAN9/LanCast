# Submitting LanCast to F-Droid

This project cannot be submitted to F-Droid automatically from AI Studio because F-Droid submissions require a signed-in GitLab account and a Merge Request against `fdroid/fdroiddata`. The metadata templates in this folder and `fastlane/metadata/android/en-US/` are ready for you to finalize.

## Current Blockers to Resolve Before Submission

1. **Open-source license & public repository**:
   - Add a `LICENSE` file (e.g., GPL-3.0-only, Apache-2.0, or MIT) to the repository root.
   - Replace `License: Unknown` and all `YOUR_USERNAME/YOUR_REPO` URLs in `fdroid/com.aistudio.lancast.xktqvb.yml` with your real GitHub repository URL and tag (e.g., `v8.0`).
2. **`com.google.gms.google-services` Gradle plugin**:
   - `app/build.gradle.kts` currently applies the `google-services` plugin (`MissingGoogleServicesStrategy.WARN`). Even without Firebase dependencies enabled, F-Droid reviewers generally flag the proprietary Google Services plugin and ask to remove it (or gate it behind a FOSS flavor).
3. **`youtubedl-android` prebuilt binaries**:
   - `io.github.junkfood02.youtubedl-android:library:0.18.1` bundles prebuilt Python/native `.so` archives and `yt-dlp`. F-Droid's Inclusion Policy rejects prebuilt binaries that are not compiled from source during the F-Droid build.
   - Options: either replace it with a FOSS build step from source (or a F-Droid-approved recipe), or offer a separate FOSS flavor without embedded `yt-dlp`.
4. **Release signing & `dependenciesInfo`**:
   - Ensure `dependenciesInfo { includeInApk = false }` stays set in `app/build.gradle.kts` (already configured) so APK builds do not embed Google Play dependency metadata.
   - Tag the exact commit for `versionCode = 8` / `versionName = "8.0"`.

## Submission Steps

1. Resolve the blockers above and push the tagged release (e.g., `v8.0`) to your public Git repository.
2. Fork [fdroid/fdroiddata](https://gitlab.com/fdroid/fdroiddata) on GitLab.
3. Copy `fdroid/com.aistudio.lancast.xktqvb.yml` into `metadata/com.aistudio.lancast.xktqvb.yml` in your fork.
4. Run F-Droid's linter/build tools locally if available:
   - `fdroid lint com.aistudio.lancast.xktqvb`
   - `fdroid build --all com.aistudio.lancast.xktqvb`
5. Open a Merge Request on `fdroid/fdroiddata` titled `New App: LanCast`.
6. Once accepted, F-Droid will pull the app title, descriptions, and changelog from `fastlane/metadata/android/en-US/`. You can also add screenshots under `fastlane/metadata/android/en-US/images/phoneScreenshots/`.
