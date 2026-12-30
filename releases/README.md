# LanCast Releases

Latest compiled build: **v13.0 Beta** (version code **13**)  
Channel: **Beta** *(supersedes earlier Alpha builds such as v7.0)*  
Built: **2026-12-30 22:03 UTC**  
Signing: **Debug-signed** (consistent project debug certificate for seamless sideload upgrades)

> **Note**: Each release build replaces all previous version files in `releases/` so only the active release artifacts remain in this directory.

## Highlights in v13.0 Beta

- **Rotation-aware screen mirroring:** Dynamically resizes capture dimensions when rotating between portrait and landscape or unfolding screens.
- **High-speed local playback & TV discovery:** O(1) `FileChannel` range seeking for local media files, parallel SSDP/DLNA device probing, and a 5-minute extraction cache that adapts across Wi-Fi IP changes.
- **Board Studio & theming refresh:** Material You 3 adaptive app icon styling, higher-contrast animated backgrounds, curated typography/presets, and responsive layout polish.
- **Reliability & security fixes:** Eliminates concurrent URL-extraction races, refreshes queued stream/PIN URLs across network changes, fixes audio capture restart races and combined WebRTC/MJPEG bitrate accounting, and prevents video player leaks.

## Which APK should I download?

| File | Size | Best for |
| --- | ---: | --- |
| `LanCast-v13.0-beta-arm64-v8a-debug.apk` | 25.1 MB | Modern 64-bit Android phones and tablets (recommended for most devices) |
| `LanCast-v13.0-beta-armeabi-v7a-debug.apk` | 22.2 MB | Older 32-bit ARM (`armhf` / `armv7`) phones, Android TV boxes, and tablets |
| `LanCast-v13.0-beta-x86_64-debug.apk` | 25.1 MB | 64-bit x86 emulators and Intel/AMD Chromebooks |
| `LanCast-v13.0-beta-universal-debug.apk` | 60.2 MB | Universal fallback if you are unsure which CPU architecture your device uses |

## Verify download integrity

```bash
cd releases && sha256sum -c SHA256SUMS.txt
```
