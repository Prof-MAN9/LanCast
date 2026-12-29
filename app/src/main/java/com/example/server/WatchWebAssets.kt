package com.example.server

/**
 * Minimal embedded HTML/CSS/JS assets served directly by LanStreamServer over LAN Wi-Fi.
 * Zero external CDN dependencies — runs 100% locally offline.
 *
 * Updates:
 * - Real WebRTC receiver (signaled over /ws) replacing laggy raw JPEG-over-WS video
 * - PC-Only graphics offload (Smart TVs and phones ALWAYS use lightweight native playback)
 * - Rock-solid stereo audio with /audio.pcm HTTP fallback & AudioContext auto-recovery
 * - Host Sync Code displayed on home page for Netlify fallback pairing
 */
object WatchWebAssets {

    const val FAVICON_SVG =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><g transform="translate(50 50) scale(1.22) translate(-50 -50)"><rect x="16.6" y="23.2" width="66.8" height="53.5" rx="11.3" fill="none" stroke="#01E1A4" stroke-width="6.6"/><circle cx="65" cy="41" r="6.6" fill="#01E1A4"/><path d="M16.4 49.9A26.8 26.8 0 0 1 43.2 76.7M16.4 63.2A13.5 13.5 0 0 1 29.9 76.7" fill="none" stroke="#019D75" stroke-width="6.4" stroke-linecap="round"/></g></svg>"""

    private const val LOGO_IMG_TAG = """<img src="/favicon.svg" alt="LanCast" style="width:100%;height:100%;display:block"/>"""

    fun buildStudioHomeHtml(
        localIp: String,
        port: Int,
        syncCode: String,
        pinRequired: Boolean,
    ): String = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>LanCast</title>
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <link rel="apple-touch-icon" href="/favicon.svg" />
  <meta name="theme-color" content="#043730" />
  <style>
    :root {
      --bg: #051612;
      --surface: rgba(7, 41, 33, 0.92);
      --surface2: rgba(4, 27, 22, 0.92);
      --border: rgba(1, 225, 164, 0.28);
      --accent: #01E1A4;
      --accent2: #019D75;
      --text: #ECFFF9;
      --muted: #7DC8B4;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: radial-gradient(circle at 20% 15%, #08493B 0%, #051612 58%, #030D0B 100%);
      color: var(--text);
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 20px;
    }
    .card {
      width: 100%;
      max-width: 460px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 26px;
      padding: 28px;
      box-shadow: 0 24px 64px rgba(0, 0, 0, 0.55), 0 0 0 1px rgba(1, 225, 164, 0.08);
    }
    .top {
      display: flex;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 14px;
      gap: 10px;
    }
    .brand { display: flex; align-items: center; gap: 12px; }
    .brand-mark { width: 42px; height: 42px; flex-shrink: 0; }
    h1 { font-size: 25px; letter-spacing: -0.025em; }
    h1 span { color: var(--accent); }
    .badge {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 6px 12px;
      border-radius: 999px;
      font-size: 11px;
      font-weight: 800;
      letter-spacing: 0.08em;
      background: var(--surface2);
      border: 1px solid rgba(1, 225, 164, 0.2);
      color: var(--muted);
    }
    .badge.live { background: rgba(255, 45, 85, 0.2); border-color: rgba(255, 45, 85, 0.55); color: #FFD0DA; }
    .badge.casting { background: rgba(56, 189, 248, 0.2); border-color: rgba(56, 189, 248, 0.55); color: #CFF0FF; }
    .dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
    p { color: var(--muted); font-size: 14px; line-height: 1.5; margin-bottom: 18px; }
    .meta {
      background: var(--surface2);
      border: 1px solid rgba(1, 225, 164, 0.14);
      border-radius: 16px;
      padding: 13px 16px;
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 10px;
      font-size: 13px;
    }
    .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
    .accent { color: var(--accent); font-weight: 700; }
    .btn {
      display: block;
      width: 100%;
      text-align: center;
      padding: 14px;
      margin-top: 16px;
      border-radius: 999px;
      background: linear-gradient(135deg, #01E1A4 0%, #00C490 100%);
      color: #02261E;
      text-decoration: none;
      font-weight: 800;
      font-size: 15px;
      box-shadow: 0 10px 26px rgba(1, 225, 164, 0.28);
    }
    .btn:hover { filter: brightness(1.06); }
  </style>
</head>
<body>
  <div class="card">
    <div class="top">
      <div class="brand">
        <div class="brand-mark">$LOGO_IMG_TAG</div>
        <h1>Lan<span>Cast</span></h1>
      </div>
      <span id="statusBadge" class="badge"><span class="dot"></span><span id="statusText">IDLE</span></span>
    </div>
    <p>Low-latency MJPEG &amp; optional WebRTC mirroring, local files, photos, audio, PDF &amp; message board receiver. 100% offline on Wi-Fi.</p>
    <div class="meta">
      <span style="color:var(--muted)">Local Address</span>
      <span class="mono">$localIp:$port</span>
    </div>
    <div class="meta">
      <span style="color:var(--muted)">Pairing Code</span>
      <span id="syncCode" class="mono accent">$syncCode</span>
    </div>
    <div class="meta">
      <span style="color:var(--muted)">Security</span>
      <span class="accent">${if (pinRequired) "PIN Protected" else "Open on LAN"}</span>
    </div>
    <a class="btn" href="/watch">Open Receiver (/watch)</a>
  </div>
  <script>
    async function poll() {
      try {
        const res = await fetch('/api/status', { cache: 'no-store' });
        const d = await res.json();
        document.getElementById('statusText').textContent = d.status || 'IDLE';
        if (d.syncCode) document.getElementById('syncCode').textContent = d.syncCode;
        const badge = document.getElementById('statusBadge');
        badge.className = 'badge ' + (d.status === 'LIVE' ? 'live' : d.status === 'CASTING' ? 'casting' : '');
      } catch (e) {}
    }
    poll();
    setInterval(poll, 2500);
  </script>
</body>
</html>
    """.trimIndent()

    fun buildWatchReceiverHtml(pinRequired: Boolean): String = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>LanCast Receiver</title>
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <link rel="apple-touch-icon" href="/favicon.svg" />
  <meta name="theme-color" content="#043730" />
  <style>
    :root {
      --bg: #051612;
      --surface: rgba(7, 41, 33, 0.92);
      --border: rgba(1, 225, 164, 0.28);
      --accent: #01E1A4;
      --accent2: #019D75;
      --blue: #38BDF8;
      --red: #FF2D55;
      --text: #ECFFF9;
      --muted: #7DC8B4;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    html, body {
      width: 100%; height: 100%;
      background: var(--bg);
      color: var(--text);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      overflow: hidden;
      user-select: none;
    }
    #stage {
      position: relative;
      width: 100vw;
      height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      background: radial-gradient(circle at 50% 42%, #073D31 0%, #051612 58%, #020806 100%);
    }
    #stage.has-media { background: #000; }
    #rtcVideo, #screenFeed, #offloadCanvas, #castVideo {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      object-fit: contain;
      background: #000;
      display: none;
    }
    #offloadCanvas {
      filter: contrast(1.03) saturate(1.02);
    }
    #castImage {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      object-fit: contain;
      background: #000;
      display: none;
      transition: opacity 0.25s ease;
    }
    #castAudioPanel {
      position: relative;
      z-index: 12;
      display: none;
      flex-direction: column;
      align-items: center;
      gap: 18px;
      width: min(90vw, 440px);
      padding: 32px 26px;
      border-radius: 26px;
      background: var(--surface);
      border: 1px solid var(--border);
      box-shadow: 0 24px 60px rgba(0, 0, 0, 0.55);
      text-align: center;
      user-select: text;
    }
    .audio-disc {
      width: 78px;
      height: 78px;
      border-radius: 22px;
      background: #043730;
      border: 1.5px solid rgba(1, 225, 164, 0.65);
      box-shadow: 0 10px 30px rgba(1, 225, 164, 0.22);
      display: flex;
      align-items: center;
      justify-content: center;
    }
    .audio-eq {
      display: flex;
      align-items: flex-end;
      gap: 5px;
      height: 24px;
    }
    .audio-eq span {
      width: 5px;
      height: 8px;
      border-radius: 99px;
      background: var(--accent);
      opacity: 0.45;
    }
    #castAudioPanel.playing .audio-eq span {
      opacity: 1;
      animation: eqPulse 0.9s ease-in-out infinite;
    }
    #castAudioPanel.playing .audio-eq span:nth-child(2) { animation-delay: 0.15s; }
    #castAudioPanel.playing .audio-eq span:nth-child(3) { animation-delay: 0.3s; }
    #castAudioPanel.playing .audio-eq span:nth-child(4) { animation-delay: 0.45s; }
    @keyframes eqPulse {
      0%, 100% { height: 7px; }
      50% { height: 24px; }
    }
    #castAudioTitle {
      font-size: 18px;
      font-weight: 700;
      line-height: 1.3;
      max-width: 100%;
      overflow-wrap: anywhere;
    }
    #castAudio {
      width: 100%;
      outline: none;
    }
    #castTextBoard {
      position: absolute;
      inset: 0;
      z-index: 11;
      display: none;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      text-align: center;
      padding: 72px 8vw 64px;
      background: radial-gradient(circle at top, #074237 0%, #031410 75%);
      overflow: hidden;
      user-select: text;
      --b-accent: #01E1A4;
      --b-text: #ECFFF9;
      --b-muted: #84D5BF;
    }
    #castTextBoard.align-left { align-items: flex-start; text-align: left; }
    #boardCornerClock {
      position: absolute; top: 22px; right: 28px;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: clamp(16px, 2vw, 26px); font-weight: 700;
      color: var(--b-muted); display: none; opacity: 0.9;
    }
    #boardBadge {
      display: none; padding: 6px 16px; border-radius: 999px;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: clamp(11px, 1.3vw, 15px); font-weight: 800; letter-spacing: 0.14em;
      text-transform: uppercase; color: var(--b-accent);
      background: rgba(255,255,255,0.08); border: 1.5px solid var(--b-accent);
      margin-bottom: 18px;
    }
    #boardTimer {
      display: none; font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 900; letter-spacing: 0.04em; color: var(--b-accent);
      font-size: clamp(46px, 9.5vw, 128px); line-height: 1.05;
      margin-bottom: 6px; font-variant-numeric: tabular-nums;
      text-shadow: 0 8px 32px rgba(0,0,0,0.35);
      transition: color 0.3s ease;
    }
    #boardTimerSub {
      display: none; font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: clamp(12px, 1.5vw, 18px); font-weight: 700; letter-spacing: 0.12em;
      text-transform: uppercase; color: var(--b-muted); margin-bottom: 14px; opacity: 0.9;
    }
    #boardProgressWrap {
      display: none; position: fixed; left: 0; right: 0; bottom: 0; height: 8px;
      background: rgba(255,255,255,0.12); z-index: 12;
    }
    #boardProgressBar {
      height: 100%; width: 100%; background: var(--b-accent);
      transition: width 0.45s linear, background-color 0.3s ease;
    }
    #boardTimer.warn { color: #FACC15 !important; }
    #boardTimer.urgent { color: #FF3B30 !important; animation: bPulse 1s ease-in-out infinite; }
    #castBoardTitle {
      color: var(--b-text);
      font-size: clamp(28px, 5vw, 68px);
      font-weight: 900;
      letter-spacing: -0.025em;
      line-height: 1.1;
      margin-bottom: 16px;
      max-width: 1120px;
    }
    #castBoardBody {
      color: var(--b-muted);
      font-size: clamp(18px, 2.8vw, 38px);
      font-weight: 600;
      line-height: 1.38;
      white-space: pre-wrap;
      overflow-wrap: anywhere;
      max-width: 1020px;
    }
    #boardFooter {
      display: none; margin-top: 24px;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: clamp(12px, 1.4vw, 18px); color: var(--b-muted); opacity: 0.85;
    }
    #castTextBoard.sz-compact #castBoardTitle { font-size: clamp(22px, 3.2vw, 44px); }
    #castTextBoard.sz-compact #castBoardBody { font-size: clamp(15px, 1.9vw, 24px); }
    #castTextBoard.sz-large #castBoardTitle { font-size: clamp(34px, 6.2vw, 84px); }
    #castTextBoard.sz-large #castBoardBody { font-size: clamp(22px, 3.4vw, 46px); }
    #castTextBoard.sz-jumbo #castBoardTitle { font-size: clamp(42px, 8vw, 108px); }
    #castTextBoard.sz-jumbo #castBoardBody { font-size: clamp(24px, 3.9vw, 52px); }
    @keyframes bFadeIn { from { opacity: 0; } to { opacity: 1; } }
    @keyframes bSlideUp { from { opacity: 0; transform: translateY(34px); } to { opacity: 1; transform: translateY(0); } }
    @keyframes bPulse { 0%, 100% { transform: scale(1); opacity: 1; } 50% { transform: scale(1.03); opacity: 0.9; } }
    @keyframes bMarquee { from { transform: translateX(100vw); } to { transform: translateX(-100%); } }
    #castTextBoard.anim-fade #boardInner { animation: bFadeIn 0.7s ease-out both; }
    #castTextBoard.anim-slide #boardInner { animation: bSlideUp 0.65s cubic-bezier(0.2, 0.85, 0.25, 1) both; }
    #castTextBoard.anim-pulse #boardTimer, #castTextBoard.anim-pulse #boardBadge { animation: bPulse 2.4s ease-in-out infinite; }
    #castTextBoard.anim-marquee #castBoardBody { white-space: nowrap; max-width: none; display: inline-block; animation: bMarquee 16s linear infinite; }
    #boardInner { width: 100%; max-width: 1180px; display: flex; flex-direction: column; align-items: inherit; }
    #castPdfFrame {
      position: absolute;
      inset: 0;
      z-index: 10;
      width: 100%;
      height: 100%;
      border: none;
      background: #fff;
      display: none;
    }
    #castPdfOpen {
      position: fixed;
      bottom: 20px;
      right: 20px;
      z-index: 26;
      display: none;
      padding: 10px 16px;
      border-radius: 999px;
      background: var(--surface);
      border: 1px solid var(--accent);
      color: var(--accent);
      text-decoration: none;
      font-size: 12.5px;
      font-weight: 700;
    }
    #standby, #pinGate {
      position: relative;
      z-index: 10;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      text-align: center;
      padding: 28px;
      width: 100%;
      max-width: 390px;
    }
    #pinGate {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 26px;
      box-shadow: 0 24px 64px rgba(0, 0, 0, 0.55);
      display: none;
    }
    .mark {
      width: 64px;
      height: 64px;
      display: flex;
      align-items: center;
      justify-content: center;
      margin-bottom: 16px;
    }
    h1 { font-size: 22px; font-weight: 700; letter-spacing: -0.02em; margin-bottom: 8px; }
    p.sub { color: var(--muted); font-size: 14px; line-height: 1.45; }
    #pinInput {
      width: 100%;
      margin-top: 18px;
      padding: 14px 16px;
      border-radius: 14px;
      border: 1px solid var(--border);
      background: #111816;
      color: var(--text);
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 24px;
      letter-spacing: 0.35em;
      text-align: center;
      outline: none;
    }
    #pinInput:focus { border-color: var(--accent); }
    #pinErr { color: #ff9f9b; font-size: 13px; margin-top: 8px; min-height: 18px; }
    #pinBtn {
      margin-top: 10px;
      width: 100%;
      padding: 13px;
      border-radius: 999px;
      border: none;
      background: linear-gradient(135deg, #01E1A4 0%, #00C490 100%);
      color: #02261E;
      font-size: 15px;
      font-weight: 800;
      cursor: pointer;
    }
    body.ui-idle { cursor: none; }
    #hud {
      position: fixed;
      top: 14px; left: 14px; right: 14px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      z-index: 20;
      transition: opacity 0.45s ease;
      gap: 8px;
      flex-wrap: wrap;
    }
    body.ui-idle #hud, body.ui-idle #titleToast {
      opacity: 0 !important;
      pointer-events: none;
    }
    .hud-pill {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      padding: 7px 12px;
      border-radius: 999px;
      background: var(--surface);
      border: 1px solid var(--border);
      font-size: 11px;
      font-weight: 700;
      letter-spacing: 0.06em;
    }
    .dot { width: 7px; height: 7px; border-radius: 50%; background: var(--muted); }
    .live .dot { background: var(--red); }
    .casting .dot { background: var(--blue); }
    .reconnecting .dot { background: var(--accent); }
    .hud-btn {
      cursor: pointer;
      color: var(--text);
      font-size: 12px;
      font-weight: 700;
      padding: 7px 12px;
      border-radius: 999px;
      background: var(--surface);
      border: 1px solid var(--border);
      transition: border-color 0.15s ease, color 0.15s ease;
    }
    .hud-btn:hover, .hud-btn.active {
      border-color: var(--accent);
      color: var(--accent);
    }
    #banner {
      position: fixed;
      top: 62px;
      left: 50%;
      transform: translateX(-50%);
      z-index: 25;
      display: none;
      padding: 9px 16px;
      border-radius: 999px;
      background: var(--surface);
      border: 1px solid var(--accent);
      color: var(--text);
      font-size: 12px;
      font-weight: 600;
    }
    #unmuteOverlay {
      position: fixed;
      bottom: 28px;
      left: 50%;
      transform: translateX(-50%);
      z-index: 30;
      display: none;
      padding: 13px 24px;
      border-radius: 999px;
      background: linear-gradient(135deg, #01E1A4 0%, #00C490 100%);
      color: #02261E;
      font-size: 14px;
      font-weight: 800;
      cursor: pointer;
      border: none;
      box-shadow: 0 10px 26px rgba(1, 225, 164, 0.3);
    }
    #titleToast {
      position: fixed;
      bottom: 20px;
      left: 20px;
      z-index: 20;
      display: none;
      padding: 8px 14px;
      border-radius: 12px;
      background: var(--surface);
      border: 1px solid var(--border);
      font-size: 12px;
      color: var(--text);
      max-width: 68vw;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      transition: opacity 0.45s ease;
    }
  </style>
</head>
<body>
  <div id="stage">
    <video id="rtcVideo" playsinline autoplay muted></video>
    <img id="screenFeed" alt="Screen stream" />
    <canvas id="offloadCanvas"></canvas>
    <video id="castVideo" playsinline autoplay muted controls></video>
    <img id="castImage" alt="Cast photo" />
    <div id="castAudioPanel">
      <div class="audio-disc">
        <svg width="36" height="36" viewBox="0 0 24 24" fill="#01E1A4">
          <path d="M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z"/>
        </svg>
      </div>
      <div class="audio-eq" aria-hidden="true"><span></span><span></span><span></span><span></span></div>
      <div id="castAudioTitle">Audio Track</div>
      <audio id="castAudio" controls autoplay preload="auto"></audio>
    </div>
    <div id="castTextBoard">
      <div id="boardCornerClock"></div>
      <div id="boardInner">
        <div id="boardBadge"></div>
        <div id="boardTimer"></div>
        <div id="boardTimerSub"></div>
        <div id="castBoardTitle"></div>
        <div id="castBoardBody"></div>
        <div id="boardFooter"></div>
      </div>
      <div id="boardProgressWrap"><div id="boardProgressBar"></div></div>
    </div>
    <iframe id="castPdfFrame" title="Cast document"></iframe>
    <a id="castPdfOpen" target="_blank" rel="noopener noreferrer">Open PDF in Tab</a>

    <div id="standby">
      <div class="mark">$LOGO_IMG_TAG</div>
      <h1>Waiting for stream</h1>
      <p class="sub" id="standbySub">Start mirroring or cast a video, photo, audio, PDF, or message from LanCast.</p>
    </div>

    <div id="pinGate">
      <div class="mark">$LOGO_IMG_TAG</div>
      <h1>Enter Access PIN</h1>
      <p class="sub">Enter the 4–6 digit PIN configured in LanCast Settings.</p>
      <input id="pinInput" type="password" inputmode="numeric" maxlength="6" placeholder="••••" autocomplete="off" />
      <div id="pinErr"></div>
      <button id="pinBtn" type="button">Unlock Stream</button>
    </div>

    <div id="hud">
      <div id="statusBadge" class="hud-pill">
        <span class="dot"></span>
        <span id="statusLabel">IDLE</span>
        <span id="metaText" style="color:var(--muted);font-family:ui-monospace,monospace;"></span>
      </div>
      <div style="display:flex;gap:6px;flex-wrap:wrap;justify-content:flex-end;">
        <button class="hud-btn" id="audioToggleBtn" type="button">Tap for Audio</button>
        <button class="hud-btn" id="fitBtn" type="button" title="Cycle Fit / Cover / Stretch (Z)">Fit</button>
        <button class="hud-btn" id="pipBtn" type="button" style="display:none;" title="Picture-in-Picture (P)">PiP</button>
        <button class="hud-btn" id="snapBtn" type="button" title="Save snapshot frame">Snap</button>
        <button class="hud-btn" id="fsBtn" type="button">Fullscreen</button>
      </div>
    </div>

    <div id="banner"></div>
    <button id="unmuteOverlay" type="button">Tap to Enable Stereo Audio</button>
    <div id="titleToast"></div>
  </div>

  <script>
    // --- Detect Device Class: PC-Only Offload protects older Smart TVs & mobile batteries ---
    function detectDeviceClass() {
      const ua = navigator.userAgent || '';
      const tvRegex = /SmartTV|SMART-TV|Tizen|Web0S|webOS|BRAVIA|NetCast|Viera|Roku|FireTV|AFTT|AFTM|AFTB|CrKey|AppleTV|Xbox|PlayStation|Nintendo|HbbTV|VIDAA|Android TV|GoogleTV|MiBOX|SHIELD|Philips|Hisense/i;
      if (tvRegex.test(ua)) return 'TV';
      const mobileRegex = /Android|iPhone|iPad|iPod|Mobile|IEMobile|Opera Mini/i;
      if (mobileRegex.test(ua)) return 'MOBILE';
      const desktopOs = /Windows NT|Macintosh|X11|CrOS/i.test(ua);
      const finePointer = window.matchMedia && window.matchMedia('(pointer: fine)').matches;
      const cores = navigator.hardwareConcurrency || 2;
      const mem = navigator.deviceMemory || 4;
      if (desktopOs && finePointer && cores >= 4 && mem >= 4) return 'PC';
      if (desktopOs && finePointer && cores >= 2) return 'PC';
      return 'TV';
    }
    const deviceClass = detectDeviceClass();
    const clientName = deviceClass === 'PC' ? 'Desktop Browser' : deviceClass === 'MOBILE' ? 'Phone Browser' : 'Smart TV';

    const clientId = (() => {
      try {
        let id = sessionStorage.getItem('lc_cid');
        if (!id) { id = deviceClass.toLowerCase() + '_' + Math.random().toString(36).slice(2, 9); sessionStorage.setItem('lc_cid', id); }
        return id;
      } catch (e) { return 'rx_' + Math.random().toString(36).slice(2, 9); }
    })();

    let sessionToken = (() => {
      try { return sessionStorage.getItem('lc_token') || ''; } catch (e) { return ''; }
    })();
    let pinLocked = ${if (pinRequired) "true" else "false"};

    const standby = document.getElementById('standby');
    const standbySub = document.getElementById('standbySub');
    const pinGate = document.getElementById('pinGate');
    const pinInput = document.getElementById('pinInput');
    const pinErr = document.getElementById('pinErr');
    const pinBtn = document.getElementById('pinBtn');
    const rtcVideo = document.getElementById('rtcVideo');
    const screenFeed = document.getElementById('screenFeed');
    const offloadCanvas = document.getElementById('offloadCanvas');
    const offloadCtx = offloadCanvas.getContext('2d', { alpha: false });
    const castVideo = document.getElementById('castVideo');
    const castImage = document.getElementById('castImage');
    const castAudioPanel = document.getElementById('castAudioPanel');
    const castAudioTitle = document.getElementById('castAudioTitle');
    const castAudio = document.getElementById('castAudio');
    const castTextBoard = document.getElementById('castTextBoard');
    const castBoardTitle = document.getElementById('castBoardTitle');
    const castBoardBody = document.getElementById('castBoardBody');
    const castPdfFrame = document.getElementById('castPdfFrame');
    const castPdfOpen = document.getElementById('castPdfOpen');
    const statusBadge = document.getElementById('statusBadge');
    const statusLabel = document.getElementById('statusLabel');
    const metaText = document.getElementById('metaText');
    const banner = document.getElementById('banner');
    const unmuteOverlay = document.getElementById('unmuteOverlay');
    const audioToggleBtn = document.getElementById('audioToggleBtn');
    const fsBtn = document.getElementById('fsBtn');
    const titleToast = document.getElementById('titleToast');

    standbySub.textContent = deviceClass === 'PC'
      ? 'PC detected · MJPEG low-latency ready (optional WebRTC & upscaling in Settings).'
      : deviceClass === 'TV'
      ? 'Smart TV mode · Lightweight native playback active.'
      : 'Start mirroring or cast a video, photo, audio, PDF, or message from LanCast.';

    let currentMode = 'IDLE';
    let currentCastKind = 'VIDEO';
    let castLoop = false;
    let castSpeed = 1.0;
    let activeTransport = 'IDLE'; // WEBRTC | MJPEG | SNAPSHOT
    let transportPreference = 'MJPEG_LEGACY';
    let stunFallback = false;
    let pcOnlyOffload = false;
    let diagnosticsEnabled = false;
    let diagCapsSent = false;
    let lastRxLogAt = 0;
    let offloadRaf = null;
    let graceWindowSec = 30;
    let currentCastUrl = '';
    let currentCastKey = '';
    let currentCastProxyUrl = '';
    let currentCastDirectUrl = '';
    let castFallbackTried = false;
    let castFrameWatchTimer = null;
    let rtcConnectTimer = null;
    let rtcPc = null;
    let lastLiveFrameAt = 0;
    let ws = null;
    let wsConnectedOnce = false;
    let reconnectAttempt = 0;
    let reconnectTimer = null;
    let rttMs = null;
    let hudTimer = null;
    let disconnectGraceStart = 0;
    let failReportedUrl = '';
    let started = false;

    // --- Rock-Solid Stereo Audio Engine (WebSocket + HTTP /audio.pcm Fallback) ---
    let audioCtx = null;
    let audioGainNode = null;
    let audioInputNode = null;
    let audioSampleRate = 48000;
    let nextAudioTime = 0;
    let audioEnabled = false;
    let lastAudioPktAt = 0;
    let audioFallbackAbort = null;
    let audioFallbackActive = false;
    const RATE_MAP = [48000, 44100, 24000];

    function shouldUseOffload() {
      return pcOnlyOffload && deviceClass === 'PC';
    }

    function tokParam(prefix) {
      return sessionToken ? (prefix + 'token=' + encodeURIComponent(sessionToken)) : '';
    }

    function rxLog(level, category, message) {
      if (!diagnosticsEnabled) return;
      const now = Date.now();
      if (level !== 'ERROR' && level !== 'WARN' && now - lastRxLogAt < 180) return;
      lastRxLogAt = now;
      const payload = {
        type: 'client_log',
        cid: clientId,
        clientId: clientId,
        level: level,
        category: category,
        message: String(message || '').slice(0, 480)
      };
      if (ws && ws.readyState === WebSocket.OPEN) {
        sendWsJson(payload);
      } else {
        fetch('/api/client-log' + tokParam('?'), {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload),
          keepalive: true
        }).catch(() => {});
      }
    }

    function sendCapsLogIfNeeded() {
      if (!diagnosticsEnabled || diagCapsSent) return;
      diagCapsSent = true;
      const hlsSupport = castVideo.canPlayType('application/vnd.apple.mpegurl') || 'no';
      const mp4Support = castVideo.canPlayType('video/mp4; codecs="avc1.42E01E, mp4a.40.2"') || 'no';
      rxLog('INFO', 'CAPS', 'dc=' + deviceClass + ' rtc=' + (!!window.RTCPeerConnection) + ' hls=' + hlsSupport + ' mp4=' + mp4Support + ' ua=' + (navigator.userAgent || '').slice(0, 120));
    }

    function showBanner(msg) {
      if (!msg) { banner.style.display = 'none'; return; }
      banner.textContent = msg;
      banner.style.display = 'block';
    }

    function appendAuthToken(url) {
      if (!url) return '';
      if ((url.includes('/api/proxy') || url.includes('/api/local')) && sessionToken && !url.includes('token=')) {
        return url + (url.includes('?') ? '&' : '?') + 'token=' + encodeURIComponent(sessionToken);
      }
      return url;
    }

    function getActiveMediaEl() {
      return currentCastKind === 'AUDIO' ? castAudio : castVideo;
    }

    function applyLoopAndSpeed(loop, speed) {
      castLoop = !!loop;
      castSpeed = Math.max(0.5, Math.min(2.5, Number(speed) || 1.0));
      castVideo.loop = castLoop;
      castAudio.loop = castLoop;
      try { castVideo.playbackRate = castSpeed; } catch (e) {}
      try { castAudio.playbackRate = castSpeed; } catch (e) {}
    }

    function hideAllCastMedia(keepImage) {
      if (castFrameWatchTimer) { clearTimeout(castFrameWatchTimer); castFrameWatchTimer = null; }
      castVideo.pause();
      castVideo.removeAttribute('src');
      castVideo.style.display = 'none';
      castAudio.pause();
      castAudio.removeAttribute('src');
      castAudioPanel.classList.remove('playing');
      castAudioPanel.style.display = 'none';
      if (!keepImage) {
        castImage.style.display = 'none';
        castImage.removeAttribute('src');
      }
      if (boardTickTimer) { clearInterval(boardTickTimer); boardTickTimer = null; }
      if (boardTypeTimer) { clearInterval(boardTypeTimer); boardTypeTimer = null; }
      castTextBoard.style.display = 'none';
      castPdfFrame.style.display = 'none';
      castPdfFrame.removeAttribute('src');
      castPdfOpen.style.display = 'none';
    }

    function showPinGate(errText) {
      standby.style.display = 'none';
      rtcVideo.style.display = 'none';
      screenFeed.style.display = 'none';
      offloadCanvas.style.display = 'none';
      hideAllCastMedia(false);
      pinGate.style.display = 'flex';
      pinErr.textContent = errText || '';
      pinInput.focus();
    }

    function hidePinGate() {
      pinGate.style.display = 'none';
      pinErr.textContent = '';
      if (currentMode === 'IDLE') standby.style.display = 'flex';
    }

    async function submitPin() {
      const val = (pinInput.value || '').trim();
      if (!/^[0-9]{4,6}$/.test(val)) {
        pinErr.textContent = 'Enter 4 to 6 digits.';
        return;
      }
      pinErr.textContent = '';
      try {
        const res = await fetch('/api/verify-pin', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ pin: val })
        });
        const data = await res.json();
        if (res.ok && data.ok) {
          sessionToken = data.token || '';
          try { sessionStorage.setItem('lc_token', sessionToken); } catch (e) {}
          pinLocked = false;
          pinInput.value = '';
          hidePinGate();
          startSession();
        } else {
          pinErr.textContent = data.error || 'Incorrect PIN.';
        }
      } catch (e) {
        pinErr.textContent = 'Could not reach host.';
      }
    }
    pinBtn.addEventListener('click', submitPin);
    pinInput.addEventListener('keydown', (e) => { if (e.key === 'Enter') submitPin(); });

    function showHudTemporarily() {
      const hud = document.getElementById('hud');
      document.body.classList.remove('ui-idle');
      hud.style.opacity = '1';
      if (hudTimer) clearTimeout(hudTimer);
      if (currentMode !== 'IDLE' && pinGate.style.display === 'none') {
        hudTimer = setTimeout(() => {
          document.body.classList.add('ui-idle');
        }, 3500);
      }
    }
    document.addEventListener('mousemove', showHudTemporarily);
    document.addEventListener('keydown', showHudTemporarily);
    document.addEventListener('touchstart', () => {
      showHudTemporarily();
      if (audioEnabled && audioCtx && audioCtx.state === 'suspended') audioCtx.resume().catch(() => {});
    }, { passive: true });
    document.addEventListener('visibilitychange', () => {
      if (!document.hidden && audioEnabled) {
        ensureAudioGraph(audioSampleRate, false);
        nextAudioTime = 0;
      }
    });

    function ensureAudioGraph(sampleRate, forceRebuild) {
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      if (forceRebuild || !audioCtx || audioCtx.sampleRate !== sampleRate) {
        if (audioCtx) { try { audioCtx.close(); } catch (e) {} }
        try {
          audioCtx = new AC({ sampleRate: sampleRate, latencyHint: 'playback' });
        } catch (e) {
          audioCtx = new AC();
        }
        const hp = audioCtx.createBiquadFilter();
        hp.type = 'highpass';
        hp.frequency.value = 60;
        hp.Q.value = 0.7;

        const air = audioCtx.createBiquadFilter();
        air.type = 'highshelf';
        air.frequency.value = 4600;
        air.gain.value = 1.8;

        audioGainNode = audioCtx.createGain();
        audioGainNode.gain.value = 1.0;

        hp.connect(air);
        air.connect(audioGainNode);
        audioGainNode.connect(audioCtx.destination);
        audioInputNode = hp;
        nextAudioTime = 0;
        audioSampleRate = sampleRate;
      }
      if (audioCtx.state === 'suspended') {
        audioCtx.resume().catch(() => {});
      }
    }

    function unlockAudio() {
      audioEnabled = true;
      ensureAudioGraph(audioSampleRate, false);
      castVideo.muted = false;
      castAudio.muted = false;
      if (currentMode === 'CASTING' && currentCastKind === 'VIDEO' && castVideo.style.display === 'block') castVideo.play().catch(() => {});
      if (currentMode === 'CASTING' && currentCastKind === 'AUDIO' && castAudioPanel.style.display === 'flex') castAudio.play().catch(() => {});
      audioToggleBtn.textContent = 'Audio On';
      unmuteOverlay.style.display = 'none';
      if (currentMode === 'LIVE' && (!ws || ws.readyState !== WebSocket.OPEN)) {
        startAudioHttpFallback();
      }
    }
    unmuteOverlay.addEventListener('click', unlockAudio);
    audioToggleBtn.addEventListener('click', () => {
      if (!audioEnabled) unlockAudio();
      else {
        audioEnabled = false;
        stopAudioHttpFallback();
        castVideo.muted = true;
        castAudio.muted = true;
        audioToggleBtn.textContent = 'Audio Off';
      }
    });
    fsBtn.addEventListener('click', () => {
      if (!document.fullscreenElement) document.documentElement.requestFullscreen?.().catch(() => {});
      else document.exitFullscreen?.().catch(() => {});
    });

    // --- Fit / Cover / Fill toggle, PiP, Snapshot, Wake Lock & Double-click Fullscreen ---
    const stageEl = document.getElementById('stage');
    const fitBtn = document.getElementById('fitBtn');
    const pipBtn = document.getElementById('pipBtn');
    const snapBtn = document.getElementById('snapBtn');
    const FIT_MODES = ['contain', 'cover', 'fill'];
    const FIT_LABELS = ['Fit', 'Crop', 'Fill'];
    let fitIdx = 0;
    let wakeLock = null;
    if (document.pictureInPictureEnabled) pipBtn.style.display = 'inline-block';

    function applyFitMode() {
      const m = FIT_MODES[fitIdx];
      [rtcVideo, screenFeed, castVideo, castImage].forEach((el) => { el.style.objectFit = m; });
      fitBtn.textContent = FIT_LABELS[fitIdx];
      fitBtn.classList.toggle('active', fitIdx !== 0);
    }
    fitBtn.addEventListener('click', () => {
      fitIdx = (fitIdx + 1) % FIT_MODES.length;
      applyFitMode();
      showBanner('Display mode: ' + FIT_LABELS[fitIdx]);
      setTimeout(() => showBanner(''), 1400);
    });
    pipBtn.addEventListener('click', async () => {
      try {
        if (document.pictureInPictureElement) { await document.exitPictureInPicture(); return; }
        const v = currentMode === 'LIVE' ? rtcVideo : castVideo;
        if (v && v.style.display === 'block' && v.requestPictureInPicture) await v.requestPictureInPicture();
        else showBanner('PiP available on live WebRTC or cast video');
      } catch (e) { showBanner('PiP unavailable for current stream'); }
    });
    snapBtn.addEventListener('click', () => {
      const src = currentMode === 'LIVE'
        ? (activeTransport === 'WEBRTC' ? rtcVideo : screenFeed)
        : (currentCastKind === 'IMAGE' ? castImage : castVideo);
      const w = src.videoWidth || src.naturalWidth || 0;
      const h = src.videoHeight || src.naturalHeight || 0;
      if (!w || !h) { showBanner('Nothing active to snapshot'); return; }
      try {
        const c = document.createElement('canvas');
        c.width = w; c.height = h;
        c.getContext('2d').drawImage(src, 0, 0, w, h);
        const a = document.createElement('a');
        a.download = 'lancast-snap-' + Date.now() + '.png';
        a.href = c.toDataURL('image/png');
        a.click();
        showBanner('Snapshot saved');
        setTimeout(() => showBanner(''), 1400);
      } catch (e) { showBanner('Snapshot blocked by source CORS'); }
    });
    stageEl.addEventListener('dblclick', (e) => {
      if (e.target.closest('button, input, a, #pinGate, #castAudioPanel')) return;
      fsBtn.click();
    });
    async function requestWakeLock() {
      if (!('wakeLock' in navigator)) return;
      try { if (!wakeLock) wakeLock = await navigator.wakeLock.request('screen'); } catch (e) {}
    }
    document.addEventListener('keydown', (e) => {
      if (e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA') return;
      const k = e.key.toLowerCase();
      if (k === 'f') fsBtn.click();
      else if (k === 'm') audioToggleBtn.click();
      else if (k === 'z') fitBtn.click();
      else if (k === 'p' && pipBtn.style.display !== 'none') pipBtn.click();
      else if (k === ' ' && currentMode === 'CASTING' && (currentCastKind === 'VIDEO' || currentCastKind === 'AUDIO')) {
        e.preventDefault();
        const el = getActiveMediaEl();
        if (el.paused) el.play().catch(() => {}); else el.pause();
      }
    });

    function playHeaderedPcm(arrayBuf) {
      if (!audioEnabled || currentMode !== 'LIVE' || arrayBuf.byteLength < 7) return;
      try {
        lastAudioPktAt = Date.now();
        const view = new Uint8Array(arrayBuf);
        if (view[0] !== 0x02) return;
        const rateCode = view[1];
        const ch = Math.max(1, Math.min(2, view[2]));
        const sr = RATE_MAP[rateCode] || 48000;
        ensureAudioGraph(sr, false);
        if (!audioCtx || !audioInputNode) return;
        if (audioCtx.state === 'suspended') {
          audioCtx.resume().catch(() => {});
          return;
        }

        const pcmSlice = arrayBuf.slice(5);
        const usableLen = pcmSlice.byteLength - (pcmSlice.byteLength % (2 * ch));
        if (usableLen <= 0) return;
        const int16 = new Int16Array(pcmSlice, 0, usableLen / 2);
        const frames = Math.floor(int16.length / ch);
        if (frames <= 0) return;

        const buf = audioCtx.createBuffer(ch, frames, sr);
        for (let c = 0; c < ch; c++) {
          const chan = buf.getChannelData(c);
          for (let f = 0; f < frames; f++) {
            chan[f] = int16[f * ch + c] / 32768.0;
          }
        }

        const src = audioCtx.createBufferSource();
        src.buffer = buf;
        src.connect(audioInputNode);

        const now = audioCtx.currentTime;
        if (nextAudioTime < now + 0.015 || nextAudioTime > now + 0.42) {
          // Gentle fade-in prevents click when re-anchoring jitter buffer
          audioGainNode.gain.cancelScheduledValues(now);
          audioGainNode.gain.setValueAtTime(0.05, now);
          audioGainNode.gain.linearRampToValueAtTime(1.0, now + 0.012);
          nextAudioTime = now + 0.14;
        }
        src.start(nextAudioTime);
        nextAudioTime += buf.duration;
      } catch (e) {}
    }

    // Dedicated HTTP chunked /audio.pcm fallback keeps audio playing even when WS drops
    async function startAudioHttpFallback() {
      if (audioFallbackActive || !audioEnabled || currentMode !== 'LIVE') return;
      audioFallbackActive = true;
      audioFallbackAbort = new AbortController();
      try {
        const url = '/audio.pcm?cid=' + encodeURIComponent(clientId) + '&dc=' + deviceClass + tokParam('&');
        const res = await fetch(url, { signal: audioFallbackAbort.signal, cache: 'no-store' });
        if (!res.ok || !res.body) return;
        const reader = res.body.getReader();
        let pending = new Uint8Array(0);
        while (audioFallbackActive) {
          const { value, done } = await reader.read();
          if (done) break;
          if (!value || value.length === 0) continue;
          const merged = new Uint8Array(pending.length + value.length);
          merged.set(pending, 0);
          merged.set(value, pending.length);
          // Dynamically scan packets by 0x02 header, rateCode (0..2), and channels (1|2)
          let offset = 0;
          while (merged.length - offset >= 5) {
            if (merged[offset] !== 0x02) { offset++; continue; }
            const rc = merged[offset + 1];
            const ch = merged[offset + 2];
            if (rc > 2 || (ch !== 1 && ch !== 2)) { offset++; continue; }
            const sr = RATE_MAP[rc];
            const expectedPcm = (sr === 48000 ? 1920 : sr === 44100 ? 1764 : 960) * ch * 2;
            const pktSize = 5 + expectedPcm;
            if (merged.length - offset < pktSize) break;
            playHeaderedPcm(merged.slice(offset, offset + pktSize).buffer);
            offset += pktSize;
          }
          pending = merged.slice(offset);
        }
      } catch (e) {}
      finally {
        audioFallbackActive = false;
      }
    }

    function stopAudioHttpFallback() {
      audioFallbackActive = false;
      if (audioFallbackAbort) {
        try { audioFallbackAbort.abort(); } catch (e) {}
        audioFallbackAbort = null;
      }
    }

    // --- PC-Only Canvas Upscaler & Smoother ---
    function stopOffloadLoop() {
      if (offloadRaf) { cancelAnimationFrame(offloadRaf); offloadRaf = null; }
      offloadCanvas.style.display = 'none';
    }

    function startOffloadLoop(sourceEl) {
      stopOffloadLoop();
      if (!shouldUseOffload()) return;
      offloadCanvas.style.display = 'block';
      const tick = () => {
        if (!shouldUseOffload() || currentMode !== 'LIVE') { stopOffloadLoop(); return; }
        const sw = sourceEl.videoWidth || sourceEl.naturalWidth || 0;
        const sh = sourceEl.videoHeight || sourceEl.naturalHeight || 0;
        if (sw > 0 && sh > 0) {
          const dpr = Math.min(window.devicePixelRatio || 1, 2);
          const vw = Math.round(window.innerWidth * dpr);
          const vh = Math.round(window.innerHeight * dpr);
          if (offloadCanvas.width !== vw || offloadCanvas.height !== vh) {
            offloadCanvas.width = vw;
            offloadCanvas.height = vh;
          }
          const scale = Math.min(vw / sw, vh / sh);
          const dw = Math.round(sw * scale);
          const dh = Math.round(sh * scale);
          const dx = Math.round((vw - dw) / 2);
          const dy = Math.round((vh - dh) / 2);
          offloadCtx.fillStyle = '#000';
          offloadCtx.fillRect(0, 0, vw, vh);
          offloadCtx.imageSmoothingEnabled = true;
          offloadCtx.imageSmoothingQuality = 'high';
          try { offloadCtx.drawImage(sourceEl, dx, dy, dw, dh); } catch (e) {}
        }
        offloadRaf = requestAnimationFrame(tick);
      };
      offloadRaf = requestAnimationFrame(tick);
    }

    // --- Real WebRTC Receiver ---
    function stopWebRtc() {
      if (rtcConnectTimer) { clearTimeout(rtcConnectTimer); rtcConnectTimer = null; }
      if (rtcPc) {
        try { rtcPc.close(); } catch (e) {}
        rtcPc = null;
      }
      rtcVideo.srcObject = null;
      rtcVideo.style.display = 'none';
      sendWsJson({ type: 'rtc_close' });
    }

    async function startWebRtc() {
      if (!window.RTCPeerConnection) {
        if (transportPreference !== 'WEBRTC_ONLY') switchTransport('MJPEG');
        return;
      }
      stopWebRtc();
      activeTransport = 'WEBRTC';
      screenFeed.style.display = 'none';
      screenFeed.removeAttribute('src');
      stopOffloadLoop();
      updateHudMeta();

      const iceServers = stunFallback ? [{ urls: 'stun:stun.l.google.com:19302' }] : [];
      const pc = new RTCPeerConnection({ iceServers: iceServers });
      rtcPc = pc;

      pc.ontrack = (ev) => {
        if (rtcPc !== pc) return;
        if (ev.streams && ev.streams[0]) {
          rtcVideo.srcObject = ev.streams[0];
        } else {
          rtcVideo.srcObject = new MediaStream([ev.track]);
        }
        lastLiveFrameAt = Date.now();
        if (shouldUseOffload()) {
          rtcVideo.style.display = 'none';
          startOffloadLoop(rtcVideo);
        } else {
          stopOffloadLoop();
          rtcVideo.style.display = 'block';
        }
        rtcVideo.play().catch(() => {});
        showBanner('');
      };

      pc.onicecandidate = (ev) => {
        if (rtcPc !== pc) return;
        if (ev.candidate) {
          sendWsJson({
            type: 'rtc_ice',
            candidate: {
              candidate: ev.candidate.candidate,
              sdpMid: ev.candidate.sdpMid || '0',
              sdpMLineIndex: ev.candidate.sdpMLineIndex || 0
            }
          });
        }
      };

      pc.oniceconnectionstatechange = () => {
        if (rtcPc !== pc) return;
        const st = pc.iceConnectionState;
        if (st === 'connected' || st === 'completed') {
          if (rtcConnectTimer) { clearTimeout(rtcConnectTimer); rtcConnectTimer = null; }
          showBanner('');
          lastLiveFrameAt = Date.now();
        } else if (st === 'failed' || st === 'closed') {
          if (currentMode === 'LIVE' && transportPreference === 'WEBRTC_AUTO') {
            showBanner('Switching to MJPEG fallback for stability');
            switchTransport('MJPEG');
          }
        }
        updateHudMeta();
      };

      try {
        pc.addTransceiver('video', { direction: 'recvonly' });
        const offer = await pc.createOffer();
        await pc.setLocalDescription(offer);
        if (rtcPc === pc) sendWsJson({ type: 'rtc_offer', sdp: offer.sdp });
      } catch (e) {
        if (rtcPc === pc && transportPreference === 'WEBRTC_AUTO') switchTransport('MJPEG');
      }

      // If WebRTC doesn't connect within 4.5s (e.g. restrictive old TV), fall back to MJPEG automatically
      rtcConnectTimer = setTimeout(() => {
        if (rtcPc === pc && currentMode === 'LIVE' && activeTransport === 'WEBRTC' && transportPreference === 'WEBRTC_AUTO') {
          const st = pc.iceConnectionState;
          if (st !== 'connected' && st !== 'completed') {
            showBanner('WebRTC slow — using MJPEG fallback');
            switchTransport('MJPEG');
          }
        }
      }, 4500);
    }

    function switchTransport(mode) {
      rxLog('INFO', 'TRANSPORT', 'Switch -> ' + mode + ' (pref=' + transportPreference + ')');
      if (mode === 'WEBRTC') {
        startWebRtc();
        return;
      }
      stopWebRtc();
      activeTransport = 'MJPEG';
      screenFeed.src = '/stream.mjpg?cid=' + encodeURIComponent(clientId) + '&dc=' + deviceClass + '&t=' + Date.now() + tokParam('&');
      if (shouldUseOffload()) {
        screenFeed.style.display = 'none';
        startOffloadLoop(screenFeed);
      } else {
        stopOffloadLoop();
        screenFeed.style.display = 'block';
      }
      updateHudMeta();
    }

    screenFeed.onload = () => {
      lastLiveFrameAt = Date.now();
    };
    screenFeed.onerror = () => {
      if (currentMode === 'LIVE' && transportPreference === 'WEBRTC_AUTO') {
        setTimeout(() => {
          if (currentMode === 'LIVE') switchTransport('MJPEG');
        }, 1200);
      }
    };

    function tryCastFallbackOrReport(reason) {
      if (currentMode === 'CASTING' && !castFallbackTried && currentCastDirectUrl && currentCastDirectUrl !== currentCastUrl) {
        castFallbackTried = true;
        rxLog('WARN', 'CAST', 'Proxy failed (' + reason + '), trying direct URL fallback');
        showBanner('Retrying stream directly…');
        loadCastSource(currentCastDirectUrl, currentCastDirectUrl, false);
        return;
      }
      if (currentMode === 'CASTING' && !castFallbackTried && currentCastProxyUrl && currentCastProxyUrl !== currentCastUrl) {
        castFallbackTried = true;
        rxLog('WARN', 'CAST', 'Direct failed (' + reason + '), trying local proxy fallback');
        showBanner('Retrying via phone proxy…');
        loadCastSource(currentCastProxyUrl, currentCastDirectUrl, false);
        return;
      }
      reportCastFailure(reason);
    }

    function reportCastFailure(reason) {
      rxLog('ERROR', 'CAST', reason + ' w=' + castVideo.videoWidth + ' h=' + castVideo.videoHeight + ' rs=' + castVideo.readyState + ' ns=' + castVideo.networkState);
      if (currentMode === 'CASTING' && currentCastUrl && failReportedUrl !== currentCastUrl) {
        failReportedUrl = currentCastUrl;
        showBanner(reason);
        sendWsJson({ type: 'stream_error', reason: reason, url: currentCastUrl });
      }
    }

    castVideo.addEventListener('loadstart', () => rxLog('INFO', 'VIDEO', 'loadstart src=' + (currentCastUrl || '').slice(0, 110)));
    castVideo.addEventListener('loadedmetadata', () => rxLog('INFO', 'VIDEO', 'loadedmetadata ' + castVideo.videoWidth + 'x' + castVideo.videoHeight + ' dur=' + Math.round(castVideo.duration || 0) + 's'));
    castVideo.addEventListener('canplay', () => rxLog('INFO', 'VIDEO', 'canplay rs=' + castVideo.readyState));
    castVideo.addEventListener('waiting', () => rxLog('WARN', 'VIDEO', 'waiting/buffering t=' + Math.round(castVideo.currentTime || 0) + 's'));
    castVideo.addEventListener('stalled', () => rxLog('WARN', 'VIDEO', 'stalled ns=' + castVideo.networkState));
    castVideo.addEventListener('error', () => {
      const me = castVideo.error;
      const code = me ? me.code : -1;
      const emsg = me && me.message ? me.message : '';
      rxLog('ERROR', 'VIDEO', 'MediaError code=' + code + ' msg=' + emsg + ' rs=' + castVideo.readyState + ' ns=' + castVideo.networkState);
      tryCastFallbackOrReport('Stream failed to decode (code ' + code + ') — checking backup');
    });
    castVideo.addEventListener('playing', () => {
      showBanner('');
      applyLoopAndSpeed(castLoop, castSpeed);
      rxLog('INFO', 'VIDEO', 'playing ' + castVideo.videoWidth + 'x' + castVideo.videoHeight);
      if (castFrameWatchTimer) { clearTimeout(castFrameWatchTimer); castFrameWatchTimer = null; }
    });
    castVideo.addEventListener('ended', () => {
      if (currentMode === 'CASTING' && currentCastKind === 'VIDEO' && !castVideo.loop) {
        sendWsJson({ type: 'ended' });
      }
    });
    castAudio.addEventListener('play', () => castAudioPanel.classList.add('playing'));
    castAudio.addEventListener('pause', () => castAudioPanel.classList.remove('playing'));
    castAudio.addEventListener('playing', () => {
      showBanner('');
      applyLoopAndSpeed(castLoop, castSpeed);
      castAudioPanel.classList.add('playing');
    });
    castAudio.addEventListener('error', () => {
      if (currentMode === 'CASTING' && currentCastKind === 'AUDIO') {
        showBanner('Audio playback failed on this browser');
        sendWsJson({ type: 'stream_error', reason: 'Audio playback error', url: currentCastUrl });
      }
    });
    castAudio.addEventListener('ended', () => {
      castAudioPanel.classList.remove('playing');
      if (currentMode === 'CASTING' && currentCastKind === 'AUDIO' && !castAudio.loop) {
        sendWsJson({ type: 'ended' });
      }
    });
    castImage.addEventListener('load', () => {
      showBanner('');
      castImage.style.opacity = '1';
    });
    castImage.addEventListener('error', () => {
      if (currentMode === 'CASTING' && currentCastKind === 'IMAGE') {
        showBanner('Could not load image from host');
      }
    });

    function scheduleCastWatchdog(activeUrl, extended) {
      if (castFrameWatchTimer) { clearTimeout(castFrameWatchTimer); castFrameWatchTimer = null; }
      castFrameWatchTimer = setTimeout(() => {
        if (currentMode !== 'CASTING' || currentCastKind !== 'VIDEO' || currentCastUrl !== activeUrl) return;
        const decoded = (typeof castVideo.webkitDecodedFrameCount === 'number')
          ? castVideo.webkitDecodedFrameCount
          : (castVideo.videoWidth > 0 ? 1 : 0);
        if (castVideo.videoWidth === 0 || decoded === 0 || castVideo.readyState < 2) {
          if (!extended && castVideo.networkState === 2) {
            rxLog('INFO', 'VIDEO', 'Still loading slow stream, extending watchdog 5s');
            scheduleCastWatchdog(activeUrl, true);
            return;
          }
          tryCastFallbackOrReport('No video frames received — trying backup stream');
        }
      }, extended ? 5000 : 9000);
    }

    function loadCastSource(srcUrl, directUrl, looksHlsFlag) {
      if (castFrameWatchTimer) { clearTimeout(castFrameWatchTimer); castFrameWatchTimer = null; }
      const lower = (srcUrl || '').toLowerCase();
      const looksHls = !!looksHlsFlag || lower.includes('.m3u8');
      const nativeHls = castVideo.canPlayType('application/vnd.apple.mpegurl') !== '';
      const fullUrl = appendAuthToken(srcUrl);

      currentCastUrl = fullUrl;
      failReportedUrl = '';
      castVideo.src = fullUrl;
      castVideo.muted = !audioEnabled;
      applyLoopAndSpeed(castLoop, castSpeed);
      try { castVideo.load(); } catch (e) {}

      if (looksHls && !nativeHls) {
        reportCastFailure('Browser lacks native HLS (.m3u8) — switching to MP4 backup');
      }

      castVideo.play().then(() => {
        if (!audioEnabled) unmuteOverlay.style.display = 'flex';
      }).catch(() => {
        unmuteOverlay.style.display = 'flex';
      });

      scheduleCastWatchdog(fullUrl, false);
    }

    function startCastVideo(url, directUrl, isHls) {
      const normalizedProxy = appendAuthToken(url || '');
      currentCastProxyUrl = normalizedProxy;
      currentCastDirectUrl = directUrl || '';
      currentCastKey = 'VIDEO|' + normalizedProxy + '|' + currentCastDirectUrl;
      castFallbackTried = false;
      loadCastSource(normalizedProxy || currentCastDirectUrl, currentCastDirectUrl, isHls);
    }

    let boardTickTimer = null;
    let boardTypeTimer = null;
    function fmtBoardClock(totalSec) {
      const s = Math.max(0, Math.floor(totalSec));
      const h = Math.floor(s / 3600);
      const m = Math.floor((s % 3600) / 60);
      const sec = s % 60;
      const p2 = (n) => String(n).padStart(2, '0');
      return h > 0 ? (h + ':' + p2(m) + ':' + p2(sec)) : (p2(m) + ':' + p2(sec));
    }
    function renderBoardStudio(cfg, fallbackTitle, fallbackBody) {
      if (boardTickTimer) { clearInterval(boardTickTimer); boardTickTimer = null; }
      if (boardTypeTimer) { clearInterval(boardTypeTimer); boardTypeTimer = null; }
      const c = cfg || {};
      const bgStart = c.bgStart || '#074237';
      const bgEnd = c.bgEnd || '#031410';
      const accent = c.accent || '#01E1A4';
      const textCol = c.textColor || '#ECFFF9';
      const mutedCol = c.mutedColor || '#84D5BF';
      castTextBoard.style.background = 'radial-gradient(circle at top, ' + bgStart + ' 0%, ' + bgEnd + ' 76%)';
      castTextBoard.style.setProperty('--b-accent', accent);
      castTextBoard.style.setProperty('--b-text', textCol);
      castTextBoard.style.setProperty('--b-muted', mutedCol);
      castTextBoard.className = '';
      if ((c.alignment || 'CENTER') === 'LEFT') castTextBoard.classList.add('align-left');
      const sz = (c.fontSize || 'STANDARD').toLowerCase();
      if (sz !== 'standard') castTextBoard.classList.add('sz-' + sz);
      const anim = (c.animation || 'FADE_IN').toUpperCase();
      void castTextBoard.offsetWidth;
      if (anim === 'FADE_IN') castTextBoard.classList.add('anim-fade');
      else if (anim === 'SLIDE_UP') castTextBoard.classList.add('anim-slide');
      else if (anim === 'PULSE_GLOW') castTextBoard.classList.add('anim-pulse');
      else if (anim === 'MARQUEE') castTextBoard.classList.add('anim-marquee');
      const badgeEl = document.getElementById('boardBadge');
      const timerEl = document.getElementById('boardTimer');
      const timerSubEl = document.getElementById('boardTimerSub');
      const progressWrapEl = document.getElementById('boardProgressWrap');
      const progressBarEl = document.getElementById('boardProgressBar');
      const footerEl = document.getElementById('boardFooter');
      const cornerEl = document.getElementById('boardCornerClock');
      const badgeTxt = (c.badge || '').trim();
      badgeEl.textContent = badgeTxt;
      badgeEl.style.display = badgeTxt ? 'inline-block' : 'none';
      const titleTxt = (typeof c.title === 'string' ? c.title : (fallbackTitle || '')).trim();
      castBoardTitle.textContent = titleTxt;
      castBoardTitle.style.display = titleTxt ? 'block' : 'none';
      const bodyTxt = typeof c.body === 'string' ? c.body : (fallbackBody || '');
      if (anim === 'TYPEWRITER' && bodyTxt.length > 0) {
        castBoardBody.textContent = '';
        let ti = 0;
        boardTypeTimer = setInterval(() => {
          ti++;
          castBoardBody.textContent = bodyTxt.slice(0, ti);
          if (ti >= bodyTxt.length) { clearInterval(boardTypeTimer); boardTypeTimer = null; }
        }, 28);
      } else {
        castBoardBody.textContent = bodyTxt;
      }
      castBoardBody.style.display = bodyTxt ? 'block' : 'none';
      const footerTxt = (c.footer || '').trim();
      footerEl.textContent = footerTxt;
      footerEl.style.display = footerTxt ? 'block' : 'none';
      const tm = (c.timerMode || 'NONE').toUpperCase();
      const isCountdown = tm === 'COUNTDOWN' || tm === 'COUNTDOWN_TO_TIME';
      const showCorner = !!c.showClockCorner && tm !== 'CLOCK';
      const showBar = isCountdown && c.showProgressBar !== false;
      const useWarn = c.timerWarnings !== false;
      const allowOt = !!c.allowOvertime;
      const finishedTxt = (c.timerFinishedText || "Time's Up!").trim();
      const totalDurSec = Math.max(1, Number(c.countdownDurationSec || 300));
      cornerEl.style.display = showCorner ? 'block' : 'none';
      timerEl.style.display = tm !== 'NONE' ? 'block' : 'none';
      timerEl.className = '';
      timerSubEl.style.display = (tm === 'COUNTDOWN_TO_TIME' && c.targetTimeLabel) ? 'block' : 'none';
      timerSubEl.textContent = c.targetTimeLabel ? ('UNTIL ' + c.targetTimeLabel) : '';
      progressWrapEl.style.display = showBar ? 'block' : 'none';
      const updateTimers = () => {
        const now = Date.now();
        if (showCorner) {
          cornerEl.textContent = new Date(now).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
        }
        if (tm === 'CLOCK') {
          timerEl.className = '';
          timerEl.textContent = new Date(now).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
        } else if (isCountdown) {
          let rem = 0;
          if (c.timerRunning && c.timerEndEpochMs > 0) {
            rem = (c.timerEndEpochMs - now) / 1000;
          } else {
            rem = Number(c.timerPausedRemainingSec || c.countdownDurationSec || 0);
          }
          if (rem <= 0) {
            if (allowOt) {
              timerEl.textContent = '-' + fmtBoardClock(Math.floor(Math.abs(rem)));
            } else {
              timerEl.textContent = finishedTxt || '00:00';
            }
            timerEl.className = useWarn ? 'urgent' : '';
            if (showBar) { progressBarEl.style.width = '0%'; progressBarEl.style.backgroundColor = useWarn ? '#FF3B30' : accent; }
          } else {
            timerEl.textContent = fmtBoardClock(Math.ceil(rem));
            if (useWarn && rem <= 15) {
              timerEl.className = 'urgent';
              if (showBar) progressBarEl.style.backgroundColor = '#FF3B30';
            } else if (useWarn && rem <= 60) {
              timerEl.className = 'warn';
              if (showBar) progressBarEl.style.backgroundColor = '#FACC15';
            } else {
              timerEl.className = '';
              if (showBar) progressBarEl.style.backgroundColor = accent;
            }
            if (showBar) {
              const pct = Math.max(0, Math.min(100, (rem / totalDurSec) * 100));
              progressBarEl.style.width = pct.toFixed(2) + '%';
            }
          }
        } else if (tm === 'STOPWATCH') {
          timerEl.className = '';
          if (c.timerRunning && c.timerStartEpochMs > 0) {
            timerEl.textContent = fmtBoardClock((now - c.timerStartEpochMs) / 1000);
          } else {
            timerEl.textContent = fmtBoardClock(c.timerPausedRemainingSec || 0);
          }
        }
      };
      updateTimers();
      if (showCorner || tm !== 'NONE') boardTickTimer = setInterval(updateTimers, 500);
      castTextBoard.style.display = 'flex';
    }

    function startCastMedia(kind, url, directUrl, isHls, title, boardTitle, boardBody, boardConfig) {
      const safeKind = (kind || 'VIDEO').toUpperCase();
      currentCastKind = safeKind;
      showBanner('');
      if (safeKind === 'TEXT') {
        hideAllCastMedia(false);
        unmuteOverlay.style.display = 'none';
        renderBoardStudio(boardConfig, boardTitle || title || 'LanCast Board', boardBody || '');
        currentCastUrl = '';
        return;
      }
      const authUrl = appendAuthToken(url || '');
      currentCastUrl = authUrl;
      if (safeKind === 'IMAGE') {
        hideAllCastMedia(true);
        unmuteOverlay.style.display = 'none';
        castImage.style.opacity = '0.25';
        castImage.style.display = 'block';
        castImage.src = authUrl;
        return;
      }
      if (safeKind === 'PDF') {
        hideAllCastMedia(false);
        unmuteOverlay.style.display = 'none';
        castPdfFrame.src = authUrl;
        castPdfFrame.style.display = 'block';
        castPdfOpen.href = authUrl;
        castPdfOpen.style.display = 'inline-block';
        return;
      }
      if (safeKind === 'AUDIO') {
        hideAllCastMedia(false);
        castAudioTitle.textContent = title || 'Audio Track';
        castAudioPanel.style.display = 'flex';
        castAudio.src = authUrl;
        castAudio.muted = !audioEnabled;
        applyLoopAndSpeed(castLoop, castSpeed);
        try { castAudio.load(); } catch (e) {}
        castAudio.play().then(() => {
          if (!audioEnabled) unmuteOverlay.style.display = 'flex';
        }).catch(() => {
          unmuteOverlay.style.display = 'flex';
        });
        return;
      }
      hideAllCastMedia(false);
      castVideo.style.display = 'block';
      startCastVideo(url, directUrl, isHls);
    }

    function updateHudMeta(fps, bitrate) {
      const bits = [deviceClass];
      if (currentMode === 'LIVE') {
        bits.push(activeTransport);
        if (shouldUseOffload()) bits.push('UPSCALE');
        if (typeof fps === 'number') bits.push(fps + ' FPS');
        if (typeof bitrate === 'number') bits.push(bitrate.toFixed(1) + ' Mbps');
      }
      if (rttMs !== null) bits.push(rttMs + 'ms');
      metaText.textContent = bits.length ? ' · ' + bits.join(' · ') : '';
    }

    function sendWsJson(obj) {
      if (ws && ws.readyState === WebSocket.OPEN) {
        try { ws.send(JSON.stringify(obj)); } catch (e) {}
      }
    }

    function applyState(d) {
      if (d.pinRequired && !sessionToken) {
        showPinGate('');
        return;
      }
      disconnectGraceStart = 0;
      if (typeof d.graceWindowSec === 'number') graceWindowSec = d.graceWindowSec;
      if (typeof d.stunFallback === 'boolean') stunFallback = d.stunFallback;
      if (d.transportMode) transportPreference = d.transportMode;
      if (typeof d.diagnosticsEnabled === 'boolean') {
        if (d.diagnosticsEnabled && !diagnosticsEnabled) diagCapsSent = false;
        diagnosticsEnabled = d.diagnosticsEnabled;
        if (diagnosticsEnabled) sendCapsLogIfNeeded();
      }

      const nextOffload = typeof d.pcOnlyOffload === 'boolean' ? d.pcOnlyOffload : !!d.receiverOffload;
      if (nextOffload !== pcOnlyOffload) {
        pcOnlyOffload = nextOffload;
        if (currentMode === 'LIVE') {
          if (shouldUseOffload()) {
            rtcVideo.style.display = 'none';
            screenFeed.style.display = 'none';
            startOffloadLoop(activeTransport === 'WEBRTC' ? rtcVideo : screenFeed);
          } else {
            stopOffloadLoop();
            if (activeTransport === 'WEBRTC') rtcVideo.style.display = 'block';
            else screenFeed.style.display = 'block';
          }
        }
      }

      if (typeof d.castLoop === 'boolean' || typeof d.castSpeed === 'number') {
        applyLoopAndSpeed(
          typeof d.castLoop === 'boolean' ? d.castLoop : castLoop,
          typeof d.castSpeed === 'number' ? d.castSpeed : castSpeed
        );
      }

      const isLive = !!d.isMirroring;
      const castKind = (d.castMediaKind || 'VIDEO').toUpperCase();
      const isCasting = !isLive && !!d.castActive && (!!d.castStreamUrl || castKind === 'TEXT');
      stageEl.classList.toggle('has-media', isLive || isCasting);

      if (isLive) {
        if (currentMode !== 'LIVE') {
          currentMode = 'LIVE';
          currentCastUrl = '';
          currentCastKey = '';
          currentCastProxyUrl = '';
          currentCastDirectUrl = '';
          hideAllCastMedia(false);
          standby.style.display = 'none';
          titleToast.style.display = 'none';
          const wantMjpeg = transportPreference === 'MJPEG_LEGACY' || (!window.RTCPeerConnection && transportPreference !== 'WEBRTC_ONLY');
          switchTransport(wantMjpeg ? 'MJPEG' : 'WEBRTC');
          if (!audioEnabled) unmuteOverlay.style.display = 'block';
          showHudTemporarily();
        } else if (transportPreference === 'MJPEG_LEGACY' && activeTransport !== 'MJPEG') {
          switchTransport('MJPEG');
        } else if (transportPreference === 'WEBRTC_ONLY' && activeTransport !== 'WEBRTC') {
          switchTransport('WEBRTC');
        }
        statusLabel.textContent = 'LIVE';
        statusBadge.className = 'hud-pill live';
        updateHudMeta(d.actualFps, Number(d.bitrateMbps || 0));
      } else if (isCasting) {
        currentMode = 'CASTING';
        stopWebRtc();
        stopOffloadLoop();
        stopAudioHttpFallback();
        screenFeed.style.display = 'none';
        screenFeed.removeAttribute('src');
        standby.style.display = 'none';
        const target = d.castStreamUrl || '';
        const directTarget = d.castDirectUrl || '';
        const normalizedTarget = appendAuthToken(target);
        const bCfg = d.castBoardConfig || null;
        const nextKey = castKind === 'TEXT'
          ? ('TEXT|' + (d.castBoardTitle || '') + '|' + (d.castBoardBody || '') + '|' + (bCfg ? JSON.stringify(bCfg) : ''))
          : (castKind + '|' + normalizedTarget + '|' + directTarget);
        if (currentCastKey !== nextKey) {
          currentCastKey = nextKey;
          startCastMedia(castKind, target, directTarget, !!d.castIsHls, d.castTitle || '', d.castBoardTitle || '', d.castBoardBody || '', bCfg);
        }
        if (d.castTitle && castKind !== 'TEXT') {
          titleToast.textContent = d.castTitle;
          titleToast.style.display = 'block';
        } else {
          titleToast.style.display = 'none';
        }
        statusLabel.textContent = castKind === 'VIDEO' ? 'CASTING' : castKind;
        statusBadge.className = 'hud-pill casting';
        updateHudMeta();
        showHudTemporarily();
      } else {
        if (currentMode !== 'IDLE') {
          currentMode = 'IDLE';
          currentCastUrl = '';
          currentCastKey = '';
          currentCastProxyUrl = '';
          currentCastDirectUrl = '';
          stopWebRtc();
          stopOffloadLoop();
          stopAudioHttpFallback();
          screenFeed.style.display = 'none';
          screenFeed.removeAttribute('src');
          hideAllCastMedia(false);
          if (!pinLocked) standby.style.display = 'flex';
          unmuteOverlay.style.display = 'none';
          titleToast.style.display = 'none';
          showHudTemporarily();
        }
        statusLabel.textContent = 'IDLE';
        statusBadge.className = 'hud-pill';
        updateHudMeta();
      }
    }

    async function handleMessage(msg) {
      if (msg.type === 'command') {
        const el = getActiveMediaEl();
        if (msg.action === 'play') el.play().catch(() => {});
        else if (msg.action === 'pause') el.pause();
        else if (msg.action === 'stop') { el.pause(); el.currentTime = 0; }
        else if (msg.action === 'seek' && typeof msg.position === 'number') el.currentTime = Math.max(0, msg.position);
        else if (msg.action === 'volume' && typeof msg.volume === 'number') {
          const v = Math.max(0, Math.min(1, msg.volume));
          castVideo.volume = v;
          castAudio.volume = v;
        } else if (msg.action === 'mute') {
          castVideo.muted = !!msg.muted;
          castAudio.muted = !!msg.muted;
        } else if (msg.action === 'speed' && typeof msg.speed === 'number') {
          applyLoopAndSpeed(castLoop, msg.speed);
        } else if (msg.action === 'loop') {
          applyLoopAndSpeed(!!msg.loop, castSpeed);
        }
      } else if (msg.type === 'state') {
        applyState(msg);
      } else if (msg.type === 'rtc_answer' && rtcPc && msg.sdp) {
        try {
          await rtcPc.setRemoteDescription({ type: 'answer', sdp: msg.sdp });
        } catch (e) {}
      } else if (msg.type === 'rtc_ice' && rtcPc && msg.candidate) {
        try {
          await rtcPc.addIceCandidate(msg.candidate);
        } catch (e) {}
      } else if (msg.type === 'pong' && typeof msg.ts === 'number') {
        rttMs = Math.max(1, Date.now() - msg.ts);
        updateHudMeta();
      } else if (msg.type === 'failover' && msg.streamUrl) {
        titleToast.textContent = 'Switched to backup stream';
        titleToast.style.display = 'block';
        startCastVideo(msg.streamUrl, msg.directUrl || '', !!msg.isHls);
      }
    }

    function scheduleReconnect() {
      if (reconnectTimer || pinLocked) return;
      reconnectAttempt++;
      const delayMs = Math.min(8000, 900 * Math.pow(2, Math.min(reconnectAttempt - 1, 3)));
      if (currentMode !== 'IDLE') {
        if (!disconnectGraceStart) disconnectGraceStart = Date.now();
        showBanner('Reconnecting (#' + reconnectAttempt + ')…');
        statusLabel.textContent = 'RECONNECTING';
        statusBadge.className = 'hud-pill reconnecting';
        if (audioEnabled) startAudioHttpFallback();
      }
      reconnectTimer = setTimeout(() => {
        reconnectTimer = null;
        connectWs();
      }, delayMs);
    }

    function connectWs() {
      if (pinLocked) return;
      const proto = location.protocol === 'https:' ? 'wss://' : 'ws://';
      const reFlag = wsConnectedOnce ? '&re=1' : '';
      const url = proto + location.host + '/ws?cid=' + encodeURIComponent(clientId)
        + '&dc=' + deviceClass + '&name=' + encodeURIComponent(clientName) + reFlag + tokParam('&');
      try {
        ws = new WebSocket(url);
        ws.binaryType = 'arraybuffer';
        ws.onopen = () => {
          wsConnectedOnce = true;
          reconnectAttempt = 0;
          disconnectGraceStart = 0;
          stopAudioHttpFallback();
          showBanner('');
          sendWsJson({
            type: 'hello',
            deviceClass: deviceClass,
            name: clientName,
            transport: activeTransport === 'WEBRTC' ? 'WebRTC' : 'MJPEG'
          });
          sendWsJson({ type: 'ping', ts: Date.now(), rtt: rttMs || -1 });
          if (currentMode === 'LIVE' && activeTransport === 'WEBRTC' && (!rtcPc || rtcPc.iceConnectionState === 'closed')) {
            startWebRtc();
          }
        };
        ws.onmessage = (ev) => {
          if (ev.data instanceof ArrayBuffer) {
            playHeaderedPcm(ev.data);
            return;
          }
          try { handleMessage(JSON.parse(ev.data)); } catch (e) {}
        };
        ws.onclose = (ev) => {
          rxLog('WARN', 'WS', 'closed code=' + (ev ? ev.code : '?') + ' reason=' + (ev && ev.reason ? ev.reason : 'none'));
          scheduleReconnect();
        };
        ws.onerror = () => {
          rxLog('WARN', 'WS', 'socket error');
          try { ws.close(); } catch (e) {}
        };
      } catch (e) {
        scheduleReconnect();
      }
    }

    async function pollStatus() {
      try {
        const res = await fetch('/api/status' + tokParam('?'), { cache: 'no-store' });
        if (res.ok) {
          const d = await res.json();
          if (d.pinRequired && !sessionToken) {
            pinLocked = true;
            showPinGate('');
            return;
          }
          applyState(d);
        }
      } catch (e) {
        if (currentMode !== 'IDLE') {
          if (!disconnectGraceStart) disconnectGraceStart = Date.now();
          const elapsedSec = Math.floor((Date.now() - disconnectGraceStart) / 1000);
          if (elapsedSec > graceWindowSec) {
            currentMode = 'IDLE';
            stopWebRtc();
            stopOffloadLoop();
            stopAudioHttpFallback();
            showBanner('');
            screenFeed.style.display = 'none';
            hideAllCastMedia(false);
            if (!pinLocked) standby.style.display = 'flex';
            statusLabel.textContent = 'IDLE';
            statusBadge.className = 'hud-pill';
          }
        }
      }
    }

    function startSession() {
      if (started) { connectWs(); pollStatus(); return; }
      started = true;
      connectWs();
      pollStatus();
      setInterval(pollStatus, 2500);
      setInterval(() => {
        sendWsJson({ type: 'ping', ts: Date.now(), rtt: rttMs || -1 });
        // Audio watchdog: if live & audio enabled & WS stopped delivering PCM > 2.5s, switch on /audio.pcm
        if (currentMode === 'LIVE' && audioEnabled && Date.now() - lastAudioPktAt > 2500) {
          if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume().catch(() => {});
          startAudioHttpFallback();
        }
        if (currentMode === 'CASTING' && (currentCastKind === 'VIDEO' || currentCastKind === 'AUDIO')) {
          const el = getActiveMediaEl();
          if (!isNaN(el.duration) && el.duration > 0) {
            sendWsJson({
              type: 'progress',
              position: Math.floor(el.currentTime || 0),
              duration: Math.floor(el.duration || 0),
              paused: el.paused
            });
          }
        }
      }, 3000);
    }

    if (pinLocked && !sessionToken) {
      showPinGate('');
    } else {
      startSession();
      requestWakeLock();
    }
    document.addEventListener('visibilitychange', () => {
      if (!document.hidden && !pinLocked) requestWakeLock();
    });
  </script>
</body>
</html>
    """.trimIndent()
}
