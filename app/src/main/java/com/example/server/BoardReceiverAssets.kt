package com.example.server

/**
 * Pure offline CSS + Vanilla JS renderer for LanCast Board Studio v2 schema.
 * Shared across the embedded /watch receiver, Netlify receiver, and exported single-file .html snapshots.
 * Zero external CDN dependencies — all fonts fall back cleanly to local system stacks and QR codes
 * render from precomputed matrix bits onto HTML5 Canvas.
 */
object BoardReceiverAssets {

    val BOARD_CSS: String = """
    #castTextBoard {
      position: absolute;
      inset: 0;
      z-index: 11;
      display: none;
      align-items: center;
      justify-content: center;
      background: #020806;
      overflow: hidden;
      user-select: text;
      --b-scale: 1;
      --b-accent: #01E1A4;
      --b-text: #ECFFF9;
      --b-muted: #8BE0C8;
    }
    #boardStage {
      position: relative;
      overflow: hidden;
      display: flex;
      align-items: center;
      justify-content: center;
      background: radial-gradient(circle at top, #084D3F 0%, #02100D 76%);
      box-shadow: 0 24px 80px rgba(0, 0, 0, 0.65);
    }
    #boardStage.safe-margin {
      border-radius: 10px;
    }
    #boardBgImage {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      object-fit: cover;
      display: none;
      pointer-events: none;
    }
    #boardBgScrim {
      position: absolute;
      inset: 0;
      background: #000;
      opacity: 0;
      display: none;
      pointer-events: none;
    }
    #boardLedOverlay {
      position: absolute;
      inset: 0;
      display: none;
      pointer-events: none;
      background-image: radial-gradient(rgba(255, 255, 255, 0.22) 1px, transparent 1px);
      background-size: 7px 7px;
      mix-blend-mode: overlay;
    }
    #boardGrainOverlay {
      position: absolute;
      inset: 0;
      display: none;
      pointer-events: none;
      background-repeat: repeat;
      background-size: 96px 96px;
      mix-blend-mode: soft-light;
    }
    #boardLayersWrap {
      position: absolute;
      inset: 0;
      transition: transform 1.6s cubic-bezier(0.22, 1, 0.36, 1);
    }
    .b-layer {
      position: absolute;
      transform: translate(-50%, -50%);
      box-sizing: border-box;
      max-width: 96%;
    }
    .b-shape {
      width: 100%;
      height: 100%;
      box-sizing: border-box;
    }
    .b-text-box {
      display: flex;
      flex-direction: column;
      justify-content: center;
      overflow-wrap: anywhere;
      word-break: break-word;
    }
    .b-marquee-wrap {
      width: 100%;
      overflow: hidden;
      white-space: nowrap;
      position: relative;
    }
    .b-marquee-track {
      display: inline-flex;
      white-space: nowrap;
      will-change: transform;
    }
    @keyframes bMarqueeLeft {
      0% { transform: translateX(0%); }
      100% { transform: translateX(-50%); }
    }
    @keyframes bMarqueeRight {
      0% { transform: translateX(-50%); }
      100% { transform: translateX(0%); }
    }
    .b-qr-card {
      display: inline-flex;
      flex-direction: column;
      align-items: center;
      gap: calc(10px * var(--b-scale));
      padding: calc(14px * var(--b-scale));
      border-radius: calc(20px * var(--b-scale));
      background: rgba(255, 255, 255, 0.96);
      color: #043730;
      box-shadow: 0 18px 46px rgba(0, 0, 0, 0.42);
    }
    .b-qr-cap {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 800;
      font-size: calc(18px * var(--b-scale));
      letter-spacing: 0.04em;
      text-align: center;
      max-width: 100%;
    }
    .b-timer-sub {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: calc(22px * var(--b-scale));
      font-weight: 700;
      letter-spacing: 0.14em;
      text-transform: uppercase;
      opacity: 0.85;
      margin-top: calc(6px * var(--b-scale));
    }
    .b-clock-date {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: calc(24px * var(--b-scale));
      font-weight: 700;
      letter-spacing: 0.08em;
      text-transform: uppercase;
      opacity: 0.82;
      margin-top: calc(6px * var(--b-scale));
    }
    #boardCornerClock {
      position: absolute;
      top: calc(28px * var(--b-scale));
      right: calc(36px * var(--b-scale));
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: calc(28px * var(--b-scale));
      font-weight: 700;
      color: var(--b-muted);
      display: none;
      opacity: 0.92;
      z-index: 60;
      text-shadow: 0 4px 16px rgba(0, 0, 0, 0.45);
    }
    #boardProgressWrap {
      display: none;
      position: absolute;
      left: 0;
      right: 0;
      bottom: 0;
      height: calc(10px * var(--b-scale));
      min-height: 4px;
      background: rgba(255, 255, 255, 0.14);
      z-index: 65;
    }
    #boardProgressBar {
      height: 100%;
      width: 100%;
      background: var(--b-accent);
      transition: width 0.45s linear, background-color 0.3s ease;
    }
    .b-warn { color: #FACC15 !important; }
    .b-urgent { color: #FF3B30 !important; animation: bPulseGlow 1s ease-in-out infinite; }
    @keyframes bStageFade { from { opacity: 0; } to { opacity: 1; } }
    @keyframes bStageSlide { from { opacity: 0; transform: translateX(48px); } to { opacity: 1; transform: translateX(0); } }
    @keyframes bStageZoom { from { opacity: 0; transform: scale(0.95); } to { opacity: 1; transform: scale(1); } }
    @keyframes bElFade { from { opacity: 0; } to { opacity: 1; } }
    @keyframes bElSlide { from { opacity: 0; transform: translate(-50%, calc(-50% + 28px)); } to { opacity: 1; transform: translate(-50%, -50%); } }
    @keyframes bElZoom { from { opacity: 0; transform: translate(-50%, -50%) scale(0.86); } to { opacity: 1; transform: translate(-50%, -50%) scale(1); } }
    @keyframes bPulseGlow { 0%, 100% { opacity: 1; filter: brightness(1); } 50% { opacity: 0.88; filter: brightness(1.16); } }
    #boardStage.tr-fade { animation: bStageFade 0.48s cubic-bezier(0.22, 1, 0.36, 1) both; }
    #boardStage.tr-slide { animation: bStageSlide 0.52s cubic-bezier(0.22, 1, 0.36, 1) both; }
    #boardStage.tr-zoom { animation: bStageZoom 0.48s cubic-bezier(0.22, 1, 0.36, 1) both; }
    """.trimIndent()

    val BOARD_HTML_MARKUP: String = """
    <div id="castTextBoard">
      <div id="boardStage">
        <img id="boardBgImage" alt="" />
        <div id="boardBgScrim"></div>
        <div id="boardLedOverlay"></div>
        <div id="boardGrainOverlay"></div>
        <div id="boardLayersWrap"></div>
        <div id="boardCornerClock"></div>
        <div id="boardProgressWrap"><div id="boardProgressBar"></div></div>
      </div>
    </div>
    """.trimIndent()

    /**
     * Generates the self-contained Board Studio v2 JS controller.
     * Requires `castTextBoard` element in the DOM and optional `urlResolverFn(path)` (default identity).
     */
    fun buildBoardScript(urlResolverName: String = "identityUrl"): String = """
    let boardTickTimer = null;
    let boardBurnInTimer = null;
    let boardTypeTimers = [];
    let activeBoardConfig = null;
    let boardGrainPatternUrl = null;
    let boardResizeBound = false;
    let receiverBurnInOverride = null;

    function identityUrl(u) { return u || ''; }

    function isBurnInGuardActive() {
      if (receiverBurnInOverride !== null) return !!receiverBurnInOverride;
      return !!(activeBoardConfig && activeBoardConfig.burnInGuard);
    }

    function applyBurnInTimer() {
      if (boardBurnInTimer) { clearInterval(boardBurnInTimer); boardBurnInTimer = null; }
      const wrap = document.getElementById('boardLayersWrap');
      const btn = document.getElementById('burnInBtn');
      const active = isBurnInGuardActive();
      if (btn) {
        btn.classList.toggle('active', active);
        btn.textContent = active ? 'Guard On' : 'Guard Off';
      }
      if (!active) {
        if (wrap) wrap.style.transform = 'translate(0px, 0px)';
        return;
      }
      const orbit = [[0,0], [3,2], [-2,3], [-3,-2], [2,-3]];
      let step = 0;
      boardBurnInTimer = setInterval(() => {
        step = (step + 1) % orbit.length;
        if (wrap) wrap.style.transform = 'translate(' + orbit[step][0] + 'px, ' + orbit[step][1] + 'px)';
      }, 60000);
    }

    function toggleBoardBurnInGuard() {
      receiverBurnInOverride = !isBurnInGuardActive();
      applyBurnInTimer();
      if (typeof showBanner === 'function') {
        showBanner('Burn-In Guard ' + (receiverBurnInOverride ? 'enabled' : 'disabled'));
        setTimeout(() => showBanner(''), 1400);
      }
    }

    function fmtBoardClock(totalSec) {
      const s = Math.max(0, Math.floor(totalSec));
      const h = Math.floor(s / 3600);
      const m = Math.floor((s % 3600) / 60);
      const sec = s % 60;
      const p2 = (n) => String(n).padStart(2, '0');
      return h > 0 ? (h + ':' + p2(m) + ':' + p2(sec)) : (p2(m) + ':' + p2(sec));
    }

    function hexToRgba(hex, alpha) {
      const a = Math.max(0, Math.min(1, Number(alpha)));
      const raw = String(hex || '#01E1A4').replace('#', '');
      const full = raw.length === 3 ? raw.split('').map(c => c + c).join('') : raw;
      const n = parseInt(full, 16);
      if (isNaN(n)) return 'rgba(1,225,164,' + a + ')';
      const r = (n >> 16) & 255, g = (n >> 8) & 255, b = n & 255;
      return 'rgba(' + r + ',' + g + ',' + b + ',' + a.toFixed(3) + ')';
    }

    function getBoardGrainUrl() {
      if (boardGrainPatternUrl) return boardGrainPatternUrl;
      try {
        const c = document.createElement('canvas');
        c.width = 64; c.height = 64;
        const ctx = c.getContext('2d');
        const img = ctx.createImageData(64, 64);
        for (let i = 0; i < img.data.length; i += 4) {
          const v = Math.floor(Math.random() * 255);
          img.data[i] = v; img.data[i + 1] = v; img.data[i + 2] = v; img.data[i + 3] = 255;
        }
        ctx.putImageData(img, 0, 0);
        boardGrainPatternUrl = c.toDataURL('image/png');
      } catch (e) { boardGrainPatternUrl = ''; }
      return boardGrainPatternUrl;
    }

    function stopBoardStudio() {
      if (boardTickTimer) { clearInterval(boardTickTimer); boardTickTimer = null; }
      if (boardBurnInTimer) { clearInterval(boardBurnInTimer); boardBurnInTimer = null; }
      while (boardTypeTimers.length) { clearInterval(boardTypeTimers.pop()); }
      const wrap = document.getElementById('boardLayersWrap');
      if (wrap) wrap.style.transform = 'translate(0px, 0px)';
      const btn = document.getElementById('burnInBtn');
      if (btn) btn.style.display = 'none';
    }

    function layoutBoardStage() {
      const root = document.getElementById('castTextBoard');
      const stage = document.getElementById('boardStage');
      if (!root || !stage || root.style.display === 'none' || !activeBoardConfig) return;
      const c = activeBoardConfig;
      const ratioStr = (c.aspectRatio || 'RATIO_16_9').toUpperCase();
      const targetRatio = ratioStr === 'RATIO_21_9' ? (21 / 9) : ratioStr === 'RATIO_4_3' ? (4 / 3) : (16 / 9);
      const disp = (c.displayMode || 'FIT').toUpperCase();
      const vw = Math.max(320, root.clientWidth || window.innerWidth);
      const vh = Math.max(180, root.clientHeight || window.innerHeight);
      const safeFactor = disp === 'SAFE_MARGIN' ? 0.90 : 1.0;
      const availW = vw * safeFactor;
      const availH = vh * safeFactor;
      let w = availW, h = availW / targetRatio;
      if (disp === 'FILL') {
        if (availW / availH > targetRatio) { w = availW; h = w / targetRatio; }
        else { h = availH; w = h * targetRatio; }
      } else {
        if (h > availH) { h = availH; w = h * targetRatio; }
      }
      stage.style.width = Math.round(w) + 'px';
      stage.style.height = Math.round(h) + 'px';
      stage.classList.toggle('safe-margin', disp === 'SAFE_MARGIN');
      const scale = Math.max(0.2, w / 1280);
      root.style.setProperty('--b-scale', scale.toFixed(4));
    }

    function upgradeLegacyToV2(c, fallbackTitle, fallbackBody) {
      if (Number(c.schemaVersion || 1) >= 2 && Array.isArray(c.elements)) return c;
      const badge = (c.badge || '').trim();
      const title = typeof c.title === 'string' ? c.title : (fallbackTitle || '');
      const body = typeof c.body === 'string' ? c.body : (fallbackBody || '');
      const footer = (c.footer || '').trim();
      const tm = (c.timerMode || 'NONE').toUpperCase();
      const hasT = tm !== 'NONE';
      const els = [];
      if (badge) els.push({ id: 'badge', kind: 'TEXT', visible: true, xPct: 0.5, yPct: hasT ? 0.14 : 0.22, widthPct: 0.5, scale: 1, text: badge, fontFamilyCss: 'ui-monospace,monospace', fontWeightCss: 900, fontSizeSp: 17, letterSpacingEm: 0.16, lineHeightMult: 1.1, alignment: c.alignment || 'CENTER', textColorHex: c.accent || '#01E1A4', pillEnabled: true, pillColorHex: c.accent || '#01E1A4', pillOpacity: 0.18, pillRadiusDp: 99, animation: c.animation || 'FADE_IN' });
      if (hasT) els.push({ id: 'timer', kind: 'WIDGET', widgetKind: 'TIMER', visible: true, xPct: 0.5, yPct: 0.34, widthPct: 0.84, scale: 1, fontFamilyCss: 'ui-monospace,monospace', fontWeightCss: 900, fontSizeSp: tm === 'CLOCK' ? 104 : 88, alignment: c.alignment || 'CENTER', textColorHex: c.accent || '#01E1A4', animation: 'NONE' });
      if (title) els.push({ id: 'title', kind: 'TEXT', visible: true, xPct: 0.5, yPct: hasT ? 0.58 : 0.44, widthPct: 0.86, scale: 1, text: title, fontFamilyCss: 'sans-serif', fontWeightCss: 900, fontSizeSp: 58, letterSpacingEm: -0.02, lineHeightMult: 1.1, alignment: c.alignment || 'CENTER', textColorHex: c.textColor || '#ECFFF9', shadowEnabled: true, animation: c.animation || 'FADE_IN' });
      if (body) els.push({ id: 'body', kind: 'TEXT', visible: true, xPct: 0.5, yPct: hasT ? 0.74 : 0.62, widthPct: 0.82, scale: 1, text: body, fontFamilyCss: 'sans-serif', fontWeightCss: 600, fontSizeSp: 30, lineHeightMult: 1.32, alignment: c.alignment || 'CENTER', textColorHex: c.mutedColor || '#8BE0C8', animation: c.animation || 'FADE_IN' });
      if (footer) els.push({ id: 'footer', kind: 'TEXT', visible: true, xPct: 0.5, yPct: 0.88, widthPct: 0.8, scale: 1, text: footer, fontFamilyCss: 'ui-monospace,monospace', fontWeightCss: 500, fontSizeSp: 18, alignment: c.alignment || 'CENTER', textColorHex: c.mutedColor || '#8BE0C8', animation: 'FADE_IN' });
      return Object.assign({}, c, { schemaVersion: 2, background: { type: 'RADIAL_GRADIENT', startHex: c.bgStart || '#084D3F', endHex: c.bgEnd || '#02100D' }, elements: els });
    }

    function drawQrCanvas(canvas, matrix, size) {
      if (!canvas || !matrix || !size) return;
      const px = Math.max(160, size * 8);
      canvas.width = px; canvas.height = px;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, px, px);
      ctx.fillStyle = '#042720';
      const cell = px / size;
      for (let y = 0; y < size; y++) {
        for (let x = 0; x < size; x++) {
          if (matrix.charAt(y * size + x) === '1') {
            ctx.fillRect(Math.floor(x * cell), Math.floor(y * cell), Math.ceil(cell), Math.ceil(cell));
          }
        }
      }
    }

    function renderBoardStudio(cfg, fallbackTitle, fallbackBody) {
      stopBoardStudio();
      const root = document.getElementById('castTextBoard');
      const stage = document.getElementById('boardStage');
      const bgImg = document.getElementById('boardBgImage');
      const bgScrim = document.getElementById('boardBgScrim');
      const ledEl = document.getElementById('boardLedOverlay');
      const grainEl = document.getElementById('boardGrainOverlay');
      const layersWrap = document.getElementById('boardLayersWrap');
      const cornerEl = document.getElementById('boardCornerClock');
      const progressWrapEl = document.getElementById('boardProgressWrap');
      const progressBarEl = document.getElementById('boardProgressBar');

      const c = upgradeLegacyToV2(cfg || {}, fallbackTitle, fallbackBody);
      activeBoardConfig = c;
      root.style.display = 'flex';
      if (!boardResizeBound) {
        boardResizeBound = true;
        window.addEventListener('resize', layoutBoardStage);
      }
      layoutBoardStage();

      const accent = c.accent || '#01E1A4';
      const textCol = c.textColor || '#ECFFF9';
      const mutedCol = c.mutedColor || '#8BE0C8';
      root.style.setProperty('--b-accent', accent);
      root.style.setProperty('--b-text', textCol);
      root.style.setProperty('--b-muted', mutedCol);

      // Background
      const bg = c.background || {};
      const bgType = (bg.type || 'RADIAL_GRADIENT').toUpperCase();
      const sHex = bg.startHex || c.bgStart || '#084D3F';
      const mHex = bg.midHex || sHex;
      const eHex = bg.endHex || c.bgEnd || '#02100D';
      bgImg.style.display = 'none';
      bgScrim.style.display = 'none';
      if (bgType === 'SOLID') {
        stage.style.background = sHex;
      } else if (bgType === 'LINEAR_GRADIENT') {
        stage.style.background = 'linear-gradient(' + (bg.angleDeg || 145) + 'deg, ' + sHex + ' 0%, ' + mHex + ' 48%, ' + eHex + ' 100%)';
      } else if (bgType === 'IMAGE' && (bg.imageDataUri || bg.imagePath)) {
        stage.style.background = eHex;
        const resolved = bg.imageDataUri ? bg.imageDataUri : $urlResolverName(bg.imagePath);
        bgImg.src = resolved;
        bgImg.style.display = 'block';
        bgScrim.style.opacity = String(typeof bg.imageScrimOpacity === 'number' ? bg.imageScrimOpacity : 0.45);
        bgScrim.style.display = 'block';
      } else {
        stage.style.background = 'radial-gradient(circle at 50% 24%, ' + sHex + ' 0%, ' + mHex + ' 52%, ' + eHex + ' 100%)';
      }

      // LED Grid & Film Grain overlays
      ledEl.style.display = bg.ledGridEnabled ? 'block' : 'none';
      if (bg.ledGridEnabled) {
        const op = typeof bg.ledGridOpacity === 'number' ? bg.ledGridOpacity : 0.22;
        ledEl.style.backgroundImage = 'radial-gradient(rgba(255,255,255,' + op.toFixed(2) + ') 1.2px, transparent 1.2px)';
      }
      const grainAmt = Number(bg.grainAmount || 0);
      if (grainAmt > 0.01) {
        const gUrl = getBoardGrainUrl();
        grainEl.style.backgroundImage = gUrl ? ('url(' + gUrl + ')') : 'none';
        grainEl.style.opacity = (grainAmt * 0.24).toFixed(2);
        grainEl.style.display = gUrl ? 'block' : 'none';
      } else {
        grainEl.style.display = 'none';
      }

      // Stage Transition
      const tr = (c.transition || 'FADE').toUpperCase();
      stage.className = '';
      void stage.offsetWidth;
      if (tr === 'FADE') stage.classList.add('tr-fade');
      else if (tr === 'SLIDE') stage.classList.add('tr-slide');
      else if (tr === 'ZOOM') stage.classList.add('tr-zoom');

      // Render Multi-Element Layers
      layersWrap.innerHTML = '';
      const tm = (c.timerMode || 'NONE').toUpperCase();
      const timerNodes = [];
      const clockNodes = [];

      (c.elements || []).forEach((el, idx) => {
        if (!el || el.visible === false) return;
        const kind = (el.kind || 'TEXT').toUpperCase();
        if (kind === 'WIDGET' && (el.widgetKind || '').toUpperCase() === 'TIMER' && tm === 'NONE') return;

        const layer = document.createElement('div');
        layer.className = 'b-layer';
        layer.style.left = ((el.xPct || 0.5) * 100) + '%';
        layer.style.top = ((el.yPct || 0.5) * 100) + '%';
        layer.style.width = ((el.widthPct || 0.84) * 100) + '%';
        layer.style.zIndex = String(10 + idx);
        const sc = Number(el.scale || 1);
        layer.style.transform = 'translate(-50%, -50%) scale(' + sc + ')';

        const align = (el.alignment || 'CENTER').toLowerCase();
        layer.style.textAlign = align === 'left' ? 'left' : align === 'right' ? 'right' : 'center';

        const anim = (el.animation || 'NONE').toUpperCase();
        if (anim === 'FADE_IN') layer.style.animation = 'bElFade 0.65s ease-out both';
        else if (anim === 'SLIDE_UP') layer.style.animation = 'bElSlide 0.65s cubic-bezier(0.22,1,0.36,1) both';
        else if (anim === 'ZOOM_IN') layer.style.animation = 'bElZoom 0.58s cubic-bezier(0.22,1,0.36,1) both';
        else if (anim === 'PULSE_GLOW') layer.style.animation = 'bPulseGlow 2.4s ease-in-out infinite';

        if (kind === 'SHAPE') {
          layer.style.height = ((el.heightPct || 0.14) * 100) + '%';
          const shape = document.createElement('div');
          shape.className = 'b-shape';
          const st = (el.shapeType || 'ROUNDED_RECT').toUpperCase();
          shape.style.background = hexToRgba(el.fillColorHex || accent, el.fillOpacity != null ? el.fillOpacity : 0.18);
          const bw = Number(el.borderWidthPx || 0);
          if (bw > 0) shape.style.border = 'calc(' + bw + 'px * var(--b-scale)) solid ' + (el.borderColorHex || accent);
          shape.style.borderRadius = st === 'PILL' ? '9999px' : st === 'CIRCLE' ? '50%' : st === 'DIVIDER' ? '9999px' : 'calc(20px * var(--b-scale))';
          if (st === 'DIVIDER') layer.style.height = 'calc(8px * var(--b-scale))';
          layer.appendChild(shape);
        } else if (kind === 'WIDGET') {
          const wk = (el.widgetKind || 'CLOCK').toUpperCase();
          if (wk === 'QR_CODE') {
            layer.style.width = 'auto';
            const card = document.createElement('div');
            card.className = 'b-qr-card';
            const qCanvas = document.createElement('canvas');
            const sidePx = Math.round(240 * Number(el.widthPct || 0.22) / 0.22);
            qCanvas.style.width = 'calc(' + sidePx + 'px * var(--b-scale))';
            qCanvas.style.height = 'calc(' + sidePx + 'px * var(--b-scale))';
            drawQrCanvas(qCanvas, el.qrMatrix || '', Number(el.qrSize || 0));
            card.appendChild(qCanvas);
            if (el.text) {
              const cap = document.createElement('div');
              cap.className = 'b-qr-cap';
              cap.textContent = el.text;
              card.appendChild(cap);
            }
            layer.appendChild(card);
          } else if (wk === 'CLOCK') {
            const cEl = document.createElement('div');
            cEl.style.fontFamily = el.fontFamilyCss || 'ui-monospace, monospace';
            cEl.style.fontWeight = String(el.fontWeightCss || 900);
            cEl.style.fontSize = 'calc(' + (el.fontSizeSp || 84) + 'px * var(--b-scale))';
            cEl.style.color = el.textColorHex || textCol;
            cEl.style.fontVariantNumeric = 'tabular-nums';
            cEl.style.lineHeight = '1.05';
            if (el.shadowEnabled !== false) cEl.style.textShadow = '0 10px 30px rgba(0,0,0,0.42)';
            const dEl = document.createElement('div');
            dEl.className = 'b-clock-date';
            dEl.style.color = mutedCol;
            dEl.style.display = el.showDate !== false ? 'block' : 'none';
            layer.appendChild(cEl);
            layer.appendChild(dEl);
            clockNodes.push({ timeEl: cEl, dateEl: dEl, use24: !!el.use24Hour, showSec: !!el.showSeconds, showDate: el.showDate !== false });
          } else if (wk === 'TIMER') {
            const tEl = document.createElement('div');
            tEl.style.fontFamily = el.fontFamilyCss || 'ui-monospace, monospace';
            tEl.style.fontWeight = String(el.fontWeightCss || 900);
            tEl.style.fontSize = 'calc(' + (el.fontSizeSp || 88) + 'px * var(--b-scale))';
            tEl.style.color = el.textColorHex || accent;
            tEl.style.fontVariantNumeric = 'tabular-nums';
            tEl.style.lineHeight = '1.04';
            tEl.style.transition = 'color 0.3s ease';
            if (el.shadowEnabled !== false) tEl.style.textShadow = '0 10px 34px rgba(0,0,0,0.45)';
            const sEl = document.createElement('div');
            sEl.className = 'b-timer-sub';
            sEl.style.color = mutedCol;
            sEl.style.display = (tm === 'COUNTDOWN_TO_TIME' && c.targetTimeLabel) ? 'block' : 'none';
            sEl.textContent = c.targetTimeLabel ? ('UNTIL ' + c.targetTimeLabel) : '';
            layer.appendChild(tEl);
            layer.appendChild(sEl);
            timerNodes.push({ el: tEl, baseColor: el.textColorHex || accent });
          }
        } else {
          // TEXT
          const txt = el.text || '';
          if (!txt) return;
          const box = document.createElement('div');
          box.className = 'b-text-box';
          box.style.fontFamily = el.fontFamilyCss || 'sans-serif';
          box.style.fontWeight = String(el.fontWeightCss || 700);
          box.style.fontSize = 'calc(' + (el.fontSizeSp || 44) + 'px * var(--b-scale))';
          box.style.letterSpacing = (el.letterSpacingEm || 0) + 'em';
          box.style.lineHeight = String(el.lineHeightMult || 1.15);
          box.style.color = el.textColorHex || textCol;
          box.style.whiteSpace = anim === 'MARQUEE' ? 'nowrap' : 'pre-wrap';

          if (el.pillEnabled) {
            box.style.display = 'inline-flex';
            box.style.padding = 'calc(10px * var(--b-scale)) calc(22px * var(--b-scale))';
            box.style.borderRadius = (el.pillRadiusDp >= 80 ? '9999px' : ('calc(' + (el.pillRadiusDp || 16) + 'px * var(--b-scale))'));
            box.style.background = hexToRgba(el.pillColorHex || accent, el.pillOpacity != null ? el.pillOpacity : 0.2);
          }
          if (el.outlineEnabled) {
            box.style.webkitTextStroke = 'calc(' + (el.outlineWidthPx || 2.5) + 'px * var(--b-scale)) ' + (el.outlineColorHex || '#02100D');
            box.style.paintOrder = 'stroke fill';
          }
          if (el.shadowEnabled !== false) {
            const blur = Number(el.shadowBlurPx != null ? el.shadowBlurPx : 18);
            box.style.textShadow = '0 6px calc(' + blur + 'px * var(--b-scale)) ' + hexToRgba(el.shadowColorHex || '#000000', 0.65);
          }

          if (anim === 'MARQUEE') {
            const mWrap = document.createElement('div');
            mWrap.className = 'b-marquee-wrap';
            const mTrack = document.createElement('div');
            mTrack.className = 'b-marquee-track';
            const gapVw = Math.round((Number(el.marqueeGapPct || 0.25)) * 100);
            const dur = Math.max(4, Number(el.marqueeSpeedSec || 14));
            const dirName = (el.marqueeDirection || 'LEFT').toUpperCase() === 'RIGHT' ? 'bMarqueeRight' : 'bMarqueeLeft';
            mTrack.style.animation = dirName + ' ' + dur + 's linear infinite';
            const span1 = document.createElement('span');
            span1.textContent = txt;
            span1.style.paddingRight = gapVw + '%';
            const span2 = document.createElement('span');
            span2.textContent = txt;
            span2.style.paddingRight = gapVw + '%';
            mTrack.appendChild(span1);
            mTrack.appendChild(span2);
            mWrap.appendChild(mTrack);
            box.appendChild(mWrap);
          } else if (anim === 'TYPEWRITER') {
            box.textContent = '';
            let ti = 0;
            const tt = setInterval(() => {
              ti++;
              box.textContent = txt.slice(0, ti);
              if (ti >= txt.length) clearInterval(tt);
            }, 26);
            boardTypeTimers.push(tt);
          } else {
            box.textContent = txt;
          }
          layer.appendChild(box);
          layersWrap.appendChild(layer);
          if (el.autoFit && anim !== 'MARQUEE' && anim !== 'TYPEWRITER') {
            const maxH = (stage.clientHeight || 720) * 0.44;
            let mult = 1.0;
            while (mult > 0.42 && (box.scrollWidth > layer.clientWidth + 2 || box.scrollHeight > maxH)) {
              mult *= 0.88;
              box.style.fontSize = 'calc(' + ((el.fontSizeSp || 44) * mult).toFixed(1) + 'px * var(--b-scale))';
            }
          }
        }
        if (kind !== 'TEXT') layersWrap.appendChild(layer);
      });

      // Corner Clock & Progress Bar + Dynamic Timers
      const isCountdown = tm === 'COUNTDOWN' || tm === 'COUNTDOWN_TO_TIME';
      const showCorner = !!c.showClockCorner && tm !== 'CLOCK';
      const showBar = isCountdown && c.showProgressBar !== false;
      const useWarn = c.timerWarnings !== false;
      const allowOt = !!c.allowOvertime;
      const finishedTxt = (c.timerFinishedText || "Time's Up!").trim();
      const totalDurSec = Math.max(1, Number(c.countdownDurationSec || 300));

      cornerEl.style.display = showCorner ? 'block' : 'none';
      progressWrapEl.style.display = showBar ? 'block' : 'none';

      const updateDynamicWidgets = () => {
        const now = Date.now();
        const dNow = new Date(now);
        if (showCorner) {
          cornerEl.textContent = dNow.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
        }
        clockNodes.forEach((cn) => {
          cn.timeEl.textContent = dNow.toLocaleTimeString([], {
            hour: '2-digit',
            minute: '2-digit',
            second: cn.showSec ? '2-digit' : undefined,
            hour12: !cn.use24,
          });
          if (cn.showDate) {
            cn.dateEl.textContent = dNow.toLocaleDateString([], { weekday: 'short', month: 'short', day: 'numeric' });
          }
        });
        timerNodes.forEach((tn) => {
          const el = tn.el;
          el.classList.remove('b-warn', 'b-urgent');
          el.style.color = tn.baseColor;
          if (tm === 'CLOCK') {
            el.textContent = dNow.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
          } else if (isCountdown) {
            let rem = c.timerRunning && c.timerEndEpochMs > 0
              ? (c.timerEndEpochMs - now) / 1000
              : Number(c.timerPausedRemainingSec || c.countdownDurationSec || 0);
            if (rem <= 0) {
              el.textContent = allowOt ? ('-' + fmtBoardClock(Math.floor(Math.abs(rem)))) : (finishedTxt || '00:00');
              if (useWarn) el.classList.add('b-urgent');
              if (showBar) { progressBarEl.style.width = '0%'; progressBarEl.style.backgroundColor = useWarn ? '#FF3B30' : accent; }
            } else {
              el.textContent = fmtBoardClock(Math.ceil(rem));
              if (useWarn && rem <= 15) {
                el.classList.add('b-urgent');
                if (showBar) progressBarEl.style.backgroundColor = '#FF3B30';
              } else if (useWarn && rem <= 60) {
                el.classList.add('b-warn');
                if (showBar) progressBarEl.style.backgroundColor = '#FACC15';
              } else if (showBar) {
                progressBarEl.style.backgroundColor = accent;
              }
              if (showBar) {
                const pct = Math.max(0, Math.min(100, (rem / totalDurSec) * 100));
                progressBarEl.style.width = pct.toFixed(2) + '%';
              }
            }
          } else if (tm === 'STOPWATCH') {
            const elapsed = (c.timerRunning && c.timerStartEpochMs > 0)
              ? (now - c.timerStartEpochMs) / 1000
              : (c.timerPausedRemainingSec || 0);
            el.textContent = fmtBoardClock(elapsed);
          }
        });
      };

      updateDynamicWidgets();
      if (showCorner || timerNodes.length || clockNodes.length) {
        boardTickTimer = setInterval(updateDynamicWidgets, 450);
      }

      const burnBtn = document.getElementById('burnInBtn');
      if (burnBtn) burnBtn.style.display = 'inline-block';
      applyBurnInTimer();
    }
    """.trimIndent()
}
