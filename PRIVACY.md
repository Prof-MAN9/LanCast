# Privacy Policy for LanCast

**Effective Date:** January 1, 2027  
**Repository:** [https://github.com/Prof-MAN9/LanCast](https://github.com/Prof-MAN9/LanCast)  
**License:** GPL-3.0-only

LanCast is designed as a local-first Android screen mirroring, media casting, board display, and presentation remote application. This policy explains what data LanCast processes, what stays on your device, and what third-party services are contacted when you choose to use optional features.

---

## 1. Summary

- **No ads, no analytics SDKs, and no data selling.** LanCast does not include advertising networks, behavioral tracking, or third-party telemetry SDKs.
- **Local by default.** Core screen mirroring, local media casting, Board Studio, and local PDF presenter control operate directly on your local Wi-Fi network without requiring an account.
- **Optional cloud features.** Account sign-in, cloud slide syncing, and cross-network WebRTC casting only activate when you choose to use them.

---

## 2. Data Processed Locally on Your Device

When you use LanCast, the following data is handled on your device and/or shared only with receivers you connect to:

- **Screen and audio capture:** During active screen mirroring, LanCast captures your screen (`MediaProjection`) and optional microphone/device audio solely to stream it live to the receiver(s) you connect. Streams are not recorded or uploaded to developer servers.
- **Selected local media and documents:** Videos, photos, audio files, and PDFs picked through Android's Photo Picker or Storage Access Framework are served temporarily from your phone's local HTTP server (`/api/local/` and `/api/slides/`). Rendered PDF slide images are stored inside the app's private cache directory and cleared when you end a local PDF presentation or clear app cache.
- **App preferences & board presets:** Resolution, frame rate, transport mode, optional access PIN, recent cast URLs, manual TV addresses, and custom Board Studio presets are stored locally via Android DataStore (`lancast_prefs`).
- **Diagnostic logs:** If diagnostics are enabled, technical connection and playback logs stay in memory on your device and are only exported if you manually copy or share them.

---

## 3. Optional Cloud & Third-Party Services

When you opt into the features below, LanCast communicates directly with the corresponding third-party services:

### A. Firebase Authentication & Cloud Firestore (Cloud Slide Bookmarks)
If you tap **Sign in with Google** inside **Cloud Slide Sync**:
- LanCast uses **Google Credential Manager** and **Firebase Authentication** to identify your account (`uid`, display name, and email address).
- **Cloud Firestore** stores your per-user sync profile (`displayName`, `email`, optional OneDrive account reference/toggle) and the presentation bookmarks you add (`title`, `provider`, `url`, `embedUrl`, `notes`, `fileName`, and timestamps) under `/users/{uid}`.
- Access is restricted to your signed-in account by Firestore Security Rules. OAuth tokens for OneDrive or Google Slides are **never** stored in Firestore.

### B. Microsoft OneDrive & PowerPoint (Microsoft Graph API)
If you connect OneDrive via OAuth 2.0 (PKCE) (`lancast://oauth/onedrive`):
- Requested scopes: `offline_access`, `Files.Read`, `User.Read`.
- LanCast reads your Microsoft profile (`displayName`, email/UPN), searches your OneDrive for PowerPoint and PDF files (`.pptx`, `.ppt`, `.pdf`), and downloads selected decks (using Microsoft Graph PDF conversion or thumbnail fallback) strictly so you can render and control slides remotely.
- LanCast does **not** upload, modify, or delete your OneDrive files.
- Microsoft OAuth access and refresh tokens are encrypted locally using **Android Keystore (AES-256-GCM)** and removed immediately when you tap **Unlink**.

### C. Google Slides & Google Drive API
If you connect Google Slides via OAuth 2.0 (PKCE) (`lancast://oauth/google`):
- Requested scopes: `openid`, `email`, `profile`, `drive.readonly`, `presentations.readonly`.
- LanCast reads your Google account name/email, lists your Google Slides presentations, reads slide metadata and speaker notes, and downloads slide preview images into the app's private cache directory for remote presenting.
- LanCast does **not** edit, create, or delete your Google Drive files or presentations.
- Google OAuth tokens are encrypted locally using **Android Keystore (AES-256-GCM)** and removed immediately when you tap **Unlink**.

### D. Cloud Cast Signaling, STUN & TURN Relay
When using WebRTC or cross-network cloud pairing:
- **PeerJS Cloud signaling (`wss://0.peerjs.com`):** Exchanges WebRTC session descriptions (SDP), ICE candidates, and pairing room codes so your sender and browser receiver can establish a peer-to-peer connection.
- **STUN / TURN servers:** LanCast uses Google's public STUN server (`stun:stun.l.google.com:19302`) and dynamically fetched **Metered** STUN/TURN credentials when STUN/TURN fallback is enabled. Your IP address may be visible to these servers (and relayed media passes through a TURN server when a direct peer-to-peer path cannot be formed).

### E. Web Video Extraction & Optional WebView Session
When you paste a video URL in **Castor**:
- LanCast contacts the target website or media host directly from your device using its embedded **`yt-dlp`** extractor and/or HTTP client (and optionally updates `yt-dlp` weekly if enabled in Settings).
- If a site requires interactive sign-in or challenge completion, you may optionally use the in-app extraction WebView. Any cookies read from that WebView are used only in memory on your device to relay the requested stream and are never sent to developer servers.

### F. Browser Receivers (`/watch` and Hosted Receiver)
- **Built-in `/watch` receiver:** Served directly from your phone over your local network.
- **Netlify / static hosted receiver (`netlify-receiver/index.html`):** If you open a hosted receiver page, that static host may log standard web server requests (such as IP address and browser user agent) according to its own privacy policy.

---

## 4. Security Safeguards

- **OAuth 2.0 with PKCE (S256):** OneDrive and Google Slides sign-in use Authorization Code flow with PKCE and cryptographic `state` validation.
- **Encrypted local token storage:** Cloud slide OAuth tokens are stored only on-device, encrypted with Android Keystore AES-256-GCM, and are never logged or transmitted to receivers or Firestore.
- **Access controls:** Optional access PIN protection gates local streaming endpoints (`/api/local/`, `/api/slides/`, `/api/proxy`, `/stream.mjpg`, `/ws`). Local slide serving strictly validates filenames and confines file reads to the app's cache directory.
- **Backup notice:** Android Auto Backup (`android:allowBackup="true"`) is enabled on the application manifest. System backups are governed by your device's Google account backup settings; Keystore-bound encryption keys do not decrypt outside the original device keystore.

---

## 5. Android Permissions

| Permission | Why It Is Used |
| --- | --- |
| `INTERNET` | Runs the local HTTP/WebSocket server, proxies streams you cast, checks optional `yt-dlp` updates, and connects to optional cloud services (Firebase, OneDrive, Google Slides, WebRTC signaling). |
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
- **Disconnect OneDrive or Google Slides:** Tap **Unlink** in the **Files** tab to wipe locally encrypted OAuth tokens and clear the synced deck list from the app. You can also revoke LanCast's access anytime from your [Microsoft account permissions](https://account.live.com/consent/Manage) or [Google Account security settings](https://myaccount.google.com/permissions).
- **Delete Firebase Slide Sync data:** Sign out from **Cloud Slide Sync** or delete individual synced decks inside the app. To request deletion of your Cloud Firestore sync profile/account data, uninstalling removes local data; for remote deletion requests, open an issue in the repository below or contact the project maintainer.
- **Clear local data:** Clear LanCast's storage/cache in Android Settings or uninstall the app to remove all local preferences, cached slide images, and encrypted tokens.

---

## 7. Children's Privacy

LanCast is not directed toward children under 13 and does not knowingly collect personal information from children.

---

## 8. Changes to This Policy

Updates to this policy will be published in this file in the repository with a revised effective date.

---

## 9. Contact

For privacy questions, security reports, or data deletion requests regarding LanCast:

- **GitHub Issues:** [https://github.com/Prof-MAN9/LanCast/issues](https://github.com/Prof-MAN9/LanCast/issues)
