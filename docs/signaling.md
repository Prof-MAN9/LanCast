# Self-Hosting a PeerJS Signaling Server

By default, LanCast uses the public PeerJS Cloud broker (`0.peerjs.com`). If you want better uptime, lower latency, or full control over signaling, you can self-host your own standard Node.js **PeerJS Server** (`peer`).

> **Important:** A Cloudflare Worker is **not** a drop-in PeerJS server. PeerJS clients expect a stateful WebSocket broker that implements the PeerJS signaling protocol (`OPEN`, `OFFER`, `ANSWER`, `CANDIDATE`, `LEAVE`, `EXPIRE`, `HEARTBEAT`) and holds active peer sockets in memory. Host it on a persistent Node.js host or container (for example: Fly.io, Railway, Render, DigitalOcean, or your own VPS behind Caddy/Nginx with TLS).

## 1. Run PeerJS Server (Node.js)

Using npm directly:

```bash
npm install -g peer
peerjs --port 9000 --key peerjs --path /
```

Or inside a minimal `package.json`:

```json
{
  "name": "lancast-signaling",
  "private": true,
  "scripts": {
    "start": "peerjs --port ${PORT:-9000} --key ${PEER_KEY:-peerjs} --path ${PEER_PATH:-/}"
  },
  "dependencies": {
    "peer": "^1.0.2"
  }
}
```

Or with Docker:

```bash
docker run -d --name peerjs -p 9000:9000 peerjs/peerjs-server \
  --port 9000 --key peerjs --path /
```

Put a reverse proxy (Caddy, Nginx, or your platform's TLS terminator) in front of port `9000` so clients connect over `wss://` on port `443`. Web browsers will block insecure `ws://` connections from HTTPS pages.

## 2. Verify the server is running

Open `https://signal.example.com/` in a browser (with your actual domain). You should see the JSON status response from PeerJS Server (name, description, website). The WebSocket signaling endpoint will be:

```
wss://signal.example.com/peerjs?key=peerjs&id=<PEER_ID>&token=<TOKEN>
```

## 3. Update the two configuration places

Both the Android app and the hosted web receiver keep all PeerJS server settings in a **single** place:

### A. Android App
File: `app/src/main/java/com/example/webrtc/PeerJsSignalingClient.kt`

Edit `PeerJsServerConfig` defaults:

```kotlin
data class PeerJsServerConfig(
    val host: String = "signal.example.com",
    val port: Int = 443,
    val path: String = "/",
    val key: String = "peerjs",
    val secure: Boolean = true,
    val peerPrefix: String = "profman9cast-",
)
```

### B. Hosted Web Receiver
File: `netlify-receiver/index.html` (and copy to `app/src/main/assets/netlify_receiver.html`)

Edit `PEERJS_CONFIG`:

```js
const PEERJS_CONFIG = {
  host: 'signal.example.com',
  port: 443,
  path: '/',
  key: 'peerjs',
  secure: true,
  peerPrefix: 'profman9cast-',
};
```

Keep `host`, `port`, `path`, `key`, `secure`, and `peerPrefix` identical in both files.

## 4. Optional: Swapping the TURN relay endpoint

This guide only covers PeerJS signaling. When you move TURN credential fetching to your own endpoint/worker later, there is also one named helper on each side:

- **Android:** `TurnCredentialProvider.buildRequestUrl()` in `app/src/main/java/com/example/webrtc/TurnCredentialProvider.kt`
- **Web Receiver:** `_buildIceEndpoint()` in `netlify-receiver/index.html`
