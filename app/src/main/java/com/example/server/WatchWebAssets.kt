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

    fun buildFaviconSvg(palette: com.example.ui.theme.LanCastThemePalette = com.example.ui.theme.LanCastThemePalette.DEFAULT): String =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><g transform="translate(50 50) scale(1.22) translate(-50 -50)"><rect x="16.6" y="23.2" width="66.8" height="53.5" rx="11.3" fill="none" stroke="${palette.primary}" stroke-width="6.6"/><circle cx="65" cy="41" r="6.6" fill="${palette.primary}"/><path d="M16.4 49.9A26.8 26.8 0 0 1 43.2 76.7M16.4 63.2A13.5 13.5 0 0 1 29.9 76.7" fill="none" stroke="${palette.secondary}" stroke-width="6.4" stroke-linecap="round"/></g></svg>"""

    val FAVICON_SVG: String get() = buildFaviconSvg()

    private const val LOGO_SVG_TAG =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" style="width:100%;height:100%;display:block" aria-label="LanCast"><g transform="translate(50 50) scale(1.22) translate(-50 -50)"><rect x="16.6" y="23.2" width="66.8" height="53.5" rx="11.3" fill="none" stroke="var(--accent)" stroke-width="6.6"/><circle cx="65" cy="41" r="6.6" fill="var(--accent)"/><path d="M16.4 49.9A26.8 26.8 0 0 1 43.2 76.7M16.4 63.2A13.5 13.5 0 0 1 29.9 76.7" fill="none" stroke="var(--accent2)" stroke-width="6.4" stroke-linecap="round"/></g></svg>"""

    private const val LOCAL_FONT_FACES_CSS = """
    @font-face {
      font-family: 'Space Grotesk';
      src: url('/fonts/space_grotesk.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'Inter';
      src: url('/fonts/inter.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'JetBrains Mono';
      src: url('/fonts/jetbrains_mono.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'Outfit';
      src: url('/fonts/outfit.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'Plus Jakarta Sans';
      src: url('/fonts/plus_jakarta_sans.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'Playfair Display';
      src: url('/fonts/playfair_display.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'Pacifico';
      src: url('/fonts/pacifico.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'Bebas Neue';
      src: url('/fonts/bebas_neue.ttf') format('truetype');
      font-style: normal;
      font-display: swap;
    }
    """

    private fun paletteRootCss(p: com.example.ui.theme.LanCastThemePalette): String {
        val surfaceRgba = com.example.ui.theme.LanCastThemePalette.hexToRgba(p.surface, 0.92f)
        val surface2Rgba = com.example.ui.theme.LanCastThemePalette.hexToRgba(p.surfaceHigh, 0.92f)
        val borderRgba = com.example.ui.theme.LanCastThemePalette.hexToRgba(p.primary, 0.30f)
        val glowHex = com.example.ui.theme.LanCastThemePalette.mixHex(p.primary, p.background, if (p.isDark) 0.22f else 0.16f)
        val accentShadow = com.example.ui.theme.LanCastThemePalette.hexToRgba(p.primary, 0.30f)
        val accentShadowSoft = com.example.ui.theme.LanCastThemePalette.hexToRgba(p.primary, 0.26f)
        return """
      --bg: ${p.background};
      --surface: $surfaceRgba;
      --surface2: $surface2Rgba;
      --border: $borderRgba;
      --accent: ${p.primary};
      --accent2: ${p.secondary};
      --on-accent: ${p.onPrimary};
      --text: ${p.text};
      --muted: ${p.muted};
      --bg-glow: $glowHex;
      --accent-shadow: $accentShadow;
      --accent-shadow-soft: $accentShadowSoft;
        """.trimIndent()
    }

    fun buildStudioHomeHtml(
        localIp: String,
        port: Int,
        syncCode: String,
        pinRequired: Boolean,
        palette: com.example.ui.theme.LanCastThemePalette = com.example.ui.theme.LanCastThemePalette.DEFAULT,
    ): String = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>LanCast</title>
  <link id="dynamicFavicon" rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <link rel="apple-touch-icon" href="/favicon.svg" />
  <meta name="theme-color" content="${palette.surface}" />
  <style>
$LOCAL_FONT_FACES_CSS
    :root {
${paletteRootCss(palette)}
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: radial-gradient(circle at 20% 15%, var(--bg-glow) 0%, var(--bg) 62%, var(--bg) 100%);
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
      box-shadow: 0 24px 64px rgba(0, 0, 0, ${if (palette.isDark) "0.52" else "0.14"});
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
      border: 1px solid var(--border);
      color: var(--muted);
    }
    .badge.live { background: rgba(255, 45, 85, 0.2); border-color: rgba(255, 45, 85, 0.55); color: ${if (palette.isDark) "#FFD0DA" else "#9F1239"}; }
    .badge.casting { background: rgba(56, 189, 248, 0.2); border-color: rgba(56, 189, 248, 0.55); color: ${if (palette.isDark) "#CFF0FF" else "#075985"}; }
    .dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
    p { color: var(--muted); font-size: 14px; line-height: 1.5; margin-bottom: 18px; }
    .meta {
      background: var(--surface2);
      border: 1px solid var(--border);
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
      background: linear-gradient(135deg, var(--accent) 0%, var(--accent2) 100%);
      color: var(--on-accent);
      text-decoration: none;
      font-weight: 800;
      font-size: 15px;
      box-shadow: 0 10px 26px var(--accent-shadow);
    }
    .btn:hover { filter: brightness(1.06); }
  </style>
</head>
<body>
  <div class="card">
    <div class="top">
      <div class="brand">
        <div class="brand-mark">$LOGO_SVG_TAG</div>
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
    <div style="display:flex;justify-content:center;padding:10px 0 4px;">
      <img src="/api/pair-qr.svg" alt="LanCast Pairing QR Code" width="148" height="148" style="border-radius:12px;background:#fff;padding:6px;" />
    </div>
    <a class="btn" href="/watch">Open TV Page (/watch)</a>
  </div>
  <script>
    function _parseHex(h) {
      const r = String(h || '').trim().replace('#', '');
      const f = r.length === 3 ? r.split('').map(c => c + c).join('') : r;
      if (f.length !== 6) return null;
      const n = parseInt(f, 16);
      return isNaN(n) ? null : [(n >> 16) & 255, (n >> 8) & 255, n & 255];
    }
    function _hexRgba(h, a) {
      const rgb = _parseHex(h);
      return rgb ? ('rgba(' + rgb[0] + ',' + rgb[1] + ',' + rgb[2] + ',' + a + ')') : null;
    }
    function _mixHex(h1, h2, w) {
      const a = _parseHex(h1), b = _parseHex(h2);
      if (!a || !b) return h2 || h1;
      const p = (x, y) => Math.max(0, Math.min(255, Math.round(x * w + y * (1 - w)))).toString(16).padStart(2, '0');
      return '#' + p(a[0], b[0]) + p(a[1], b[1]) + p(a[2], b[2]);
    }
    function applyHomeTheme(p) {
      if (!p || !p.primary) return;
      const root = document.documentElement.style;
      root.setProperty('--accent', p.primary);
      if (p.secondary) root.setProperty('--accent2', p.secondary);
      if (p.onPrimary) root.setProperty('--on-accent', p.onPrimary);
      if (p.background) root.setProperty('--bg', p.background);
      if (p.surface) root.setProperty('--surface', _hexRgba(p.surface, 0.92) || p.surface);
      if (p.surfaceHigh) root.setProperty('--surface2', _hexRgba(p.surfaceHigh, 0.92) || p.surfaceHigh);
      if (p.text) root.setProperty('--text', p.text);
      if (p.muted) root.setProperty('--muted', p.muted);
      const bdr = _hexRgba(p.primary, 0.30);
      if (bdr) root.setProperty('--border', bdr);
      if (p.background) root.setProperty('--bg-glow', _mixHex(p.primary, p.background, p.isDark === false ? 0.16 : 0.22));
      const sh = _hexRgba(p.primary, 0.30);
      if (sh) root.setProperty('--accent-shadow', sh);
      const tc = document.querySelector('meta[name="theme-color"]');
      if (tc && p.surface) tc.setAttribute('content', p.surface);
      const fav = document.getElementById('dynamicFavicon');
      if (fav) {
        const s1 = encodeURIComponent(p.primary);
        const s2 = encodeURIComponent(p.secondary || p.primary);
        fav.href = "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 100 100'%3E%3Cg transform='translate(50 50) scale(1.22) translate(-50 -50)'%3E%3Crect x='16.6' y='23.2' width='66.8' height='53.5' rx='11.3' fill='none' stroke='" + s1 + "' stroke-width='6.6'/%3E%3Ccircle cx='65' cy='41' r='6.6' fill='" + s1 + "'/%3E%3Cpath d='M16.4 49.9A26.8 26.8 0 0 1 43.2 76.7M16.4 63.2A13.5 13.5 0 0 1 29.9 76.7' fill='none' stroke='" + s2 + "' stroke-width='6.4' stroke-linecap='round'/%3E%3C/g%3E%3C/svg%3E";
      }
    }
    async function poll() {
      try {
        const res = await fetch('/api/status', { cache: 'no-store' });
        const d = await res.json();
        document.getElementById('statusText').textContent = d.status || 'IDLE';
        if (d.syncCode) document.getElementById('syncCode').textContent = d.syncCode;
        if (d.themePalette) applyHomeTheme(d.themePalette);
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

    fun buildWatchReceiverHtml(
        pinRequired: Boolean,
        palette: com.example.ui.theme.LanCastThemePalette = com.example.ui.theme.LanCastThemePalette.DEFAULT,
    ): String = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>LanCast Receiver</title>
  <link id="dynamicFavicon" rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <link rel="apple-touch-icon" href="/favicon.svg" />
  <meta name="theme-color" content="${palette.surface}" />
  <style>
$LOCAL_FONT_FACES_CSS
    :root {
${paletteRootCss(palette)}
      --blue: #38BDF8;
      --red: #FF2D55;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    html, body {
      width: 100%; height: 100%;
      background: var(--bg);
      color: var(--text);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      overflow: hidden;
      user-select: none;
      -webkit-text-size-adjust: 100%;
      text-size-adjust: 100%;
    }
    #stage {
      position: relative;
      width: 100vw;
      height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      background: radial-gradient(circle at 50% 42%, var(--bg-glow) 0%, var(--bg) 62%, var(--bg) 100%);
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
      background: var(--surface2);
      border: 1.5px solid var(--accent);
      box-shadow: 0 10px 30px var(--accent-shadow-soft);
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
${BoardReceiverAssets.BOARD_CSS}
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
    #castYoutubeWrap {
      position: absolute;
      inset: 0;
      z-index: 10;
      width: 100%;
      height: 100%;
      background: #000;
      display: none;
    }
    #castYoutubeFrame {
      width: 100%;
      height: 100%;
      border: none;
      display: block;
      background: #000;
    }
    #castWebFrame {
      position: absolute;
      inset: 0;
      z-index: 10;
      width: 100%;
      height: 100%;
      border: none;
      background: #fff;
      display: none;
    }
    #castLinkNotice {
      position: fixed;
      top: 50%;
      left: 50%;
      transform: translate(-50%, -50%);
      z-index: 28;
      display: none;
      flex-direction: column;
      gap: 8px;
      width: min(90vw, 480px);
      padding: 20px 24px;
      border-radius: 20px;
      background: var(--surface);
      border: 1px solid var(--border);
      color: var(--text);
      text-align: center;
      box-shadow: 0 20px 54px rgba(0, 0, 0, 0.55);
    }
    #castLinkNotice .notice-title {
      font-size: 17px;
      font-weight: 700;
      line-height: 1.3;
    }
    #castLinkNotice .notice-body {
      font-size: 13.5px;
      line-height: 1.45;
      color: var(--muted);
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
      background: linear-gradient(135deg, var(--accent) 0%, var(--accent2) 100%);
      color: var(--on-accent);
      font-size: 15px;
      font-weight: 800;
      cursor: pointer;
    }
    body.ui-idle { cursor: none; }
    #hud {
      position: fixed;
      top: 14px; left: 14px;
      display: flex;
      align-items: center;
      z-index: 20;
      transition: opacity 0.4s ease, transform 0.4s ease, visibility 0.4s ease;
      pointer-events: none;
    }
    #hud > * { pointer-events: auto; }
    #controlsBar {
      position: fixed;
      top: 14px; right: 14px;
      display: flex;
      align-items: center;
      gap: 7px;
      z-index: 21;
      transition: opacity 0.4s ease, transform 0.4s ease, visibility 0.4s ease;
      pointer-events: none;
    }
    #controlsBar > * { pointer-events: auto; }
    body.ui-idle #hud,
    body.ui-idle #controlsBar {
      opacity: 0;
      transform: translateY(-10px);
      visibility: hidden;
      pointer-events: none;
    }
    body.ui-idle #hud > *,
    body.ui-idle #controlsBar > * {
      pointer-events: none;
    }
    body.ui-idle #titleToast {
      opacity: 0;
      visibility: hidden;
      pointer-events: none;
    }
    .hud-pill {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      height: 38px;
      padding: 0 13px;
      border-radius: 999px;
      background: var(--surface);
      border: 1px solid var(--border);
      font-size: 11px;
      font-weight: 700;
      letter-spacing: 0.06em;
      white-space: nowrap;
    }
    .dot { width: 7px; height: 7px; border-radius: 50%; background: var(--muted); flex-shrink: 0; }
    .live .dot { background: var(--red); }
    .casting .dot { background: var(--blue); }
    .reconnecting .dot { background: var(--accent); }
    .hud-btn {
      position: relative;
      cursor: pointer;
      color: var(--text);
      font-size: 12px;
      font-weight: 700;
      width: 38px;
      height: 38px;
      padding: 0;
      border-radius: 50%;
      flex-shrink: 0;
      background: var(--surface);
      border: 1px solid var(--border);
      display: inline-flex;
      align-items: center;
      justify-content: center;
      transition: border-color 0.15s ease, color 0.15s ease, background-color 0.15s ease;
      white-space: nowrap;
    }
    .hud-btn:hover, .hud-btn.active, .hud-btn:focus-visible {
      border-color: var(--accent);
      color: var(--accent);
    }
    .hud-btn .btn-ico {
      width: 16px;
      height: 16px;
      flex-shrink: 0;
      display: block;
    }
    .hud-btn .btn-lbl {
      position: absolute;
      top: calc(100% + 8px);
      left: 50%;
      transform: translateX(-50%) translateY(-4px);
      padding: 5px 9px;
      border-radius: 8px;
      background: var(--surface);
      border: 1px solid var(--border);
      color: var(--text);
      font-size: 11px;
      font-weight: 600;
      white-space: nowrap;
      opacity: 0;
      visibility: hidden;
      pointer-events: none;
      z-index: 30;
      transition: opacity 0.15s ease, transform 0.15s ease, visibility 0.15s ease;
    }
    .hud-btn:last-child .btn-lbl,
    .hud-btn.lbl-right .btn-lbl {
      left: auto;
      right: 0;
      transform: translateY(-4px);
    }
    @media (hover: hover) and (pointer: fine) {
      .hud-btn:hover .btn-lbl {
        opacity: 1;
        visibility: visible;
        transform: translateX(-50%) translateY(0);
      }
      .hud-btn:last-child:hover .btn-lbl,
      .hud-btn.lbl-right:hover .btn-lbl {
        transform: translateY(0);
      }
    }
    .hud-btn:focus-visible .btn-lbl,
    .hud-btn.force-lbl .btn-lbl {
      opacity: 1;
      visibility: visible;
      transform: translateX(-50%) translateY(0);
    }
    .hud-btn:last-child:focus-visible .btn-lbl,
    .hud-btn.lbl-right:focus-visible .btn-lbl,
    .hud-btn:last-child.force-lbl .btn-lbl,
    .hud-btn.lbl-right.force-lbl .btn-lbl {
      transform: translateY(0);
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
      background: linear-gradient(135deg, var(--accent) 0%, var(--accent2) 100%);
      color: var(--on-accent);
      font-size: 14px;
      font-weight: 800;
      cursor: pointer;
      border: none;
      box-shadow: 0 10px 26px var(--accent-shadow);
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
    <audio id="castVideoAudio" preload="auto" style="display:none;"></audio>
    <img id="castImage" alt="Cast photo" />
    <div id="castAudioPanel">
      <div class="audio-disc">
        <svg width="36" height="36" viewBox="0 0 24 24" fill="var(--accent)">
          <path d="M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z"/>
        </svg>
      </div>
      <div class="audio-eq" aria-hidden="true"><span></span><span></span><span></span><span></span></div>
      <div id="castAudioTitle">Audio Track</div>
      <audio id="castAudio" controls autoplay preload="auto"></audio>
    </div>
${BoardReceiverAssets.BOARD_HTML_MARKUP}
    <iframe id="castPdfFrame" title="Cast document"></iframe>
    <a id="castPdfOpen" target="_blank" rel="noopener noreferrer">Open PDF in Tab</a>
    <div id="castYoutubeWrap">
      <iframe id="castYoutubeFrame" referrerpolicy="strict-origin-when-cross-origin" allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowfullscreen title="YouTube Player"></iframe>
    </div>
    <iframe id="castWebFrame" sandbox="allow-scripts allow-same-origin allow-forms allow-popups" referrerpolicy="strict-origin-when-cross-origin" title="Cast web page"></iframe>
    <div id="castLinkNotice" role="status" aria-live="polite">
      <div class="notice-title" id="castLinkNoticeTitle"></div>
      <div class="notice-body" id="castLinkNoticeBody"></div>
    </div>

    <div id="standby">
      <div class="mark">$LOGO_SVG_TAG</div>
      <h1>Waiting for stream</h1>
      <p class="sub" id="standbySub">Start mirroring or cast a video, photo, audio, PDF, or message from LanCast.</p>
      <div style="margin-top:14px;display:flex;flex-direction:column;align-items:center;gap:6px;">
        <img src="/api/pair-qr.svg" alt="Scan to pair this TV" width="136" height="136" style="border-radius:12px;background:#fff;padding:6px;" />
        <span style="font-size:12px;color:var(--muted);">Scan from LanCast on your phone to connect</span>
      </div>
    </div>

    <div id="privacyOverlay" style="display:none;position:fixed;inset:0;z-index:900;background:#0e1117;color:#eef2f7;flex-direction:column;align-items:center;justify-content:center;gap:12px;text-align:center;padding:24px;">
      <div style="font-size:28px;font-weight:700;">Stream paused for privacy</div>
      <div style="font-size:15px;color:#9aa4b2;">The host paused video and muted audio. It will return when resumed on the phone.</div>
    </div>

    <div id="laserDot" aria-hidden="true" style="display:none;position:fixed;width:20px;height:20px;border-radius:50%;background:radial-gradient(circle,#ff5252 0%,#ff1744 45%,rgba(255,23,68,0) 75%);box-shadow:0 0 14px 4px rgba(255,23,68,0.65);pointer-events:none;z-index:950;transform:translate(-50%,-50%);"></div>

    <div id="qaBanner" style="display:none;position:fixed;left:50%;bottom:36px;transform:translateX(-50%);max-width:min(900px,90vw);z-index:880;background:rgba(14,17,23,0.94);color:#fff;border:2px solid var(--accent,#6ee7b7);border-radius:18px;padding:18px 26px;box-shadow:0 16px 40px rgba(0,0,0,0.45);text-align:center;">
      <div id="qaBannerLabel" style="font-size:13px;letter-spacing:1.6px;text-transform:uppercase;color:var(--accent,#6ee7b7);font-weight:700;margin-bottom:6px;">Audience Question</div>
      <div id="qaBannerText" style="font-size:clamp(22px,3vw,36px);font-weight:700;line-height:1.25;"></div>
      <div id="qaBannerAuthor" style="font-size:16px;color:#9aa4b2;margin-top:8px;"></div>
    </div>

    <div id="pinGate">
      <div class="mark">$LOGO_SVG_TAG</div>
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
    </div>

    <div id="controlsBar" role="toolbar" aria-label="Receiver controls">
      <button class="hud-btn" id="audioToggleBtn" type="button" aria-label="Audio" title="Toggle audio (M)">
        <svg class="btn-ico" id="audioIco" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><line x1="23" y1="9" x2="17" y2="15"/><line x1="17" y1="9" x2="23" y2="15"/></svg>
        <span class="btn-lbl">Audio</span>
      </button>
      <button class="hud-btn" id="burnInBtn" type="button" style="display:none;" title="Shift static elements subtly to protect OLED screens">
        <svg class="btn-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
        <span class="btn-lbl">Guard</span>
      </button>
      <button class="hud-btn" id="fitBtn" type="button" title="Cycle Fit / Cover / Stretch (Z)">
        <svg class="btn-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect width="18" height="18" x="3" y="3" rx="2"/><path d="M9 3v18"/><path d="M15 3v18"/></svg>
        <span class="btn-lbl">Fit</span>
      </button>
      <button class="hud-btn" id="pipBtn" type="button" style="display:none;" title="Picture-in-Picture (P)">
        <svg class="btn-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="2" y="3" width="20" height="14" rx="2"/><rect x="12" y="9" width="8" height="6" rx="1"/></svg>
        <span class="btn-lbl">PiP</span>
      </button>
      <button class="hud-btn" id="snapBtn" type="button" title="Save snapshot frame">
        <svg class="btn-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"/><circle cx="12" cy="13" r="4"/></svg>
        <span class="btn-lbl">Snap</span>
      </button>
      <button class="hud-btn lbl-right" id="fsBtn" type="button" title="Fullscreen (F)">
        <svg class="btn-ico" id="fsIco" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 3H5a2 2 0 0 0-2 2v3"/><path d="M21 8V5a2 2 0 0 0-2-2h-3"/><path d="M3 16v3a2 2 0 0 0 2 2h3"/><path d="M16 21h3a2 2 0 0 0 2-2v-3"/></svg>
        <span class="btn-lbl">Fullscreen</span>
      </button>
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
    const castVideoAudio = document.getElementById('castVideoAudio');
    const castImage = document.getElementById('castImage');
    const castAudioPanel = document.getElementById('castAudioPanel');
    const castAudioTitle = document.getElementById('castAudioTitle');
    const castAudio = document.getElementById('castAudio');
    const castTextBoard = document.getElementById('castTextBoard');
    const castPdfFrame = document.getElementById('castPdfFrame');
    const castPdfOpen = document.getElementById('castPdfOpen');
    const castYoutubeWrap = document.getElementById('castYoutubeWrap');
    const castWebFrame = document.getElementById('castWebFrame');
    const castLinkNotice = document.getElementById('castLinkNotice');
    const castLinkNoticeTitle = document.getElementById('castLinkNoticeTitle');
    const castLinkNoticeBody = document.getElementById('castLinkNoticeBody');
    const DEFAULT_UNMUTE_TEXT = 'Tap to Enable Stereo Audio';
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
    let ytApiPromise = null;
    let ytPlayer = null;
    let ytPlayerReady = false;
    let ytSessionNonce = 0;
    let ytAutoplayTimer = null;
    let ytDesiredVolume = 0.8;
    let ytDesiredMuted = false;
    let currentWebPageUrl = '';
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
    let currentCastIsHls = false;
    let currentCastAudioUrl = '';
    let currentCastDirectAudioUrl = '';
    let currentCastAudioFallbackTried = false;
    let castFallbackTried = false;
    let castFrameWatchTimer = null;
    let castSyncTimer = null;
    let hlsInstance = null;
    let hlsLoadPromise = null;
    let castHlsRes = '';
    let castHlsBitrateKbps = 0;
    let rtcConnectTimer = null;
    let rtcFrameWatchTimer = null;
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
      if ((url.includes('/api/proxy') || url.includes('/api/local') || url.includes('/api/slides')) && sessionToken && !/[?&]token=/.test(url)) {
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
      castVideoAudio.loop = castLoop;
      try { castVideo.playbackRate = castSpeed; } catch (e) {}
      try { castAudio.playbackRate = castSpeed; } catch (e) {}
      try { castVideoAudio.playbackRate = castSpeed; } catch (e) {}
    }

    function hasPairedAudio() {
      return !!(currentCastAudioUrl && currentMode === 'CASTING' && currentCastKind === 'VIDEO');
    }

    function stopCastVideoAudio() {
      if (castSyncTimer) { clearInterval(castSyncTimer); castSyncTimer = null; }
      castVideoAudio.pause();
      castVideoAudio.removeAttribute('src');
      currentCastAudioUrl = '';
      currentCastDirectAudioUrl = '';
      currentCastAudioFallbackTried = false;
    }

    function showLinkNotice(title, body) {
      if (!castLinkNotice) return;
      castLinkNoticeTitle.textContent = title || 'Playback Notice';
      castLinkNoticeBody.textContent = body || '';
      castLinkNotice.style.display = 'flex';
    }

    function hideLinkNotice() {
      if (!castLinkNotice) return;
      castLinkNotice.style.display = 'none';
      castLinkNoticeTitle.textContent = '';
      castLinkNoticeBody.textContent = '';
    }

    function ensureCleanYoutubeFrame() {
      const prev = document.getElementById('castYoutubeFrame');
      if (prev && prev.parentNode) prev.parentNode.removeChild(prev);
      const frame = document.createElement('iframe');
      frame.id = 'castYoutubeFrame';
      frame.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
      frame.setAttribute('allow', 'autoplay; encrypted-media; picture-in-picture; fullscreen');
      frame.setAttribute('allowfullscreen', '');
      frame.title = 'YouTube Player';
      castYoutubeWrap.appendChild(frame);
      return frame;
    }

    function stopYoutubePlayer() {
      ytSessionNonce++;
      if (ytAutoplayTimer) { clearTimeout(ytAutoplayTimer); ytAutoplayTimer = null; }
      ytPlayerReady = false;
      if (ytPlayer) {
        try { if (typeof ytPlayer.stopVideo === 'function') ytPlayer.stopVideo(); } catch (e) {}
        try { if (typeof ytPlayer.destroy === 'function') ytPlayer.destroy(); } catch (e) {}
        ytPlayer = null;
      }
      castYoutubeWrap.style.display = 'none';
      const existing = document.getElementById('castYoutubeFrame');
      if (existing) {
        try { existing.src = 'about:blank'; } catch (e) {}
      }
    }

    function hideAllCastMedia(keepImage) {
      destroyHls();
      stopCastVideoAudio();
      stopYoutubePlayer();
      hideLinkNotice();
      castHlsRes = '';
      castHlsBitrateKbps = 0;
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
      if (typeof stopBoardStudio === 'function') stopBoardStudio();
      castTextBoard.style.display = 'none';
      castPdfFrame.style.display = 'none';
      castPdfFrame.removeAttribute('src');
      castPdfOpen.style.display = 'none';
      castWebFrame.style.display = 'none';
      try { castWebFrame.src = 'about:blank'; } catch (e) { castWebFrame.removeAttribute('src'); }
      currentWebPageUrl = '';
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
      showHudTemporarily();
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

    const hudEl = document.getElementById('hud');
    const controlsBarEl = document.getElementById('controlsBar');
    let hudInteracting = false;
    let lastPointerType = 'mouse';
    let lastMoveX = -1;
    let lastMoveY = -1;
    function isPinGateHidden() {
      if (!pinGate) return true;
      return window.getComputedStyle(pinGate).display === 'none';
    }
    function scheduleHudFade() {
      if (hudTimer) { clearTimeout(hudTimer); hudTimer = null; }
      if (currentMode !== 'IDLE' && isPinGateHidden() && !hudInteracting) {
        hudTimer = setTimeout(() => {
          if (!hudInteracting && currentMode !== 'IDLE' && isPinGateHidden()) {
            document.body.classList.add('ui-idle');
          }
        }, 3000);
      }
    }
    function showHudTemporarily() {
      document.body.classList.remove('ui-idle');
      scheduleHudFade();
    }
    function isFocusVisible(el) {
      if (!el || !el.matches) return false;
      try { return el.matches(':focus-visible'); } catch (err) { return false; }
    }
    function onHudPointerMove(e) {
      if (e && e.pointerType) lastPointerType = e.pointerType;
      const x = (e && typeof e.clientX === 'number') ? e.clientX : -1;
      const y = (e && typeof e.clientY === 'number') ? e.clientY : -1;
      if (lastMoveX >= 0 && lastMoveY >= 0 && Math.abs(x - lastMoveX) < 4 && Math.abs(y - lastMoveY) < 4) {
        return;
      }
      lastMoveX = x;
      lastMoveY = y;
      showHudTemporarily();
    }
    function wireHudInteraction(el) {
      if (!el) return;
      el.addEventListener('mouseenter', () => {
        if (lastPointerType === 'touch') return;
        hudInteracting = true;
        if (hudTimer) { clearTimeout(hudTimer); hudTimer = null; }
      });
      el.addEventListener('mouseleave', () => { hudInteracting = false; scheduleHudFade(); });
      el.addEventListener('focusin', (e) => {
        if (!isFocusVisible(e.target)) return;
        hudInteracting = true;
        if (hudTimer) { clearTimeout(hudTimer); hudTimer = null; }
      });
      el.addEventListener('focusout', () => { hudInteracting = false; scheduleHudFade(); });
      el.addEventListener('click', (e) => {
        if (e.detail > 0 && e.target && e.target.closest) {
          const btn = e.target.closest('button');
          if (btn && btn.blur) btn.blur();
        }
        hudInteracting = false;
        showHudTemporarily();
      });
    }
    wireHudInteraction(hudEl);
    wireHudInteraction(controlsBarEl);
    document.addEventListener('pointerdown', (e) => {
      if (e && e.pointerType) lastPointerType = e.pointerType;
    }, { passive: true });
    document.addEventListener('pointermove', onHudPointerMove, { passive: true });
    document.addEventListener('mousemove', onHudPointerMove, { passive: true });
    document.addEventListener('keydown', showHudTemporarily);
    document.addEventListener('touchstart', () => {
      lastPointerType = 'touch';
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

    function syncAudioBtnUi() {
      if (!audioToggleBtn) return;
      audioToggleBtn.classList.toggle('active', audioEnabled);
      audioToggleBtn.setAttribute('aria-pressed', String(audioEnabled));
      const lbl = audioToggleBtn.querySelector('.btn-lbl');
      if (lbl) lbl.textContent = audioEnabled ? 'Mute' : 'Audio';
      const ico = document.getElementById('audioIco');
      if (ico) {
        ico.innerHTML = audioEnabled
          ? '<polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.54 8.46a5 5 0 0 1 0 7.07"/><path d="M19.07 4.93a10 10 0 0 1 0 14.14"/>'
          : '<polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><line x1="23" y1="9" x2="17" y2="15"/><line x1="17" y1="9" x2="23" y2="15"/>';
      }
    }

    function syncFsBtn() {
      if (!fsBtn) return;
      const isFs = !!(document.fullscreenElement || document.webkitFullscreenElement);
      fsBtn.setAttribute('aria-pressed', String(isFs));
      const lbl = fsBtn.querySelector('.btn-lbl');
      if (lbl) lbl.textContent = isFs ? 'Exit' : 'Fullscreen';
      const ico = document.getElementById('fsIco');
      if (ico) {
        ico.innerHTML = isFs
          ? '<path d="M8 3v3a2 2 0 0 1-2 2H3"/><path d="M21 8h-3a2 2 0 0 1-2-2V3"/><path d="M3 16h3a2 2 0 0 1 2 2v3"/><path d="M16 21v-3a2 2 0 0 1 2-2h3"/>'
          : '<path d="M8 3H5a2 2 0 0 0-2 2v3"/><path d="M21 8V5a2 2 0 0 0-2-2h-3"/><path d="M3 16v3a2 2 0 0 0 2 2h3"/><path d="M16 21h3a2 2 0 0 0 2-2v-3"/>';
      }
    }
    document.addEventListener('fullscreenchange', syncFsBtn);
    document.addEventListener('webkitfullscreenchange', syncFsBtn);

    function unlockAudio() {
      audioEnabled = true;
      ensureAudioGraph(audioSampleRate, false);
      castVideo.muted = hasPairedAudio();
      castVideoAudio.muted = false;
      castAudio.muted = false;
      if (currentMode === 'CASTING' && currentCastKind === 'VIDEO' && castVideo.style.display === 'block') {
        castVideo.play().catch(() => {});
        if (hasPairedAudio()) {
          syncPairedAudioPosition(true);
          castVideoAudio.play().catch(() => {});
        }
      }
      if (currentMode === 'CASTING' && currentCastKind === 'AUDIO' && castAudioPanel.style.display === 'flex') castAudio.play().catch(() => {});
      if (currentMode === 'CASTING' && currentCastKind === 'YOUTUBE' && ytPlayer && ytPlayerReady) {
        ytDesiredMuted = false;
        try {
          ytPlayer.unMute();
          ytPlayer.setVolume(Math.round(ytDesiredVolume * 100));
          ytPlayer.playVideo();
        } catch (e) {}
      }
      syncAudioBtnUi();
      unmuteOverlay.textContent = DEFAULT_UNMUTE_TEXT;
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
        castVideoAudio.muted = true;
        castAudio.muted = true;
        if (currentMode === 'CASTING' && currentCastKind === 'YOUTUBE' && ytPlayer && ytPlayerReady) {
          ytDesiredMuted = true;
          try { ytPlayer.mute(); } catch (e) {}
        }
        syncAudioBtnUi();
      }
    });
    fsBtn.addEventListener('click', () => {
      if (!document.fullscreenElement) document.documentElement.requestFullscreen?.().catch(() => {});
      else document.exitFullscreen?.().catch(() => {});
    });
    const burnInBtnEl = document.getElementById('burnInBtn');
    if (burnInBtnEl) burnInBtnEl.addEventListener('click', () => {
      if (typeof toggleBoardBurnInGuard === 'function') toggleBoardBurnInGuard();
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
      const lbl = fitBtn.querySelector('.btn-lbl');
      if (lbl) lbl.textContent = FIT_LABELS[fitIdx];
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
      if (rtcFrameWatchTimer) { clearTimeout(rtcFrameWatchTimer); rtcFrameWatchTimer = null; }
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
      let rtcFramesSeen = false;

      const markRtcFrameArrived = () => {
        if (rtcPc !== pc) return;
        if (rtcVideo.videoWidth > 0) {
          rtcFramesSeen = true;
          lastLiveFrameAt = Date.now();
          if (rtcFrameWatchTimer) { clearTimeout(rtcFrameWatchTimer); rtcFrameWatchTimer = null; }
          showBanner('');
        }
      };
      rtcVideo.onloadeddata = markRtcFrameArrived;
      rtcVideo.onplaying = markRtcFrameArrived;
      rtcVideo.onloadedmetadata = () => {
        if (rtcPc !== pc) return;
        markRtcFrameArrived();
        rtcVideo.play().catch(() => {});
      };

      const scheduleFrameWatch = () => {
        if (rtcFrameWatchTimer) clearTimeout(rtcFrameWatchTimer);
        rtcFrameWatchTimer = setTimeout(() => {
          if (rtcPc !== pc || currentMode !== 'LIVE' || activeTransport !== 'WEBRTC') return;
          if (!rtcFramesSeen && rtcVideo.videoWidth === 0) {
            rxLog('WARN', 'WEBRTC', 'ICE connected but 0 video frames decoded within 4s');
            if (transportPreference === 'WEBRTC_AUTO') {
              showBanner('WebRTC video stalled — switching to MJPEG');
              switchTransport('MJPEG');
            } else if (transportPreference === 'WEBRTC_ONLY') {
              showBanner('WebRTC connected — retrying video stream…');
              startWebRtc();
            }
          }
        }, 4000);
      };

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
        scheduleFrameWatch();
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
          scheduleFrameWatch();
        } else if (st === 'failed' || st === 'closed') {
          if (currentMode === 'LIVE' && transportPreference === 'WEBRTC_AUTO') {
            showBanner('Switching to MJPEG fallback for stability');
            switchTransport('MJPEG');
          } else if (st === 'failed' && currentMode === 'LIVE' && transportPreference === 'WEBRTC_ONLY') {
            showBanner('WebRTC connection lost — reconnecting…');
            setTimeout(() => {
              if (rtcPc === pc && currentMode === 'LIVE' && transportPreference === 'WEBRTC_ONLY') startWebRtc();
            }, 1500);
          }
        }
        updateHudMeta();
      };

      pc.onconnectionstatechange = () => {
        if (rtcPc !== pc) return;
        if (pc.connectionState === 'failed' && currentMode === 'LIVE') {
          if (transportPreference === 'WEBRTC_AUTO') {
            showBanner('Switching to MJPEG fallback for stability');
            switchTransport('MJPEG');
          } else if (transportPreference === 'WEBRTC_ONLY') {
            setTimeout(() => {
              if (rtcPc === pc && currentMode === 'LIVE' && transportPreference === 'WEBRTC_ONLY') startWebRtc();
            }, 1500);
          }
        }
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

    function destroyHls() {
      if (hlsInstance) {
        try { hlsInstance.destroy(); } catch (e) {}
        hlsInstance = null;
      }
    }

    function ensureHlsJs() {
      if (window.Hls) return Promise.resolve(window.Hls);
      if (hlsLoadPromise) return hlsLoadPromise;
      hlsLoadPromise = new Promise((resolve, reject) => {
        const s = document.createElement('script');
        s.src = '/js/hls.min.js';
        s.async = true;
        s.onload = () => (window.Hls ? resolve(window.Hls) : reject(new Error('Hls global missing')));
        s.onerror = () => { hlsLoadPromise = null; reject(new Error('Failed to load bundled hls.min.js')); };
        document.head.appendChild(s);
      });
      return hlsLoadPromise;
    }

    function syncPairedAudioPosition(forceSnap) {
      if (!hasPairedAudio() || castVideoAudio.readyState < 1) return;
      const vt = castVideo.currentTime || 0;
      const at = castVideoAudio.currentTime || 0;
      const diff = vt - at;
      const absDiff = Math.abs(diff);
      if (forceSnap || absDiff > 0.30) {
        try { castVideoAudio.currentTime = vt; } catch (e) {}
        try { castVideoAudio.playbackRate = castSpeed; } catch (e) {}
      } else if (absDiff > 0.08) {
        try {
          const nudge = diff > 0 ? 1.05 : 0.95;
          castVideoAudio.playbackRate = Math.max(0.5, Math.min(2.5, castSpeed * nudge));
        } catch (e) {}
      } else if (Math.abs((castVideoAudio.playbackRate || castSpeed) - castSpeed) > 0.01) {
        try { castVideoAudio.playbackRate = castSpeed; } catch (e) {}
      }
    }

    function startCastSyncLoop() {
      if (castSyncTimer) { clearInterval(castSyncTimer); castSyncTimer = null; }
      if (!hasPairedAudio()) return;
      castSyncTimer = setInterval(() => {
        if (!hasPairedAudio()) {
          clearInterval(castSyncTimer);
          castSyncTimer = null;
          return;
        }
        if (castVideo.paused) {
          if (!castVideoAudio.paused) castVideoAudio.pause();
          return;
        }
        if (castVideo.readyState >= 2 && castVideoAudio.paused && !castVideo.seeking) {
          syncPairedAudioPosition(true);
          castVideoAudio.play().catch(() => {});
        } else {
          syncPairedAudioPosition(false);
        }
      }, 400);
    }

    async function probeFailedVideoUrl(url) {
      if (!url) return '';
      try {
        const res = await fetch(url, { method: 'GET', headers: { 'Range': 'bytes=0-15' }, cache: 'no-store' });
        const ct = res.headers.get('content-type') || '?';
        rxLog('WARN', 'VIDEO', 'Error probe HTTP ' + res.status + ' ct=' + ct + ' url=' + url.slice(0, 100));
        return res.status === 200 || res.status === 206 ? ('ct=' + ct) : ('HTTP ' + res.status);
      } catch (e) {
        rxLog('WARN', 'VIDEO', 'Error probe blocked/network: ' + ((e && e.message) || e));
        return '';
      }
    }

    function tryCastFallbackOrReport(reason) {
      if (currentMode === 'CASTING' && !castFallbackTried && currentCastDirectUrl && currentCastDirectUrl !== currentCastUrl) {
        castFallbackTried = true;
        rxLog('WARN', 'CAST', 'Proxy failed (' + reason + '), trying direct URL fallback');
        showBanner('Retrying stream directly…');
        loadCastSource(currentCastDirectUrl, currentCastDirectUrl, currentCastIsHls, currentCastAudioUrl || currentCastDirectAudioUrl, currentCastDirectAudioUrl);
        return;
      }
      if (currentMode === 'CASTING' && !castFallbackTried && currentCastProxyUrl && currentCastProxyUrl !== currentCastUrl) {
        castFallbackTried = true;
        rxLog('WARN', 'CAST', 'Direct failed (' + reason + '), trying local proxy fallback');
        showBanner('Retrying via phone proxy…');
        loadCastSource(currentCastProxyUrl, currentCastDirectUrl, currentCastIsHls, currentCastAudioUrl || currentCastDirectAudioUrl, currentCastDirectAudioUrl);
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
    castVideo.addEventListener('loadedmetadata', () => {
      rxLog('INFO', 'VIDEO', 'loadedmetadata ' + castVideo.videoWidth + 'x' + castVideo.videoHeight + ' dur=' + Math.round(castVideo.duration || 0) + 's');
      updateHudMeta();
    });
    castVideo.addEventListener('canplay', () => rxLog('INFO', 'VIDEO', 'canplay rs=' + castVideo.readyState));
    castVideo.addEventListener('waiting', () => {
      rxLog('WARN', 'VIDEO', 'waiting/buffering t=' + Math.round(castVideo.currentTime || 0) + 's');
      if (hasPairedAudio() && !castVideoAudio.paused) castVideoAudio.pause();
    });
    castVideo.addEventListener('stalled', () => {
      rxLog('WARN', 'VIDEO', 'stalled ns=' + castVideo.networkState);
      if (hasPairedAudio() && !castVideoAudio.paused) castVideoAudio.pause();
    });
    castVideo.addEventListener('play', () => {
      if (hasPairedAudio()) {
        syncPairedAudioPosition(true);
        castVideoAudio.play().catch(() => { unmuteOverlay.style.display = 'flex'; });
      }
    });
    castVideo.addEventListener('pause', () => {
      if (hasPairedAudio() && !castVideoAudio.paused) castVideoAudio.pause();
    });
    castVideo.addEventListener('seeking', () => {
      if (hasPairedAudio()) syncPairedAudioPosition(true);
    });
    castVideo.addEventListener('seeked', () => {
      if (hasPairedAudio()) {
        syncPairedAudioPosition(true);
        if (!castVideo.paused) castVideoAudio.play().catch(() => {});
      }
    });
    castVideo.addEventListener('ratechange', () => {
      if (hasPairedAudio()) {
        try { castVideoAudio.playbackRate = castVideo.playbackRate || castSpeed; } catch (e) {}
      }
    });
    castVideo.addEventListener('volumechange', () => {
      if (hasPairedAudio()) {
        castVideoAudio.volume = castVideo.volume;
        if (!castVideo.muted && !audioEnabled) {
          unlockAudio();
        }
      }
    });
    castVideoAudio.addEventListener('error', () => {
      if (!hasPairedAudio()) return;
      rxLog('WARN', 'AUDIO', 'Paired audio error src=' + (currentCastAudioUrl || '').slice(0, 90));
      if (!currentCastAudioFallbackTried && currentCastDirectAudioUrl && currentCastDirectAudioUrl !== currentCastAudioUrl) {
        currentCastAudioFallbackTried = true;
        currentCastAudioUrl = currentCastDirectAudioUrl;
        castVideoAudio.src = currentCastDirectAudioUrl;
        castVideoAudio.muted = !audioEnabled;
        try { castVideoAudio.load(); } catch (e) {}
        syncPairedAudioPosition(true);
        if (!castVideo.paused) castVideoAudio.play().catch(() => {});
      }
    });
    castVideo.addEventListener('error', () => {
      if (hlsInstance) return; // hls.js manages MSE errors cleanly via Events.ERROR
      const me = castVideo.error;
      const code = me ? me.code : -1;
      const emsg = me && me.message ? me.message : '';
      const failedUrl = currentCastUrl;
      rxLog('ERROR', 'VIDEO', 'MediaError code=' + code + ' msg=' + emsg + ' rs=' + castVideo.readyState + ' ns=' + castVideo.networkState + ' src=' + (failedUrl || '').slice(0, 100));
      probeFailedVideoUrl(failedUrl).then((hint) => {
        if (currentCastUrl !== failedUrl || currentMode !== 'CASTING') return;
        const suffix = hint ? (' [' + hint + ']') : '';
        const label = castFallbackTried ? ('Playback failed (code ' + code + ')' + suffix) : ('Stream failed to decode (code ' + code + ')' + suffix + ' — trying backup');
        tryCastFallbackOrReport(label);
      });
    });
    castVideo.addEventListener('playing', () => {
      showBanner('');
      applyLoopAndSpeed(castLoop, castSpeed);
      updateHudMeta();
      rxLog('INFO', 'VIDEO', 'playing ' + castVideo.videoWidth + 'x' + castVideo.videoHeight + (hasPairedAudio() ? ' (paired MP4+AAC)' : ''));
      if (castFrameWatchTimer) { clearTimeout(castFrameWatchTimer); castFrameWatchTimer = null; }
      if (hasPairedAudio()) {
        castVideo.muted = true;
        castVideoAudio.muted = !audioEnabled;
        syncPairedAudioPosition(true);
        castVideoAudio.play().catch(() => { unmuteOverlay.style.display = 'flex'; });
      }
    });
    castVideo.addEventListener('ended', () => {
      if (hasPairedAudio()) castVideoAudio.pause();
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
            rxLog('INFO', 'VIDEO', 'Still loading slow stream, extending watchdog 4s');
            scheduleCastWatchdog(activeUrl, true);
            return;
          }
          tryCastFallbackOrReport('No video frames received — trying backup stream');
        }
      }, extended ? 4000 : 6500);
    }

    function loadCastSource(srcUrl, directUrl, looksHlsFlag, audioUrl, directAudioUrl) {
      if (castFrameWatchTimer) { clearTimeout(castFrameWatchTimer); castFrameWatchTimer = null; }
      destroyHls();
      if (castSyncTimer) { clearInterval(castSyncTimer); castSyncTimer = null; }
      castHlsRes = '';
      castHlsBitrateKbps = 0;

      const lower = (srcUrl || '').toLowerCase();
      const looksHls = !!looksHlsFlag || lower.includes('.m3u8');
      const nativeHls = castVideo.canPlayType('application/vnd.apple.mpegurl') !== '';
      const fullUrl = appendAuthToken(srcUrl);
      const fullAudioUrl = appendAuthToken(audioUrl || '');

      currentCastUrl = fullUrl;
      currentCastAudioUrl = fullAudioUrl;
      currentCastDirectAudioUrl = directAudioUrl || '';
      currentCastAudioFallbackTried = false;
      failReportedUrl = '';

      if (fullAudioUrl) {
        castVideo.muted = true;
        castVideoAudio.src = fullAudioUrl;
        castVideoAudio.volume = castVideo.volume;
        castVideoAudio.muted = !audioEnabled;
        try { castVideoAudio.load(); } catch (e) {}
        startCastSyncLoop();
      } else {
        castVideoAudio.pause();
        castVideoAudio.removeAttribute('src');
        castVideo.muted = !audioEnabled;
      }

      if (looksHls && !nativeHls) {
        rxLog('INFO', 'VIDEO', 'Loading offline hls.js for non-native HLS stream');
        let netRetries = 0;
        let mediaRetries = 0;
        ensureHlsJs().then((HlsLib) => {
          if (currentMode !== 'CASTING' || currentCastUrl !== fullUrl) return;
          if (!HlsLib || !HlsLib.isSupported()) {
            tryCastFallbackOrReport('Browser lacks HLS support — switching to MP4 backup');
            return;
          }
          hlsInstance = new HlsLib({ enableWorker: true, lowLatencyMode: false, maxBufferLength: 30, maxMaxBufferLength: 60 });
          hlsInstance.on(HlsLib.Events.LEVEL_SWITCHED, (_, data) => {
            if (!hlsInstance || !hlsInstance.levels) return;
            const lvl = hlsInstance.levels[data.level];
            if (lvl) {
              castHlsRes = lvl.height ? (lvl.height + 'p') : '';
              castHlsBitrateKbps = lvl.bitrate ? Math.round(lvl.bitrate / 1000) : 0;
              rxLog('INFO', 'HLS', 'Level ' + (lvl.height || '?') + 'p @ ' + castHlsBitrateKbps + 'kbps');
              updateHudMeta();
            }
          });
          hlsInstance.on(HlsLib.Events.ERROR, (_, data) => {
            if (!data || !data.fatal) return;
            if (data.type === HlsLib.ErrorTypes.NETWORK_ERROR && netRetries < 1) {
              netRetries++;
              rxLog('WARN', 'HLS', 'Network error (' + data.details + '), retrying startLoad()');
              hlsInstance.startLoad();
              return;
            }
            if (data.type === HlsLib.ErrorTypes.MEDIA_ERROR && mediaRetries < 1) {
              mediaRetries++;
              rxLog('WARN', 'HLS', 'Media error (' + data.details + '), calling recoverMediaError()');
              hlsInstance.recoverMediaError();
              return;
            }
            rxLog('ERROR', 'HLS', 'Fatal hls.js error type=' + data.type + ' details=' + data.details);
            destroyHls();
            tryCastFallbackOrReport('HLS playback failed (' + (data.details || data.type) + ')');
          });
          hlsInstance.loadSource(fullUrl);
          hlsInstance.attachMedia(castVideo);
          castVideo.play().then(() => {
            if (!audioEnabled) unmuteOverlay.style.display = 'flex';
          }).catch(() => {
            unmuteOverlay.style.display = 'flex';
          });
        }).catch(() => {
          tryCastFallbackOrReport('Could not load HLS decoder — switching to MP4 backup');
        });
        scheduleCastWatchdog(fullUrl, false);
        return;
      }

      castVideo.src = fullUrl;
      applyLoopAndSpeed(castLoop, castSpeed);
      try { castVideo.load(); } catch (e) {}

      castVideo.play().then(() => {
        if (!audioEnabled) unmuteOverlay.style.display = 'flex';
      }).catch(() => {
        unmuteOverlay.style.display = 'flex';
      });

      scheduleCastWatchdog(fullUrl, false);
    }

    function startCastVideo(url, directUrl, isHls, audioUrl, directAudioUrl) {
      const normalizedProxy = appendAuthToken(url || '');
      const normalizedAudioProxy = appendAuthToken(audioUrl || '');
      currentCastProxyUrl = normalizedProxy;
      currentCastDirectUrl = directUrl || '';
      currentCastIsHls = !!isHls;
      currentCastAudioFallbackTried = false;
      currentCastKey = 'VIDEO|' + normalizedProxy + '|' + currentCastDirectUrl + '|' + normalizedAudioProxy + '|' + (directAudioUrl || '');
      castFallbackTried = false;
      loadCastSource(normalizedProxy || currentCastDirectUrl, currentCastDirectUrl, currentCastIsHls, normalizedAudioProxy || (directAudioUrl || ''), directAudioUrl || '');
    }

${BoardReceiverAssets.buildBoardScript("appendAuthToken")}

    function loadYoutubeApi() {
      if (window.YT && typeof window.YT.Player === 'function') {
        return Promise.resolve(window.YT);
      }
      if (ytApiPromise) return ytApiPromise;
      ytApiPromise = new Promise((resolve, reject) => {
        const prevReady = window.onYouTubeIframeAPIReady;
        let done = false;
        const finish = (err) => {
          if (done) return;
          done = true;
          clearInterval(poll);
          clearTimeout(timer);
          if (window.YT && typeof window.YT.Player === 'function') resolve(window.YT);
          else {
            ytApiPromise = null;
            reject(err || new Error('YouTube IFrame API unavailable'));
          }
        };
        window.onYouTubeIframeAPIReady = function () {
          if (typeof prevReady === 'function') { try { prevReady(); } catch (e) {} }
          finish();
        };
        const poll = setInterval(() => {
          if (window.YT && typeof window.YT.Player === 'function') finish();
        }, 80);
        const timer = setTimeout(() => finish(new Error('YouTube API timed out')), 10000);
        const s = document.createElement('script');
        s.src = 'https://www.youtube.com/iframe_api';
        s.async = true;
        s.onerror = () => finish(new Error('Failed to load YouTube IFrame API'));
        document.head.appendChild(s);
      });
      return ytApiPromise;
    }

    let lastSubtitleUrl = '';
    let lastSubtitleEnabled = false;
    let lastSubtitleScale = 1.0;

    function applySubtitleState(subUrl, subLabel, subEnabled, subScale) {
      const url = subUrl ? appendAuthToken(subUrl) : '';
      const scale = Math.max(0.6, Math.min(2.0, Number(subScale) || 1.0));
      let styleEl = document.getElementById('lcSubStyle');
      if (!styleEl) {
        styleEl = document.createElement('style');
        styleEl.id = 'lcSubStyle';
        document.head.appendChild(styleEl);
      }
      styleEl.textContent = 'video::cue { font-size: ' + Math.round(scale * 100) + '%; background: rgba(0,0,0,0.72); color: #fff; }';
      if (url !== lastSubtitleUrl) {
        lastSubtitleUrl = url;
        castVideo.querySelectorAll('track[data-lancast="1"]').forEach(t => t.remove());
        if (url) {
          const track = document.createElement('track');
          track.setAttribute('data-lancast', '1');
          track.kind = 'subtitles';
          track.label = subLabel || 'Subtitles';
          track.src = url;
          track.default = !!subEnabled;
          castVideo.appendChild(track);
        }
      }
      lastSubtitleEnabled = !!subEnabled;
      lastSubtitleScale = scale;
      try {
        for (let i = 0; i < castVideo.textTracks.length; i++) {
          castVideo.textTracks[i].mode = lastSubtitleEnabled ? 'showing' : 'hidden';
        }
      } catch (e) {}
    }

    function buildYoutubeEmbedSrc(videoId, playlistId, startSeconds) {
      const params = ['enablejsapi=1', 'rel=0', 'playsinline=1', 'autoplay=1'];
      if (lastSubtitleEnabled) { params.push('cc_load_policy=1'); }
      if (playlistId) params.push('list=' + encodeURIComponent(playlistId));
      if (startSeconds > 0) params.push('start=' + Math.floor(startSeconds));
      if (location.origin && location.origin !== 'null' && /^https?:\/\//i.test(location.origin)) {
        params.push('origin=' + encodeURIComponent(location.origin));
      }
      const pathId = videoId ? encodeURIComponent(videoId) : 'videoseries';
      return 'https://www.youtube.com/embed/' + pathId + '?' + params.join('&');
    }

    function mapYoutubeError(code) {
      if (code === 101 || code === 150) {
        return 'This YouTube video cannot play inside an embedded player (restricted by the video owner).';
      }
      if (code === 153) {
        return 'YouTube rejected embedded playback for this video (error 153).';
      }
      if (code === 100) {
        return 'This YouTube video was removed or marked private.';
      }
      if (code === 2) {
        return 'Invalid YouTube video or playlist link.';
      }
      return 'YouTube player reported an error (code ' + code + ').';
    }

    function startYoutubeCast(videoId, playlistId, startSeconds) {
      hideAllCastMedia(false);
      unmuteOverlay.textContent = DEFAULT_UNMUTE_TEXT;
      unmuteOverlay.style.display = 'none';
      if (!videoId && !playlistId) {
        const msg = 'Could not read the YouTube video or playlist ID from that link.';
        showLinkNotice('YouTube Playback Unavailable', msg + ' Use Screen Mirroring on your phone instead.');
        sendWsJson({ type: 'yt_error', code: 2, message: msg });
        return;
      }
      const nonce = ++ytSessionNonce;
      const frame = ensureCleanYoutubeFrame();
      frame.src = buildYoutubeEmbedSrc(videoId, playlistId, startSeconds);
      castYoutubeWrap.style.display = 'block';

      loadYoutubeApi().then((YT) => {
        if (nonce !== ytSessionNonce || currentMode !== 'CASTING' || currentCastKind !== 'YOUTUBE') return;
        ytPlayerReady = false;
        ytPlayer = new YT.Player('castYoutubeFrame', {
          events: {
            onReady: (ev) => {
              if (nonce !== ytSessionNonce || currentMode !== 'CASTING' || currentCastKind !== 'YOUTUBE') return;
              ytPlayerReady = true;
              try {
                ev.target.setVolume(Math.round(ytDesiredVolume * 100));
                if (ytDesiredMuted) ev.target.mute();
                else ev.target.unMute();
                ev.target.playVideo();
              } catch (e) {}
              ytAutoplayTimer = setTimeout(() => {
                if (nonce !== ytSessionNonce || currentMode !== 'CASTING' || currentCastKind !== 'YOUTUBE') return;
                try {
                  const st = ev.target.getPlayerState ? ev.target.getPlayerState() : -1;
                  if (st === -1 || st === 2 || st === 5) {
                    ev.target.mute();
                    ytDesiredMuted = true;
                    ev.target.playVideo();
                    unmuteOverlay.textContent = 'Click to enable sound';
                    unmuteOverlay.style.display = 'flex';
                  } else if (ev.target.isMuted && ev.target.isMuted()) {
                    unmuteOverlay.textContent = 'Click to enable sound';
                    unmuteOverlay.style.display = 'flex';
                  }
                } catch (e) {}
              }, 850);
            },
            onStateChange: (ev) => {
              if (nonce !== ytSessionNonce || currentMode !== 'CASTING' || currentCastKind !== 'YOUTUBE') return;
              try {
                const dur = Number(ev.target.getDuration ? ev.target.getDuration() : 0);
                const pos = Number(ev.target.getCurrentTime ? ev.target.getCurrentTime() : 0);
                if (ev.data === 1) {
                  if (ev.target.isMuted && ev.target.isMuted()) {
                    unmuteOverlay.textContent = 'Click to enable sound';
                    unmuteOverlay.style.display = 'flex';
                  } else {
                    unmuteOverlay.style.display = 'none';
                  }
                }
                if (dur > 0) {
                  sendWsJson({
                    type: 'progress',
                    position: Math.floor(pos),
                    duration: Math.floor(dur),
                    paused: ev.data !== 1
                  });
                }
              } catch (e) {}
            },
            onError: (ev) => {
              if (nonce !== ytSessionNonce) return;
              const code = Number(ev && ev.data != null ? ev.data : 0);
              const plain = mapYoutubeError(code);
              showLinkNotice('YouTube Playback Unavailable', plain + ' Use Screen Mirroring on your phone instead.');
              sendWsJson({ type: 'yt_error', code: code, message: plain });
            }
          }
        });
      }).catch(() => {
        if (nonce !== ytSessionNonce) return;
        const plain = 'Could not load YouTube Player API. Try Screen Mirroring on your phone instead.';
        sendWsJson({ type: 'yt_error', code: 0, message: plain });
      });
    }

    function startWebPageCast(url) {
      hideAllCastMedia(false);
      unmuteOverlay.textContent = DEFAULT_UNMUTE_TEXT;
      unmuteOverlay.style.display = 'none';
      if (!url || !/^https?:\/\//i.test(url)) {
        showLinkNotice('Unsupported Link', 'Only http:// and https:// pages can be shown here.');
        return;
      }
      currentWebPageUrl = url;
      if (location.protocol === 'https:' && /^http:\/\//i.test(url)) {
        showLinkNotice(
          'HTTP Page Blocked on HTTPS Receiver',
          'This page uses http:// and cannot load inside an https:// receiver. Open your phone\u2019s http://.../watch link on the TV or use Screen Mirroring instead.'
        );
        return;
      }
      castWebFrame.src = url;
      castWebFrame.style.display = 'block';
    }

    function startCastMedia(kind, url, directUrl, isHls, title, boardTitle, boardBody, boardConfig, audioUrl, directAudioUrl, ytVideoId, ytPlaylistId, ytStartSec) {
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
      if (safeKind === 'YOUTUBE') {
        currentCastUrl = url || '';
        startYoutubeCast(ytVideoId || '', ytPlaylistId || '', Number(ytStartSec || 0));
        return;
      }
      if (safeKind === 'WEBPAGE') {
        currentCastUrl = url || '';
        startWebPageCast(url || '');
        return;
      }
      unmuteOverlay.textContent = DEFAULT_UNMUTE_TEXT;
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
      startCastVideo(url, directUrl, isHls, audioUrl, directAudioUrl);
    }

    function updateHudMeta(fps, bitrate) {
      const bits = [deviceClass];
      if (currentMode === 'LIVE') {
        bits.push(activeTransport);
        if (shouldUseOffload()) bits.push('UPSCALE');
        if (typeof fps === 'number') bits.push(fps + ' FPS');
        if (typeof bitrate === 'number') bits.push(bitrate.toFixed(1) + ' Mbps');
      } else if (currentMode === 'CASTING' && currentCastKind === 'VIDEO') {
        const resLabel = castVideo.videoHeight ? (castVideo.videoHeight + 'p') : castHlsRes;
        if (resLabel) bits.push(resLabel);
        if (currentCastIsHls) bits.push('HLS');
        else if (currentCastAudioUrl) bits.push('MP4+AAC');
        else if (currentCastUrl) bits.push('MP4');
        if (castHlsBitrateKbps > 0) bits.push(castHlsBitrateKbps + ' kbps');
      }
      if (rttMs !== null) bits.push(rttMs + 'ms');
      metaText.textContent = bits.length ? ' · ' + bits.join(' · ') : '';
    }

    function sendWsJson(obj) {
      if (ws && ws.readyState === WebSocket.OPEN) {
        try { ws.send(JSON.stringify(obj)); } catch (e) {}
      }
    }

    function _parseHexRgb(h) {
      const r = String(h || '').trim().replace('#', '');
      const f = r.length === 3 ? r.split('').map(c => c + c).join('') : r;
      if (f.length !== 6) return null;
      const n = parseInt(f, 16);
      return isNaN(n) ? null : [(n >> 16) & 255, (n >> 8) & 255, n & 255];
    }

    function _mixHex(h1, h2, w) {
      const a = _parseHexRgb(h1), b = _parseHexRgb(h2);
      if (!a || !b) return h2 || h1;
      const c = (x, y) => Math.max(0, Math.min(255, Math.round(x * w + y * (1 - w)))).toString(16).padStart(2, '0');
      return '#' + c(a[0], b[0]) + c(a[1], b[1]) + c(a[2], b[2]);
    }

    function applyThemePalette(p) {
      if (!p || !p.primary) return;
      const root = document.documentElement.style;
      root.setProperty('--accent', p.primary);
      if (p.secondary) root.setProperty('--accent2', p.secondary);
      if (p.onPrimary) root.setProperty('--on-accent', p.onPrimary);
      if (p.background) root.setProperty('--bg', p.background);
      if (p.surface) {
        const sRgb = _parseHexRgb(p.surface);
        root.setProperty('--surface', sRgb ? ('rgba(' + sRgb[0] + ',' + sRgb[1] + ',' + sRgb[2] + ',0.92)') : p.surface);
      }
      if (p.surfaceHigh) {
        const s2Rgb = _parseHexRgb(p.surfaceHigh);
        root.setProperty('--surface2', s2Rgb ? ('rgba(' + s2Rgb[0] + ',' + s2Rgb[1] + ',' + s2Rgb[2] + ',0.92)') : p.surfaceHigh);
      }
      if (p.text) root.setProperty('--text', p.text);
      if (p.muted) root.setProperty('--muted', p.muted);
      const pRgb = _parseHexRgb(p.primary);
      if (pRgb) {
        root.setProperty('--border', 'rgba(' + pRgb[0] + ',' + pRgb[1] + ',' + pRgb[2] + ',0.30)');
        root.setProperty('--accent-shadow', 'rgba(' + pRgb[0] + ',' + pRgb[1] + ',' + pRgb[2] + ',0.30)');
        root.setProperty('--accent-shadow-soft', 'rgba(' + pRgb[0] + ',' + pRgb[1] + ',' + pRgb[2] + ',0.26)');
      }
      const glowW = p.isDark === false ? 0.16 : 0.22;
      if (p.background) root.setProperty('--bg-glow', _mixHex(p.primary, p.background, glowW));
      const tc = document.querySelector('meta[name="theme-color"]');
      if (tc && p.surface) tc.setAttribute('content', p.surface);
      const fav = document.getElementById('dynamicFavicon');
      if (fav) {
        const s1 = encodeURIComponent(p.primary);
        const s2 = encodeURIComponent(p.secondary || p.primary);
        fav.href = "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 100 100'%3E%3Cg transform='translate(50 50) scale(1.22) translate(-50 -50)'%3E%3Crect x='16.6' y='23.2' width='66.8' height='53.5' rx='11.3' fill='none' stroke='" + s1 + "' stroke-width='6.6'/%3E%3Ccircle cx='65' cy='41' r='6.6' fill='" + s1 + "'/%3E%3Cpath d='M16.4 49.9A26.8 26.8 0 0 1 43.2 76.7M16.4 63.2A13.5 13.5 0 0 1 29.9 76.7' fill='none' stroke='" + s2 + "' stroke-width='6.4' stroke-linecap='round'/%3E%3C/g%3E%3C/svg%3E";
      }
    }

    function applyState(d) {
      if (d.themePalette) applyThemePalette(d.themePalette);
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
      const isPrivacyPaused = !!d.privacyPaused;
      const privEl = document.getElementById('privacyOverlay');
      if (privEl) privEl.style.display = (isLive && isPrivacyPaused) ? 'flex' : 'none';
      const qaEl = document.getElementById('qaBanner');
      if (qaEl) {
        const qt = (d.qaQuestionText || '').trim();
        if (qt) {
          document.getElementById('qaBannerText').textContent = qt;
          document.getElementById('qaBannerAuthor').textContent = d.qaQuestionAuthor ? ('— ' + d.qaQuestionAuthor) : '';
          qaEl.style.display = 'block';
        } else {
          qaEl.style.display = 'none';
        }
      }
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
          unmuteOverlay.textContent = DEFAULT_UNMUTE_TEXT;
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
        const modeChanged = currentMode !== 'CASTING';
        currentMode = 'CASTING';
        stopWebRtc();
        stopOffloadLoop();
        stopAudioHttpFallback();
        screenFeed.style.display = 'none';
        screenFeed.removeAttribute('src');
        standby.style.display = 'none';
        const target = d.castStreamUrl || '';
        const directTarget = d.castDirectUrl || '';
        const audioTarget = d.castAudioUrl || '';
        const directAudioTarget = d.castDirectAudioUrl || '';
        const normalizedTarget = (castKind === 'YOUTUBE' || castKind === 'WEBPAGE') ? target : appendAuthToken(target);
        const normalizedAudio = appendAuthToken(audioTarget);
        const bCfg = d.castBoardConfig || null;
        const nextKey = castKind === 'TEXT'
          ? ('TEXT|' + (d.castBoardTitle || '') + '|' + (d.castBoardBody || '') + '|' + (bCfg ? JSON.stringify(bCfg) : ''))
          : castKind === 'YOUTUBE'
          ? ('YOUTUBE|' + (d.youtubeVideoId || '') + '|' + (d.youtubePlaylistId || '') + '|' + (d.youtubeStartSec || 0) + '|' + target)
          : castKind === 'WEBPAGE'
          ? ('WEBPAGE|' + target + '|' + (d.castWebReloadNonce || 0))
          : (castKind + '|' + normalizedTarget + '|' + directTarget + '|' + normalizedAudio + '|' + directAudioTarget);
        if (currentCastKey !== nextKey) {
          currentCastKey = nextKey;
          startCastMedia(
            castKind,
            target,
            directTarget,
            !!d.castIsHls,
            d.castTitle || '',
            d.castBoardTitle || '',
            d.castBoardBody || '',
            bCfg,
            audioTarget,
            directAudioTarget,
            d.youtubeVideoId || '',
            d.youtubePlaylistId || '',
            d.youtubeStartSec || 0
          );
        }
        applySubtitleState(d.subtitleUrl || '', d.subtitleLabel || '', !!d.subtitleEnabled, d.subtitleScale || 1.0);
        if (d.castTitle && castKind !== 'TEXT') {
          titleToast.textContent = d.castTitle;
          titleToast.style.display = 'block';
        } else {
          titleToast.style.display = 'none';
        }
        statusLabel.textContent = castKind === 'VIDEO' ? 'CASTING' : castKind;
        statusBadge.className = 'hud-pill casting';
        updateHudMeta();
        if (modeChanged) showHudTemporarily();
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
          unmuteOverlay.textContent = DEFAULT_UNMUTE_TEXT;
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
        if (currentCastKind === 'WEBPAGE') {
          if (msg.action === 'reload' && currentWebPageUrl) {
            if (!(location.protocol === 'https:' && /^http:\/\//i.test(currentWebPageUrl))) {
              castWebFrame.src = currentWebPageUrl;
            }
          }
          return;
        }
        if (currentCastKind === 'YOUTUBE') {
          if (msg.action === 'volume' && typeof msg.volume === 'number') {
            ytDesiredVolume = Math.max(0, Math.min(1, msg.volume));
          } else if (msg.action === 'mute') {
            ytDesiredMuted = !!msg.muted;
          }
          if (ytPlayer && ytPlayerReady) {
            try {
              if (msg.action === 'play') ytPlayer.playVideo();
              else if (msg.action === 'pause') ytPlayer.pauseVideo();
              else if (msg.action === 'stop') ytPlayer.stopVideo();
              else if (msg.action === 'seek' && typeof msg.position === 'number') ytPlayer.seekTo(Math.max(0, msg.position), true);
              else if (msg.action === 'volume' && typeof msg.volume === 'number') {
                ytPlayer.setVolume(Math.round(ytDesiredVolume * 100));
                if (ytDesiredVolume > 0 && !ytDesiredMuted && ytPlayer.isMuted && ytPlayer.isMuted()) {
                  ytPlayer.unMute();
                  unmuteOverlay.style.display = 'none';
                }
              } else if (msg.action === 'mute') {
                if (ytDesiredMuted) ytPlayer.mute();
                else { ytPlayer.unMute(); unmuteOverlay.style.display = 'none'; }
              }
            } catch (e) {}
          }
          return;
        }
        const el = getActiveMediaEl();
        if (msg.action === 'play') {
          el.play().catch(() => {});
          if (hasPairedAudio()) { syncPairedAudioPosition(true); castVideoAudio.play().catch(() => {}); }
        } else if (msg.action === 'pause') {
          el.pause();
          if (hasPairedAudio()) castVideoAudio.pause();
        } else if (msg.action === 'stop') {
          el.pause(); el.currentTime = 0;
          if (hasPairedAudio()) { castVideoAudio.pause(); castVideoAudio.currentTime = 0; }
        } else if (msg.action === 'seek' && typeof msg.position === 'number') {
          const p = Math.max(0, msg.position);
          el.currentTime = p;
          if (hasPairedAudio()) { try { castVideoAudio.currentTime = p; } catch (e) {} }
        } else if (msg.action === 'volume' && typeof msg.volume === 'number') {
          const v = Math.max(0, Math.min(1, msg.volume));
          castVideo.volume = v;
          castVideoAudio.volume = v;
          castAudio.volume = v;
        } else if (msg.action === 'mute') {
          castVideo.muted = hasPairedAudio() ? true : !!msg.muted;
          castVideoAudio.muted = !!msg.muted;
          castAudio.muted = !!msg.muted;
        } else if (msg.action === 'speed' && typeof msg.speed === 'number') {
          applyLoopAndSpeed(castLoop, msg.speed);
        } else if (msg.action === 'loop') {
          applyLoopAndSpeed(!!msg.loop, castSpeed);
        }
      } else if (msg.type === 'state') {
        applyState(msg);
      } else if (msg.type === 'theme' && msg.palette) {
        applyThemePalette(msg.palette);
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
      } else if (msg.type === 'laser') {
        const dot = document.getElementById('laserDot');
        if (dot) {
          if (!msg.active) {
            dot.style.display = 'none';
          } else {
            const nx = Math.max(0, Math.min(1, Number(msg.x) || 0.5));
            const ny = Math.max(0, Math.min(1, Number(msg.y) || 0.5));
            const target = [rtcVideo, screenFeed, castVideo, castImage, boardFrame].find(el => el && el.style.display !== 'none' && el.getBoundingClientRect().width > 0);
            let left = nx * window.innerWidth;
            let top = ny * window.innerHeight;
            if (target) {
              const r = target.getBoundingClientRect();
              const natW = target.videoWidth || target.naturalWidth || 0;
              const natH = target.videoHeight || target.naturalHeight || 0;
              if (natW > 0 && natH > 0) {
                const arNat = natW / natH;
                const arBox = r.width / r.height;
                let rw = r.width, rh = r.height, ox = r.left, oy = r.top;
                if (arNat > arBox) { rh = r.width / arNat; oy = r.top + (r.height - rh) / 2; }
                else { rw = r.height * arNat; ox = r.left + (r.width - rw) / 2; }
                left = ox + nx * rw;
                top = oy + ny * rh;
              } else {
                left = r.left + nx * r.width;
                top = r.top + ny * r.height;
              }
            }
            dot.style.left = left + 'px';
            dot.style.top = top + 'px';
            dot.style.display = 'block';
          }
        }
      } else if (msg.type === 'failover' && msg.streamUrl) {
        titleToast.textContent = 'Switched to backup stream';
        titleToast.style.display = 'block';
        startCastVideo(msg.streamUrl, msg.directUrl || '', !!msg.isHls, msg.audioUrl || '', msg.directAudioUrl || '');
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
        } else if (currentMode === 'CASTING' && currentCastKind === 'YOUTUBE' && ytPlayer && ytPlayerReady) {
          try {
            const dur = Number(ytPlayer.getDuration ? ytPlayer.getDuration() : 0);
            const pos = Number(ytPlayer.getCurrentTime ? ytPlayer.getCurrentTime() : 0);
            const st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
            if (dur > 0) {
              sendWsJson({
                type: 'progress',
                position: Math.floor(pos),
                duration: Math.floor(dur),
                paused: st !== 1
              });
            }
          } catch (e) {}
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
