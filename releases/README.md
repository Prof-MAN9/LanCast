# LanCast Releases

Latest compiled build: **v7.0** (version code **7**)  
Built: **2026-12-29 14:10 UTC**  
Signing: **Debug-signed** (consistent project debug certificate for seamless sideload upgrades)

> **Note**: Releases are only compiled on request (or via the manual **Build Release APKs** button in GitHub Actions). Each new build deletes and replaces the previous version's APKs in this folder.

## Which APK should I download?

| File | Size | Best for |
| --- | ---: | --- |
| `LanCast-v7.0-arm64-v8a-debug.apk` | 24.5 MB | Modern 64-bit Android phones and tablets (recommended for most devices) |
| `LanCast-v7.0-armeabi-v7a-debug.apk` | 19.8 MB | Older 32-bit ARM (`armhf` / `armv7`) phones, Android TV boxes, and tablets |
| `LanCast-v7.0-x86_64-debug.apk` | 25.7 MB | 64-bit x86 emulators and Intel/AMD Chromebooks |
| `LanCast-v7.0-universal-debug.apk` | 54.9 MB | Universal fallback if you are unsure which CPU architecture your device uses |

## Verify download integrity

```bash
cd releases && sha256sum -c SHA256SUMS.txt
```
