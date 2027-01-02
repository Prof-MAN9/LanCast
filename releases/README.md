# LanCast Releases

Prebuilt APK binaries are published on the [**GitHub Releases**](https://github.com/Prof-MAN9/LanCast/releases/latest) page instead of being committed to this repository.

## Available builds

Each release provides split builds plus `SHA256SUMS.txt`:

- `arm64-v8a` — Modern 64-bit Android phones and tablets (recommended for most devices)
- `armeabi-v7a` — Older 32-bit ARM phones and Android TV boxes
- `x86_64` — 64-bit x86 emulators and Intel/AMD Chromebooks
- `universal` — Universal fallback if you are unsure which architecture your device uses

## Verify download integrity

```bash
sha256sum -c SHA256SUMS.txt
```
