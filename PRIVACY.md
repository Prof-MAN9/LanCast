# Privacy Policy for LanCast

**Effective Date:** January 2, 2027  
**Repository:** [https://github.com/Prof-MAN9/LanCast](https://github.com/Prof-MAN9/LanCast)  
**License:** GPL-3.0-only

LanCast is designed as a local-first Android screen mirroring, media casting, board display, and presentation remote application. This policy explains what data LanCast processes, what stays on your device, and what third-party services are contacted when you choose to use optional features.

---

## 1. Summary

- **No ads, no accounts, no analytics SDKs, and no data selling.** LanCast does not require Firebase, Google, or Microsoft sign-in, and does not include advertising networks, behavioral tracking, or third-party telemetry SDKs.
- **Local by default.** Core screen mirroring, local media casting, Board Studio, and local PDF presenter control operate directly on your local Wi-Fi network without requiring an account.
- **Optional external features.** Shared presentation links, web video extraction, and cross-network WebRTC casting only activate when you choose to use them.

---

## 2. Data Processed Locally on Your Device

When you use LanCast, the following data is handled on your device and/or shared only with receivers you connect to:

- **Screen and audio capture:** During active screen mirroring, LanCast captures your screen (`MediaProjection`) and optional microphone/device audio solely to stream it live to the receiver(s) you connect. Streams are not recorded or uploaded to developer servers.
- **Selected local media and documents:** Videos, photos, audio files, and PDFs picked through Android's Photo Picker or Storage Access Framework are served temporarily from your phone's local HTTP server (`/api/local/` and `/api/slides/`). Rendered PDF slide images are stored inside the app's private cache directory and cleared when you end a presentation or clear app cache.
- **App preferences & board presets:** Resolution, frame rate, transport mode, access PIN settings, pairing code/token, recent cast URLs, manual TV addresses, and custom Board Studio presets are stored locally via Android DataStore (`lancast_prefs`).
- **Diagnostic logs:** If diagnostics are enabled, technical connection and playback logs stay in memory on your device and are only exported if you manually copy or share them.

---

## 3. Optional External & Third-Party Services

When you opt into the features below, LanCast communicates directly with the corresponding third-party services:

### A. Shared Presentation Links ("Anyone with the link")
If you paste a publicly shared Google Slides, PowerPoint/OneDrive, or PDF link into **Files → Present**:
- LanCast fetches the publicly shared link directly from your device (without signing into any Google or Microsoft account or storing OAuth tokens).
- Where available, the deck is exported or downloaded as a PDF into the app's private cache directory so you can render and control slides remotely. If direct PDF export is unavailable, the receiver loads the provider's official embed URL.

### B. Cloud Cast Signaling, STUN & TURN Relay
When using cross-network WebRTC cloud pairing:
- **PeerJS Cloud signaling (`wss://0.peerjs.com`):** Exchanges WebRTC session descriptions (SDP), ICE candidates, and pairing room codes so your sender and browser receiver can establish a peer-to-peer connection.
- **STUN / TURN servers:** LanCast uses Google's public STUN server (`stun:stun.l.google.com:19302`) and dynamically fetched **Metered** STUN/TURN credentials when STUN/TURN fallback is enabled. Your IP address may be visible to these servers (and relayed media passes through a TURN server when a direct peer-to-peer path cannot be formed).

### C. Web Video Extraction & Optional WebView Session
When you paste a video URL or choose **Find video on this page**:
- LanCast contacts the target website or media host directly from your device using its embedded **`yt-dlp`** extractor and/or HTTP client (and optionally updates `yt-dlp` weekly if enabled in Settings).
- YouTube links pasted directly in the link box use YouTube's official embedded player without running `yt-dlp`.
- If a site requires interactive sign-in or challenge completion, you may optionally use the in-app extraction WebView. Any cookies read from that WebView are used only in memory on your device to relay the requested stream and are never sent to developer servers.

### D. Browser Receivers (`/watch` and Hosted Receiver)
- **Built-in `/watch` receiver:** Served directly from your phone over your local network.
- **Netlify / static hosted receiver (`netlify-receiver/index.html`):** If you open a hosted receiver page, that static host may log standard web server requests (such as IP address and browser user agent) according to its own privacy policy.

---

## 4. Security Safeguards

- **Access PIN:** Protects local streaming, presentation, proxy, and control endpoints (`/watch`, `/ws`, `/stream.mjpg`, `/audio.pcm`, `/api/local/`, `/api/slides/`, `/api/proxy`, `/api/frame.jpg`, and WebRTC signaling). Users can toggle or regenerate the PIN inside the app.
- **Signed media links:** Relay proxy URLs and DLNA TV playback URLs use per-session cryptographic signatures so unauthenticated or tampered requests are refused.
- **Path confinement:** Local slide and media serving validates identifiers and confines file reads strictly to the app's private cache or selected media entries.
- **Backup notice:** Android Auto Backup (`android:allowBackup="true"`) is enabled on the application manifest. System backups are governed by your device's Google account backup settings.

---

## 5. Android Permissions

| Permission | Why It Is Used |
| --- | --- |
| `INTERNET` | Runs the local HTTP/WebSocket server, proxies streams you cast, fetches shared presentation links, checks optional `yt-dlp` updates, and connects to optional WebRTC signaling/relay services. |
| `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Detects your phone's local Wi-Fi IP address for pairing QR codes and `/watch` links. |
| `CHANGE_WIFI_MULTICAST_STATE` | Discovers DLNA/UPnP Smart TVs on your local Wi-Fi subnet via SSDP. |
| `WAKE_LOCK` | Keeps Wi-Fi/streaming active while you are actively broadcasting or casting. |
| `RECORD_AUDIO` *(runtime, optional)* | Captures microphone and/or device playback audio during screen mirroring if enabled. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Keeps screen mirroring active reliably with a visible ongoing notification and Stop button. |
| `POST_NOTIFICATIONS` *(runtime, optional)* | Shows the foreground broadcast status notification on Android 13+. |

LanCast does **not** request broad storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`), location permissions, contacts, or camera permissions.

---

## 6. Data Retention & Your Choices

- **Stop streaming immediately:** Use the in-app **Stop** button or the foreground notification action to shut down screen capture and the local server.
- **Clear local data:** Clear LanCast's storage/cache in Android Settings or uninstall the app to remove all local preferences, pairing data, and cached slide images.

---

## 7. Children's Privacy

LanCast is not directed toward children under 13 and does not knowingly collect personal information from children.

---

## 8. Changes to This Policy

Updates to this policy will be published in this file in the repository with a revised effective date.

---

## 9. Contact

For privacy questions or security reports regarding LanCast:

- **GitHub Issues:** [https://github.com/Prof-MAN9/LanCast/issues](https://github.com/Prof-MAN9/LanCast/issues)
