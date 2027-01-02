<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/lancast-logo-dark.svg">
  <img src="docs/img/lancast-logo-light.svg" alt="LanCast" width="310">
</picture>

<h3>Your screen, your media, your boards — over local Wi-Fi.</h3>

<p><b>Screen mirroring, URL &amp; file casting, DLNA TV control, and live TV boards in one Android app.</b></p>

<p>No cloud accounts, no trackers, no Google Play Services. Stop sharing and the local server shuts right down.</p>

<p>
<a href="https://github.com/Prof-MAN9/LanCast/releases/latest"><img src="https://img.shields.io/badge/version-v14.0-01E1A4?style=flat-square&labelColor=043730" alt="Latest release"></a>
<img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024–37)-043730?style=flat-square" alt="Android 7.0+">
<img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-019D75?style=flat-square&labelColor=043730" alt="Kotlin & Jetpack Compose">
<a href="LICENSE"><img src="https://img.shields.io/badge/GPL--3.0-only-01E1A4?style=flat-square&labelColor=043730" alt="GPL-3.0-only"></a>
<a href="fdroid/README.md"><img src="https://img.shields.io/badge/F--Droid-ready%20metadata-043730?style=flat-square" alt="F-Droid metadata"></a>
</p>

<h3><a href="https://github.com/Prof-MAN9/LanCast/releases/latest">⬇ Download APK</a> &nbsp;·&nbsp; <a href="#build-it-yourself">🛠 Build from source</a></h3>

<p>📡 Open <code>http://&lt;your-phone-ip&gt;:8080/watch</code> on any browser — or pair in seconds with a 6-digit code.</p>

<br>


</div>

## Why LanCast

### 🖥️ Screen mirroring, right in a browser

Share your Android screen and audio with any laptop, tablet, or TV that has a browser — no receiver app to install. LanCast hosts its own lightweight HTTP &amp; WebSocket server directly on your phone.

<img src="docs/img/screen-mirror.jpg" alt="Real-time Android screen mirroring over local Wi-Fi to a laptop browser" width="100%">

- **Three transport modes:** `MJPEG (Default)` for maximum compatibility, `WebRTC + Fallback` for ultra-low latency with automatic fallback, and `WebRTC Only` for peer-to-peer tuning.
- **Built-in resilience:** Live viewer tracking, configurable resolution &amp; FPS, Fit / Crop / Fill scaling, Picture-in-Picture, snapshots, and wake lock support.
- **Simple 6-digit pairing:** Join over local Wi-Fi or optional cross-network PeerJS + STUN/TURN cloud pairing using a persistent 6-digit code with device approval and access PIN protection.

### 🎬 Cast links, webpages, and local files

Paste a direct video URL, a webpage, or a YouTube/social link — or pick videos, photos, and audio straight from your phone. LanCast resolves playable streams locally and pushes them to your browser receiver or compatible DLNA TV.


- **Smart link casting:** YouTube links open in YouTube's official embedded player without running `yt-dlp`; direct video/audio/image streams play directly; frameable web pages open in an iframe; and blocked pages explain clearly with a one-tap Screen Mirroring option.
- **Optional web video extraction:** Keep **Find video on this page** handy using the embedded `yt-dlp` engine — with an automatic weekly update check (toggleable in **Settings → About LanCast**, plus a manual **Update yt-dlp Now** button).
- **Verified playback before casting:** Probes top candidate formats with a lightweight HTTP `Range` request (`bytes=0-15` / HLS check) and keeps cascading if an upstream URL rejects playback.
- **Hardened HTTP/1.1 relay proxy:** Routes signed stream URLs through `/api/proxy` with per-candidate `Referer` / `User-Agent` headers, automatic retry on expired or rate-limited responses, and clear mixed-content guidance if a hosted HTTPS receiver tries to reach your LAN.
- **Shared presentation links &amp; local PDFs:** Paste any publicly shared ("Anyone with the link") Google Slides, PowerPoint/OneDrive, or PDF link — or pick a local PDF — with zero account sign-in required.
- **DLNA / UPnP discovery:** Finds smart TVs and media renderers on your subnet over SSDP and controls playback with SOAP `AVTransport`.

### ⏱️ Board Studio

Turn any TV, monitor, or browser tab into a crisp 60 fps message board, presentation timer, or event display. Instead of streaming heavy video frames from your phone, LanCast syncs a compact JSON state over WebSocket — the receiver renders everything natively at full resolution.


- **Aspect-ratio safe canvas:** Design in `16:9`, `21:9`, or `4:3` with snap-to-center guides, TV safe margins, and live Draft vs. Live preview.
- **Timers &amp; widgets:** Countdown to a duration or specific clock time, stopwatch, live clock, badges, footers, QR codes, and custom text layers.
- **Themes &amp; motion:** Six curated themes (*Emerald*, *Midnight*, *Sunset*, *Rose*, *Amber*, and *Paper*) paired with seven animations (*Static*, *Fade*, *Slide*, *Zoom*, *Pulse*, *Type*, and *Marquee*).
- **Presets &amp; zero cloud dependency:** Save your favorite boards locally and push updates instantaneously with zero external APIs or fonts required.

### And more

<table>
<tr>
<td width="50%" valign="top"><b>🌐 Local &amp; self-hosted receiver</b><br>Use the phone's built-in <code>/watch</code> page directly on your LAN, or drop the single-file <code>netlify-receiver/index.html</code> onto any static host for a clean WebSocket-only join screen with a 6-digit code.</td>
<td width="50%" valign="top"><b>🩺 Actionable diagnostic logs</b><br>Capture exact extraction attempts, HTTP probe codes, proxy status lines, and receiver playback errors right inside the app — copy or export in one tap when troubleshooting tricky streams or routers.</td>
</tr>
<tr>
<td width="50%" valign="top"><b>🔐 Controls &amp; privacy first</b><br>Random 6-digit access PIN enabled by default (toggleable in Settings), active viewer list, wake lock, foreground notification stop button, and a distraction-free auto-hiding UI while casting.</td>
<td width="50%" valign="top"><b>📦 Lean &amp; FOSS-friendly</b><br>No Google Play Services, no Firebase, no ads, no analytics, and Play dependency metadata stripped from both APKs and bundles. Restricted strictly to AndroidX + Maven Central.</td>
</tr>
</table>

## How it works

<img src="docs/img/architecture.svg" alt="LanCast local network architecture diagram" width="100%">

LanCast runs an embedded HTTP + WebSocket server (`LanStreamServer`, default port `8080`) on your device alongside an optional WebRTC host engine (`WebRtcHostEngine`). Every feature shares the same local endpoints:

| Endpoint | Protocol | Purpose |
| --- | --- | --- |
| `/watch` | HTTP | Serves the built-in zero-dependency browser receiver UI |
| `/ws` | WebSocket | Live state sync, 6-digit pairing, viewer heartbeats, and Board Studio JSON |
| `/stream.mjpg` | HTTP | Multipart MJPEG screen mirroring stream (`MJPEG_LEGACY` / fallback) |
| `/audio.pcm` | HTTP | Live captured audio stream for compatible receivers |
| `/api/frame.jpg` | HTTP | Latest captured frame snapshot |
| `/api/webrtc/offer`, `/api/webrtc/ice` | HTTP | Local WebRTC SDP signaling and ICE candidate exchange |
| `/api/proxy` | HTTP/1.1 | Header-aware streaming proxy for remote URLs &amp; range requests |
| `/api/local/:id` | HTTP | Serves user-selected local videos, photos, and audio |
| `/api/pair`, `/api/verify-pin` | HTTP | 6-digit pairing code and optional PIN verification |
| `/api/status`, `/api/metrics`, `/api/events` | HTTP | Health, bitrate telemetry, and diagnostic event feeds |

> **Tip for HTTPS receivers:** Modern browsers block `http://<phone-ip>:8080/api/proxy` from an `https://` page (Mixed Content). When casting proxied YouTube or remote streams, open the phone's local `http://<phone-ip>:8080/watch` address directly on your receiver device.

## Install

1. Download the APK matching your device from [**GitHub Releases**](https://github.com/Prof-MAN9/LanCast/releases/latest) (split builds are available for `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal`).
   - **Most modern phones &amp; tablets:** `arm64-v8a` (~25 MB)
   - **Older 32-bit ARM phones / TV boxes:** `armeabi-v7a` (~22 MB)
   - **x86_64 emulators / Chromebooks:** `x86_64` (~25 MB)
2. Verify the checksum if you like:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. Install the APK on Android 7.0+ (API 24+). Connect your phone and receiver device to the same Wi-Fi network, tap **Start**, and open the address shown on screen.

> **Note:** Prebuilt APKs are published as GitHub Release assets via the manual GitHub Actions workflow instead of being committed to git. See [`fdroid/README.md`](fdroid/README.md) for F-Droid metadata and submission notes.

## Permissions &amp; Privacy

LanCast has **no backend server, no account system, and no analytics**. External network traffic only occurs when you cast a remote URL or enable weekly `yt-dlp` updates.

| Permission | Why it's needed |
| --- | --- |
| `INTERNET` | Hosts the local LAN server, proxies remote media you paste, and checks for optional `yt-dlp` updates |
| `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Detects your device's local Wi-Fi IP address to display the receiver URL |
| `CHANGE_WIFI_MULTICAST_STATE` | Discovers DLNA / UPnP smart TVs on the local subnet via SSDP |
| `WAKE_LOCK` | Keeps Wi-Fi and CPU awake while mirroring or casting |
| `RECORD_AUDIO` | Optional microphone / audio capture during screen mirroring (runtime permission) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Keeps screen capture alive in the background with a persistent **Stop** notification |
| `POST_NOTIFICATIONS` | Shows the live mirroring status notification on Android 13+ (runtime permission) |

**External connections (only when triggered by you):**

- **URL casting:** Fetches the link you paste (and upstream media segments) directly from your phone.
- **Shared presentation links:** Fetches publicly shared Google Slides, PowerPoint/OneDrive, or PDF links directly from your phone with no account sign-in.
- **Cross-network WebRTC pairing (optional):** Uses PeerJS signaling (`wss://0.peerjs.com`), Google STUN, and Metered STUN/TURN relays when enabled.
- **Weekly `yt-dlp` updater:** Checks upstream releases on startup once every 7 days — can be turned off anytime in **Settings → About LanCast**.
- **Optional hosted receiver (`netlify-receiver/index.html`):** Loads `hls.js` from `cdn.jsdelivr.net` only if a browser lacks native HLS support.

## Project layout

```text
app/src/main/java/com/example/
├── castor/       # YtDlpExtractor, VideoExtractor, DlnaDiscoveryManager (SSDP/SOAP)
├── data/         # DataStore preferences (settings, pairing, presets, updater state)
├── model/        # Board Studio JSON codec, stream candidates, telemetry models
├── server/       # Embedded HTTP/WS server, proxy, auth, local media store, receiver HTML
├── service/      # ScreenCaptureService (MediaProjection foreground service)
├── slides/       # Shared presentation link loader, local PDF renderer, slide models
├── ui/           # Jetpack Compose Material 3 screens, themes, and Board Studio editor
├── util/         # DiagnosticLogger, LAN IP discovery, shared link helpers
├── viewmodel/    # LanCastViewModel, CloudSlidesViewModel (state orchestration)
└── webrtc/       # WebRtcHostEngine, PeerJS signaling, TURN credentials
netlify-receiver/ # Standalone single-file hosted receiver page
fastlane/         # F-Droid / Fastlane store metadata & changelogs
fdroid/           # F-Droid recipe and submission checklist
scripts/          # Manual split-APK release build script
```

## Build it yourself

You need **JDK 21** (or Android Studio with the bundled JDK) and the **Android SDK** (`compileSdk 37`, `minSdk 24`). No API keys, `google-services.json`, or proprietary SDKs are required.

```bash
git clone https://github.com/Prof-MAN9/LanCast.git
cd LanCast

# Run unit tests (Robolectric / JUnit)
./gradlew :app:testDebugUnitTest

# Build a standard debug APK
./gradlew :app:assembleDebug

# Build compact ABI-split APKs (~22–25 MB per arch) with R8 shrinking
./gradlew :app:assembleDebug -PenableAbiSplits=true -PminifyDebug=true
```

To use the helper release script locally (writes split APKs + `SHA256SUMS.txt` into `releases/` for uploading to a GitHub Release):

```bash
bash scripts/build_releases.sh
```


## Tech stack

- **UI:** Kotlin, Jetpack Compose, Material Design 3
- **State & Storage:** Lifecycle ViewModel, Coroutines &amp; Flow, DataStore Preferences
- **Networking &amp; Casting:** OkHttp (HTTP/1.1 streaming proxy &amp; Range probing), Stream WebRTC, custom SSDP/UPnP DLNA stack
- **Utilities:** ZXing (QR pairing codes), `youtubedl-android` / `yt-dlp` (on-device URL extraction)
- **Testing:** JUnit 4, Robolectric, Kotlinx Coroutines Test

## Contributing

Bug reports, router/TV compatibility notes, and pull requests are welcome! When reporting a casting or URL-extraction issue, please include a copy of the **Diagnostic Log** from inside the app — it records exact HTTP probe codes, proxy responses, and receiver errors while running locally on your device.

## License

LanCast is free and open-source software licensed under the [GNU GPL v3.0](LICENSE) (`GPL-3.0-only`). You may use, study, modify, and redistribute it under the same license.

For F-Droid packaging details and open-source build notes (including how `youtubedl-android` and optional self-updates are handled), see [`fdroid/README.md`](fdroid/README.md).
