package com.example.server

/**
 * Pure offline CSS + Vanilla JS renderer for LanCast Board Studio v2 schema.
 * Shared across the embedded /watch receiver, Netlify receiver, and exported single-file .html snapshots.
 * Zero external CDN dependencies — all fonts fall back cleanly to local system stacks and QR codes
 * render from precomputed matrix bits onto HTML5 Canvas.
 *
 * Supports dual animations:
 * 1. Opening animation (runs once per board open / slide push)
 * 2. Continuous looping background animation (Glass Blurs, M3 Shapes, Bokeh, Grid Drift, Pulse Wave)
 *    + looping text/element animation (Float, Pulse, Shimmer, Marquee, Jiggle, Rainbow)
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
      user-select: none;
      -webkit-user-select: none;
      --b-scale: 1;
      --b-zoom: 1;
      --b-accent: #01E1A4;
      --b-text: #ECFFF9;
      --b-muted: #8BE0C8;
      --b-speed: 1;
      -webkit-text-size-adjust: 100%;
      text-size-adjust: 100%;
    }
    #boardStage {
      position: relative;
      overflow: hidden;
      display: flex;
      align-items: center;
      justify-content: center;
      background: radial-gradient(circle at 50% 24%, #084D3F 0%, #052B23 52%, #02100D 100%);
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
    #boardBgAnimLayer {
      position: absolute;
      inset: 0;
      overflow: hidden;
      pointer-events: none;
      z-index: 1;
    }
    /* Glassmorphism drifting aurora blobs */
    .b-aurora-blob {
      position: absolute;
      border-radius: 50%;
      filter: blur(calc(54px * var(--b-scale)));
      opacity: 0.62;
      will-change: transform;
    }
    #boardStage.light-theme .b-aurora-blob {
      opacity: 0.44;
    }
    @keyframes bBlobDrift1 {
      0%, 100% { transform: translate(-12%, -10%) scale(1.0); }
      33% { transform: translate(18%, 12%) scale(1.16); }
      66% { transform: translate(-4%, 22%) scale(0.92); }
    }
    @keyframes bBlobDrift2 {
      0%, 100% { transform: translate(12%, 14%) scale(1.08); }
      50% { transform: translate(-20%, -14%) scale(0.90); }
    }
    @keyframes bBlobDrift3 {
      0%, 100% { transform: translate(0%, -6%) scale(0.94); }
      45% { transform: translate(16%, 18%) scale(1.18); }
      80% { transform: translate(-14%, 8%) scale(1.02); }
    }
    /* Floating Material 3 geometric shapes */
    .b-m3-shape {
      position: absolute;
      will-change: transform;
      opacity: 1;
    }
    @keyframes bShapeFloatA {
      0%, 100% { transform: translate(0, 0) rotate(0deg); }
      50% { transform: translate(calc(36px * var(--b-scale)), calc(-42px * var(--b-scale))) rotate(24deg); }
    }
    @keyframes bShapeFloatB {
      0%, 100% { transform: translate(0, 0) rotate(12deg); }
      50% { transform: translate(calc(-40px * var(--b-scale)), calc(34px * var(--b-scale))) rotate(-22deg); }
    }
    @keyframes bShapeSpinSlow {
      0% { transform: rotate(0deg) scale(1); }
      50% { transform: rotate(180deg) scale(1.08); }
      100% { transform: rotate(360deg) scale(1); }
    }
    /* Bokeh luminous floating orbs */
    .b-bokeh-orb {
      position: absolute;
      border-radius: 50%;
      will-change: transform, opacity;
      filter: blur(calc(2.2px * var(--b-scale)));
    }
    @keyframes bBokehRise {
      0% { transform: translate(0, calc(28px * var(--b-scale))) scale(0.88); opacity: 0.28; }
      50% { transform: translate(calc(20px * var(--b-scale)), calc(-32px * var(--b-scale))) scale(1.14); opacity: 0.78; }
      100% { transform: translate(0, calc(28px * var(--b-scale))) scale(0.88); opacity: 0.28; }
    }
    /* Pulse radial wave + radiant core aura */
    .b-pulse-core {
      position: absolute;
      left: 50%;
      top: 44%;
      width: 64%;
      aspect-ratio: 1 / 1;
      border-radius: 50%;
      transform: translate(-50%, -50%) scale(0.92);
      will-change: transform, opacity;
      animation: bCoreBreathe 3.2s ease-in-out infinite;
    }
    @keyframes bCoreBreathe {
      0%, 100% { transform: translate(-50%, -50%) scale(0.88); opacity: 0.52; }
      50% { transform: translate(-50%, -50%) scale(1.12); opacity: 0.85; }
    }
    .b-pulse-ring {
      position: absolute;
      left: 50%;
      top: 44%;
      width: 58%;
      aspect-ratio: 1 / 1;
      border-radius: 50%;
      transform: translate(-50%, -50%) scale(0.32);
      border: calc(3.2px * var(--b-scale)) solid var(--b-accent);
      opacity: 0;
      will-change: transform, opacity;
    }
    @keyframes bWaveExpand {
      0% { transform: translate(-50%, -50%) scale(0.28); opacity: 0.88; }
      65% { opacity: 0.42; }
      100% { transform: translate(-50%, -50%) scale(2.05); opacity: 0; }
    }
    /* Crisp accent-tinted grid lines + glowing intersection dots */
    #boardLedOverlay {
      position: absolute;
      inset: -32px;
      display: none;
      pointer-events: none;
      z-index: 2;
      background-size: 24px 24px;
    }
    @keyframes bGridDrift {
      0% { transform: translate(0px, 0px); }
      100% { transform: translate(24px, 24px); }
    }
    #boardGrainOverlay {
      position: absolute;
      inset: 0;
      display: none;
      pointer-events: none;
      z-index: 3;
      background-repeat: repeat;
      background-size: 96px 96px;
      mix-blend-mode: soft-light;
    }
    #boardLayersWrap {
      position: absolute;
      inset: 0;
      z-index: 5;
      transform-origin: center center;
      transition: transform 0.25s cubic-bezier(0.22, 1, 0.36, 1);
    }
    #boardLayersWrap.burnin-shifting {
      transition: transform 1.6s cubic-bezier(0.22, 1, 0.36, 1);
    }
    .b-layer {
      position: absolute;
      transform: translate(-50%, -50%);
      box-sizing: border-box;
      max-width: 96%;
    }
    .b-loop-inner {
      width: 100%;
      will-change: transform, opacity, filter;
    }
    .b-shape {
      width: 100%;
      height: 100%;
      box-sizing: border-box;
    }
    .b-shape.glass {
      backdrop-filter: blur(calc(20px * var(--b-scale))) saturate(1.25);
      -webkit-backdrop-filter: blur(calc(20px * var(--b-scale))) saturate(1.25);
      box-shadow: 0 calc(20px * var(--b-scale)) calc(60px * var(--b-scale)) rgba(0, 0, 0, 0.32), inset 0 1px 0 rgba(255, 255, 255, 0.22);
    }
    .b-text-box {
      display: flex;
      flex-direction: column;
      justify-content: center;
      overflow-wrap: anywhere;
      word-break: break-word;
    }
    .b-text-box.glass-pill {
      backdrop-filter: blur(calc(14px * var(--b-scale))) saturate(1.2);
      -webkit-backdrop-filter: blur(calc(14px * var(--b-scale))) saturate(1.2);
      border: 1px solid rgba(255, 255, 255, 0.18);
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
    /* Type 1: Opening animations (run once on layer container) */
    @keyframes bElFade { from { opacity: 0; } to { opacity: 1; } }
    @keyframes bElSlide { from { opacity: 0; transform: translate(-50%, calc(-50% + 36px)) scale(var(--el-sc, 1)); } to { opacity: 1; transform: translate(-50%, -50%) scale(var(--el-sc, 1)); } }
    @keyframes bElZoom { from { opacity: 0; transform: translate(-50%, -50%) scale(calc(var(--el-sc, 1) * 0.80)); } to { opacity: 1; transform: translate(-50%, -50%) scale(var(--el-sc, 1)); } }
    @keyframes bElBounce {
      0% { opacity: 0; transform: translate(-50%, calc(-50% + 22px)) scale(calc(var(--el-sc, 1) * 0.62)); }
      55% { opacity: 1; transform: translate(-50%, calc(-50% - 8px)) scale(calc(var(--el-sc, 1) * 1.07)); }
      78% { transform: translate(-50%, calc(-50% + 3px)) scale(calc(var(--el-sc, 1) * 0.97)); }
      100% { opacity: 1; transform: translate(-50%, -50%) scale(var(--el-sc, 1)); }
    }
    @keyframes bElWipe {
      0% { opacity: 0; clip-path: inset(0 100% 0 0); }
      100% { opacity: 1; clip-path: inset(0 0% 0 0); }
    }
    @keyframes bElFlip {
      0% { opacity: 0; transform: translate(-50%, -50%) perspective(900px) rotateX(68deg) scale(calc(var(--el-sc, 1) * 0.9)); }
      100% { opacity: 1; transform: translate(-50%, -50%) perspective(900px) rotateX(0deg) scale(var(--el-sc, 1)); }
    }
    /* Type 2B: Looping text / element animations (run on inner wrapper) */
    @keyframes bLoopFloat {
      0%, 100% { transform: translateY(0px); }
      50% { transform: translateY(calc(-10px * var(--b-scale))); }
    }
    @keyframes bPulseGlow {
      0%, 100% { opacity: 1; filter: brightness(1); transform: scale(1); }
      50% { opacity: 0.88; filter: brightness(1.18); transform: scale(1.025); }
    }
    @keyframes bLoopShimmer {
      0%, 100% { filter: brightness(1) drop-shadow(0 0 0px transparent); opacity: 0.94; }
      50% { filter: brightness(1.30) drop-shadow(0 0 calc(16px * var(--b-scale)) var(--b-accent)); opacity: 1; }
    }
    @keyframes bLoopJiggle {
      0%, 100% { transform: translateY(0) rotate(0deg) scale(1); }
      15% { transform: translateY(calc(-8px * var(--b-scale))) rotate(-3.2deg) scale(1.04); }
      30% { transform: translateY(0) rotate(2.8deg) scale(0.98); }
      45% { transform: translateY(calc(-5px * var(--b-scale))) rotate(-2.0deg) scale(1.02); }
      60% { transform: translateY(0) rotate(1.4deg) scale(1); }
      75% { transform: translateY(calc(-2px * var(--b-scale))) rotate(-0.8deg) scale(1.01); }
    }
    @keyframes bLoopRainbow {
      0% { filter: hue-rotate(0deg) saturate(1.35) brightness(1.08); }
      100% { filter: hue-rotate(360deg) saturate(1.35) brightness(1.08); }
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
    .b-embed-card {
      width: 100%;
      height: 100%;
      display: flex;
      flex-direction: column;
      border-radius: calc(20px * var(--b-scale));
      overflow: hidden;
      background: rgba(255, 255, 255, 0.09);
      border: 1px solid rgba(255, 255, 255, 0.24);
      backdrop-filter: blur(calc(16px * var(--b-scale)));
      -webkit-backdrop-filter: blur(calc(16px * var(--b-scale)));
      box-shadow: 0 calc(18px * var(--b-scale)) calc(48px * var(--b-scale)) rgba(0, 0, 0, 0.36);
      box-sizing: border-box;
    }
    #boardStage.light-theme .b-embed-card {
      background: rgba(255, 255, 255, 0.88);
      border-color: rgba(15, 23, 42, 0.14);
    }
    .b-embed-bar {
      display: flex;
      align-items: center;
      gap: calc(10px * var(--b-scale));
      padding: calc(10px * var(--b-scale)) calc(16px * var(--b-scale));
      background: rgba(0, 0, 0, 0.30);
      font-size: calc(16px * var(--b-scale));
      flex-shrink: 0;
    }
    #boardStage.light-theme .b-embed-bar {
      background: rgba(15, 23, 42, 0.06);
    }
    .b-embed-dot {
      width: calc(10px * var(--b-scale));
      height: calc(10px * var(--b-scale));
      border-radius: 50%;
      background: var(--b-accent);
      flex-shrink: 0;
    }
    .b-embed-title {
      font-weight: 700;
      flex: 1;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      text-align: left;
    }
    .b-embed-domain {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: calc(13px * var(--b-scale));
      opacity: 0.72;
      white-space: nowrap;
    }
    .b-embed-frame-wrap {
      position: relative;
      flex: 1;
      min-height: 0;
      width: 100%;
      background: rgba(0, 0, 0, 0.18);
    }
    .b-embed-frame {
      width: 100%;
      height: 100%;
      border: 0;
      display: block;
      background: #0f172a;
    }
    .b-embed-empty {
      height: 100%;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: calc(10px * var(--b-scale));
      padding: calc(20px * var(--b-scale));
      text-align: center;
    }
    .b-embed-badge {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: calc(14px * var(--b-scale));
      font-weight: 800;
      padding: calc(4px * var(--b-scale)) calc(12px * var(--b-scale));
      border-radius: 9999px;
      background: rgba(255, 255, 255, 0.14);
      color: var(--b-accent);
      letter-spacing: 0.08em;
    }
    .b-info-card, .b-agenda-card, .b-progress-card {
      width: 100%;
      box-sizing: border-box;
      border-radius: calc(22px * var(--b-scale));
      background: rgba(255, 255, 255, 0.10);
      border: 1px solid rgba(255, 255, 255, 0.22);
      backdrop-filter: blur(calc(16px * var(--b-scale)));
      -webkit-backdrop-filter: blur(calc(16px * var(--b-scale)));
      padding: calc(20px * var(--b-scale)) calc(26px * var(--b-scale));
      box-shadow: 0 calc(14px * var(--b-scale)) calc(38px * var(--b-scale)) rgba(0, 0, 0, 0.28);
    }
    #boardStage.light-theme .b-info-card,
    #boardStage.light-theme .b-agenda-card,
    #boardStage.light-theme .b-progress-card {
      background: rgba(255, 255, 255, 0.80);
      border-color: rgba(15, 23, 42, 0.12);
    }
    .b-info-kicker {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 800;
      font-size: calc(15px * var(--b-scale));
      letter-spacing: 0.12em;
      text-transform: uppercase;
      color: var(--b-accent);
      margin-bottom: calc(6px * var(--b-scale));
    }
    .b-info-value {
      font-weight: 800;
      line-height: 1.1;
      margin-bottom: calc(4px * var(--b-scale));
    }
    .b-info-note {
      font-size: calc(19px * var(--b-scale));
      opacity: 0.78;
      line-height: 1.3;
    }
    .b-agenda-row {
      display: flex;
      align-items: center;
      gap: calc(16px * var(--b-scale));
      padding: calc(11px * var(--b-scale)) 0;
      border-bottom: 1px solid rgba(255, 255, 255, 0.12);
      text-align: left;
    }
    #boardStage.light-theme .b-agenda-row {
      border-bottom-color: rgba(15, 23, 42, 0.10);
    }
    .b-agenda-row:last-child {
      border-bottom: 0;
    }
    .b-agenda-time {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 800;
      color: var(--b-accent);
      min-width: calc(96px * var(--b-scale));
      flex-shrink: 0;
    }
    .b-agenda-title {
      font-weight: 600;
      flex: 1;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .b-progress-head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: calc(12px * var(--b-scale));
      margin-bottom: calc(12px * var(--b-scale));
    }
    .b-progress-label {
      font-weight: 700;
      font-size: calc(22px * var(--b-scale));
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .b-progress-pct {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 900;
      font-size: calc(22px * var(--b-scale));
      color: var(--b-accent);
      flex-shrink: 0;
    }
    .b-progress-track {
      width: 100%;
      height: calc(16px * var(--b-scale));
      border-radius: 9999px;
      background: rgba(255, 255, 255, 0.16);
      overflow: hidden;
    }
    #boardStage.light-theme .b-progress-track {
      background: rgba(15, 23, 42, 0.12);
    }
    .b-progress-fill {
      height: 100%;
      border-radius: 9999px;
      background: var(--b-accent);
      transition: width 0.35s ease;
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
    #boardStage.tr-fade { animation: bStageFade 0.48s cubic-bezier(0.22, 1, 0.36, 1) both; }
    #boardStage.tr-slide { animation: bStageSlide 0.52s cubic-bezier(0.22, 1, 0.36, 1) both; }
    #boardStage.tr-zoom { animation: bStageZoom 0.48s cubic-bezier(0.22, 1, 0.36, 1) both; }
    /* Structured non-custom TV layouts (safe 64px margin, flex stack/split, 32px+ min text) */
    .b-struct-stage {
      position: absolute;
      inset: 0;
      box-sizing: border-box;
      padding: calc(64px * var(--b-scale));
      display: flex;
      align-items: center;
      justify-content: center;
      gap: calc(36px * var(--b-scale));
      overflow: hidden;
    }
    .b-struct-stage.is-embed-full {
      padding: calc(28px * var(--b-scale));
    }
    .b-struct-main {
      flex: 1 1 auto;
      min-width: 0;
      min-height: 0;
      max-height: 100%;
      width: 100%;
      display: flex;
      flex-direction: column;
      justify-content: center;
      gap: calc(20px * var(--b-scale));
    }
    .b-struct-main.is-centered {
      align-items: center;
      text-align: center;
    }
    .b-struct-main.is-left {
      align-items: flex-start;
      text-align: left;
    }
    .b-struct-stage.has-split .b-struct-main {
      flex: 1 1 58%;
      max-width: 58%;
      align-items: flex-start;
      text-align: left;
    }
    .b-struct-side {
      flex: 0 0 38%;
      width: 38%;
      max-width: 38%;
      min-width: 0;
      max-height: 100%;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: calc(16px * var(--b-scale));
    }
    .b-struct-kicker {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 800;
      font-size: calc(34px * var(--b-scale));
      letter-spacing: 0.10em;
      text-transform: uppercase;
      color: var(--b-accent);
      line-height: 1.15;
      max-width: 100%;
    }
    .b-struct-title {
      font-weight: 900;
      line-height: 1.04;
      color: var(--b-text);
      max-width: 100%;
      overflow-wrap: break-word;
      word-break: normal;
    }
    .b-struct-detail {
      font-weight: 600;
      line-height: 1.24;
      color: var(--b-muted);
      max-width: 100%;
      overflow-wrap: break-word;
      word-break: normal;
      white-space: pre-wrap;
    }
    .b-struct-timer {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 900;
      font-variant-numeric: tabular-nums;
      white-space: nowrap;
      line-height: 0.98;
      color: var(--b-accent);
      max-width: 100%;
      transition: color 0.3s ease;
    }
    .b-struct-serving {
      font-weight: 900;
      font-variant-numeric: tabular-nums;
      line-height: 1.0;
      color: var(--b-text);
      max-width: 100%;
      overflow-wrap: break-word;
      word-break: normal;
    }
    .b-struct-wifi-block {
      display: flex;
      flex-direction: column;
      gap: calc(6px * var(--b-scale));
      max-width: 100%;
    }
    .b-struct-wifi-label {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 800;
      font-size: calc(32px * var(--b-scale));
      letter-spacing: 0.08em;
      text-transform: uppercase;
      color: var(--b-accent);
      line-height: 1.15;
    }
    .b-struct-wifi-pass {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 800;
      font-size: calc(46px * var(--b-scale));
      color: var(--b-text);
      line-height: 1.15;
      overflow-wrap: anywhere;
    }
    .b-struct-next-card {
      margin-top: calc(10px * var(--b-scale));
      width: 100%;
      box-sizing: border-box;
      padding: calc(20px * var(--b-scale)) calc(28px * var(--b-scale));
      border-radius: calc(22px * var(--b-scale));
      background: rgba(255, 255, 255, 0.10);
      border: 1px solid rgba(255, 255, 255, 0.22);
      display: flex;
      align-items: baseline;
      gap: calc(20px * var(--b-scale));
    }
    #boardStage.light-theme .b-struct-next-card {
      background: rgba(255, 255, 255, 0.84);
      border-color: rgba(15, 23, 42, 0.14);
    }
    .b-struct-qr-card {
      display: inline-flex;
      flex-direction: column;
      align-items: center;
      gap: calc(14px * var(--b-scale));
      padding: calc(18px * var(--b-scale));
      border-radius: calc(24px * var(--b-scale));
      background: #FFFFFF;
      color: #043730;
      box-shadow: 0 20px 54px rgba(0, 0, 0, 0.38);
      max-width: 100%;
      box-sizing: border-box;
    }
    .b-struct-qr-cap {
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-weight: 800;
      font-size: calc(32px * var(--b-scale));
      line-height: 1.18;
      text-align: center;
      color: #043730;
      max-width: 100%;
      overflow-wrap: break-word;
    }
    .b-struct-photo {
      width: 100%;
      aspect-ratio: 4 / 3;
      max-height: 100%;
      border-radius: calc(26px * var(--b-scale));
      object-fit: cover;
      box-shadow: 0 22px 54px rgba(0, 0, 0, 0.42);
      border: 1px solid rgba(255, 255, 255, 0.22);
      display: block;
    }
    .b-struct-clock-pill {
      position: absolute;
      top: calc(24px * var(--b-scale));
      right: calc(64px * var(--b-scale));
      font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
      font-variant-numeric: tabular-nums;
      font-size: calc(34px * var(--b-scale));
      font-weight: 800;
      color: var(--b-muted);
      z-index: 60;
      text-shadow: 0 4px 16px rgba(0, 0, 0, 0.35);
    }
    """.trimIndent()

    val BOARD_HTML_MARKUP: String = """
    <div id="castTextBoard">
      <div id="boardStage">
        <img id="boardBgImage" alt="" />
        <div id="boardBgScrim"></div>
        <div id="boardBgAnimLayer"></div>
        <div id="boardLedOverlay"></div>
        <div id="boardGrainOverlay"></div>
        <div id="boardLayersWrap"></div>
        <div id="boardCornerClock"></div>
        <div id="boardProgressWrap"><div id="boardProgressBar"></div></div>
      </div>
    </div>
    """.trimIndent()

    fun buildBoardScript(urlResolverName: String = "identityUrl"): String = """
    let boardTickTimer = null;
    let boardBurnInTimer = null;
    let boardTypeTimers = [];
    let activeBoardConfig = null;
    let boardGrainPatternUrl = null;
    let boardResizeBound = false;
    let receiverBurnInOverride = null;
    let boardBurnInOffsetX = 0;
    let boardBurnInOffsetY = 0;

    function identityUrl(u) { return u || ''; }

    function getBoardEffectiveZoom() {
      const cfgZoom = activeBoardConfig ? Number(activeBoardConfig.zoomScale || 1) : 1;
      const safeCfg = (isNaN(cfgZoom) || cfgZoom <= 0) ? 1 : cfgZoom;
      return Math.max(0.5, Math.min(2.5, safeCfg));
    }

    function applyBoardLayerTransform(isBurnInStep) {
      const wrap = document.getElementById('boardLayersWrap');
      const root = document.getElementById('castTextBoard');
      const z = getBoardEffectiveZoom();
      if (root) root.style.setProperty('--b-zoom', z.toFixed(3));
      if (!wrap) return;
      wrap.classList.toggle('burnin-shifting', !!isBurnInStep);
      wrap.style.transform = 'translate(' + boardBurnInOffsetX + 'px, ' + boardBurnInOffsetY + 'px) scale(' + z.toFixed(3) + ')';
    }

    function isBurnInGuardActive() {
      if (receiverBurnInOverride !== null) return !!receiverBurnInOverride;
      return !!(activeBoardConfig && activeBoardConfig.burnInGuard);
    }

    function applyBurnInTimer() {
      if (boardBurnInTimer) { clearInterval(boardBurnInTimer); boardBurnInTimer = null; }
      const btn = document.getElementById('burnInBtn');
      const active = isBurnInGuardActive();
      if (btn) {
        const lblText = active ? 'Guard On' : 'Guard Off';
        btn.classList.toggle('active', active);
        btn.setAttribute('aria-pressed', String(active));
        btn.setAttribute('aria-label', lblText);
        btn.setAttribute('title', lblText + ' — shift static elements subtly to protect OLED screens');
        const lblEl = btn.querySelector('.btn-lbl');
        if (lblEl) lblEl.textContent = lblText;
        else btn.textContent = lblText;
      }
      if (!active) {
        boardBurnInOffsetX = 0;
        boardBurnInOffsetY = 0;
        applyBoardLayerTransform(false);
        return;
      }
      const orbit = [[0,0], [3,2], [-2,3], [-3,-2], [2,-3]];
      let step = 0;
      applyBoardLayerTransform(false);
      boardBurnInTimer = setInterval(() => {
        step = (step + 1) % orbit.length;
        boardBurnInOffsetX = orbit[step][0];
        boardBurnInOffsetY = orbit[step][1];
        applyBoardLayerTransform(true);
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

    function isLightHex(hex) {
      const raw = String(hex || '#051612').replace('#', '');
      const full = raw.length === 3 ? raw.split('').map(c => c + c).join('') : raw;
      const n = parseInt(full, 16);
      if (isNaN(n)) return false;
      const r = (n >> 16) & 255, g = (n >> 8) & 255, b = n & 255;
      return (0.299 * r + 0.587 * g + 0.114 * b) > 165;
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
      boardBurnInOffsetX = 0;
      boardBurnInOffsetY = 0;
      const wrap = document.getElementById('boardLayersWrap');
      if (wrap) {
        wrap.classList.remove('burnin-shifting');
        wrap.style.transform = 'translate(0px, 0px) scale(1)';
      }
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
      applyBoardLayerTransform(false);
      refitBoardText();
    }

    function fitTwoWayText(el, scale, stageW, stageH) {
      if (!el || el.style.display === 'none') return;
      const parent = el.parentElement;
      const innerH = Math.max(120, stageH - 128 * scale);
      const availW = Math.max(60, (parent && parent.clientWidth > 20 ? parent.clientWidth : (stageW - 128 * scale)) - 2);
      const hShare = Number(el.dataset.fitHshare || 0.62);
      const availH = Math.max(36 * scale, innerH * hShare);
      const minPx = Number(el.dataset.fitMin || 32) * scale;
      const maxPx = Math.max(minPx, Number(el.dataset.fitMax || 160) * scale);
      let lo = minPx, hi = maxPx, best = minPx;
      for (let i = 0; i < 12; i++) {
        const mid = (lo + hi) * 0.5;
        el.style.fontSize = mid.toFixed(1) + 'px';
        if (el.scrollWidth <= availW + 1 && el.scrollHeight <= availH + 1) {
          best = mid;
          lo = mid;
        } else {
          hi = mid;
        }
      }
      el.style.fontSize = best.toFixed(1) + 'px';
    }

    function refitStructuredBoard() {
      const stage = document.getElementById('boardStage');
      if (!stage) return;
      const struct = stage.querySelector('.b-struct-stage');
      if (!struct) return;
      const w = stage.clientWidth || 1280;
      const h = stage.clientHeight || 720;
      const scale = Math.max(0.2, w / 1280);
      const innerH = Math.max(120, h - 128 * scale);
      // Size QR canvases >= 300px at 720p while fitting smaller 21:9 aspect ratios cleanly
      struct.querySelectorAll('canvas[data-struct-qr="1"]').forEach((qc) => {
        const hasCap = qc.dataset.hasCap === '1';
        const capReserve = hasCap ? 74 * scale : 24 * scale;
        const maxSideH = Math.max(120 * scale, innerH - capReserve - 24 * scale);
        const sidePane = qc.closest('.b-struct-side');
        const maxSideW = sidePane && sidePane.clientWidth > 40 ? (sidePane.clientWidth - 38 * scale) : (360 * scale);
        const target = Math.min(340 * scale, maxSideH, maxSideW);
        const clamped = Math.max(Math.min(300 * scale, maxSideH, maxSideW), target);
        qc.style.width = Math.round(clamped) + 'px';
        qc.style.height = Math.round(clamped) + 'px';
      });
      struct.querySelectorAll('.b-fit').forEach((el) => fitTwoWayText(el, scale, w, h));
      const main = struct.querySelector('.b-struct-main');
      if (main && main.scrollHeight > innerH + 2) {
        const ratio = Math.max(0.55, innerH / Math.max(1, main.scrollHeight));
        main.querySelectorAll('.b-fit').forEach((el) => {
          const minPx = Number(el.dataset.fitMin || 32) * scale;
          const cur = parseFloat(el.style.fontSize || '40');
          el.style.fontSize = Math.max(minPx, cur * ratio).toFixed(1) + 'px';
        });
      }
    }

    function refitBoardText() {
      const stage = document.getElementById('boardStage');
      if (!stage) return;
      refitStructuredBoard();
      const maxH = (stage.clientHeight || 720) * 0.44;
      stage.querySelectorAll('.b-text-box[data-autofit="1"]').forEach((box) => {
        const layer = box.closest('.b-layer');
        const base = Number(box.dataset.baseFont || 44);
        box.style.fontSize = 'calc(' + base + 'px * var(--b-scale))';
        if (!layer) return;
        let mult = 1.0;
        while (mult > 0.42 && (box.scrollWidth > layer.clientWidth + 2 || box.scrollHeight > maxH)) {
          mult *= 0.88;
          box.style.fontSize = 'calc(' + (base * mult).toFixed(1) + 'px * var(--b-scale))';
        }
      });
    }

    function formatBoardClockParts(h24, min, use24) {
      const hh = Math.max(0, Math.min(23, Number(h24 || 0)));
      const mm = String(Math.max(0, Math.min(59, Number(min || 0)))).padStart(2, '0');
      if (use24) return String(hh).padStart(2, '0') + ':' + mm;
      const ampm = hh < 12 ? 'AM' : 'PM';
      const h12 = hh === 0 ? 12 : (hh > 12 ? hh - 12 : hh);
      return h12 + ':' + mm + ' ' + ampm;
    }

    function computeBoardTargetEpochMs(c, now) {
      const d = new Date(now);
      d.setHours(Number(c.targetTimeHour || 0), Number(c.targetTimeMinute || 0), 0, 0);
      if (d.getTime() <= now + 1000) d.setDate(d.getDate() + 1);
      return d.getTime();
    }

    function formatBoardTargetTime(c, now) {
      const tMs = (c.timerRunning && c.timerEndEpochMs > 0) ? c.timerEndEpochMs : computeBoardTargetEpochMs(c, now);
      const dNow = new Date(now);
      const dTgt = new Date(tMs);
      const tomorrow = dTgt.getFullYear() !== dNow.getFullYear() || dTgt.getMonth() !== dNow.getMonth() || dTgt.getDate() !== dNow.getDate();
      const h24 = (c.timerRunning && c.timerEndEpochMs > 0) ? dTgt.getHours() : Number(c.targetTimeHour || 0);
      const min = (c.timerRunning && c.timerEndEpochMs > 0) ? dTgt.getMinutes() : Number(c.targetTimeMinute || 0);
      const tStr = formatBoardClockParts(h24, min, !!c.use24Hour);
      return tomorrow ? ('Tomorrow ' + tStr) : tStr;
    }

    function computeBoardCountdownRem(c, now) {
      if (c.timerRunning && c.timerEndEpochMs > 0) {
        return (c.timerEndEpochMs - now) / 1000;
      }
      if (c.timerEndEpochMs > 0 && c.timerPausedRemainingSec === 0) {
        return 0;
      }
      if (typeof c.timerPausedRemainingSec === 'number' && c.timerPausedRemainingSec > 0) {
        return c.timerPausedRemainingSec;
      }
      if (String(c.timerMode || '').toUpperCase() === 'COUNTDOWN_TO_TIME') {
        return Math.max(0, (computeBoardTargetEpochMs(c, now) - now) / 1000);
      }
      return Number(c.countdownDurationSec || 0);
    }

    function parseWifiQrPayload(raw) {
      if (!raw || !/^WIFI:/i.test(raw)) return null;
      const body = raw.slice(5);
      const tokens = {};
      let cur = '', esc = false;
      for (let i = 0; i < body.length; i++) {
        const ch = body.charAt(i);
        if (esc) { cur += '\\' + ch; esc = false; }
        else if (ch === '\\') { esc = true; }
        else if (ch === ';') {
          const idx = cur.indexOf(':');
          if (idx > 0) {
            tokens[cur.slice(0, idx).toUpperCase()] = cur.slice(idx + 1).replace(/\\(.)/g, '$1');
          }
          cur = '';
        } else { cur += ch; }
      }
      return { ssid: tokens.S || '', pass: tokens.P || '', sec: (tokens.T || 'WPA').toUpperCase() };
    }

    function parseScheduleTimeMin(raw, isEnd) {
      const m = String(raw || '').trim().match(/^(\d{1,2})(?::(\d{2}))?\s*(AM|PM)?(?:\s*[-–]\s*(\d{1,2})(?::(\d{2}))?\s*(AM|PM)?)?$/i);
      if (!m) return null;
      const hRawS = isEnd ? m[4] : m[1];
      if (!hRawS) return null;
      const hRaw = parseInt(hRawS, 10);
      const min = Math.max(0, Math.min(59, parseInt((isEnd ? m[5] : m[2]) || '0', 10)));
      const ampm = String((isEnd ? m[6] : m[3]) || '').toUpperCase();
      let h24 = hRaw;
      if (ampm === 'AM') h24 = hRaw === 12 ? 0 : Math.max(0, Math.min(11, hRaw));
      else if (ampm === 'PM') h24 = hRaw === 12 ? 12 : (hRaw % 12) + 12;
      else h24 = Math.max(0, Math.min(23, hRaw));
      return h24 * 60 + min;
    }

    function evaluateBoardSchedule(raw, now) {
      const rows = String(raw || '').split('\n').map(s => s.trim()).filter(Boolean).map((line) => {
        const idx = line.indexOf('|');
        const timeText = idx >= 0 ? line.slice(0, idx).trim() : '';
        const title = idx >= 0 ? line.slice(idx + 1).trim() : line;
        return {
          timeText,
          title,
          startMin: timeText ? parseScheduleTimeMin(timeText, false) : null,
          endMin: timeText ? parseScheduleTimeMin(timeText, true) : null,
        };
      }).filter(r => r.title || r.timeText);
      if (!rows.length) return { state: 'EMPTY', current: null, next: null };
      const timed = rows.filter(r => r.startMin !== null).sort((a, b) => a.startMin - b.startMin);
      if (!timed.length) return { state: 'ACTIVE', current: rows[0], next: rows[1] || null };
      const d = new Date(now);
      const nowMin = d.getHours() * 60 + d.getMinutes();
      if (nowMin < timed[0].startMin) return { state: 'BEFORE_FIRST', current: null, next: timed[0] };
      let curIdx = -1;
      for (let i = 0; i < timed.length; i++) {
        if (nowMin >= timed[i].startMin) curIdx = i;
        else break;
      }
      if (curIdx >= 0 && curIdx < timed.length - 1) {
        return { state: 'ACTIVE', current: timed[curIdx], next: timed[curIdx + 1] };
      }
      const last = timed[timed.length - 1];
      const gaps = [];
      for (let i = 0; i < timed.length - 1; i++) gaps.push(Math.max(15, timed[i + 1].startMin - timed[i].startMin));
      gaps.sort((a, b) => a - b);
      const defDur = gaps.length ? Math.max(15, Math.min(60, gaps[Math.floor(gaps.length / 2)])) : 60;
      const lastEnd = last.endMin !== null ? last.endMin : (last.startMin + defDur);
      if (nowMin >= lastEnd) return { state: 'FINISHED', current: null, next: null };
      return { state: 'ACTIVE', current: last, next: null };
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
      if (badge) els.push({ id: 'badge', kind: 'TEXT', visible: true, xPct: 0.5, yPct: hasT ? 0.14 : 0.23, widthPct: 0.52, scale: 1, text: badge, fontFamilyCss: "'JetBrains Mono', ui-monospace, monospace", fontWeightCss: 900, fontSizeSp: 17, letterSpacingEm: 0.16, lineHeightMult: 1.1, alignment: c.alignment || 'CENTER', textColorHex: c.accent || '#01E1A4', pillEnabled: true, pillColorHex: c.accent || '#01E1A4', pillOpacity: 0.18, pillRadiusDp: 99, openAnimation: c.animation || 'FADE_IN', loopTextAnimation: 'NONE' });
      if (hasT) els.push({ id: 'timer', kind: 'WIDGET', widgetKind: 'TIMER', visible: true, xPct: 0.5, yPct: 0.34, widthPct: 0.84, scale: 1, fontFamilyCss: "'JetBrains Mono', ui-monospace, monospace", fontWeightCss: 900, fontSizeSp: tm === 'CLOCK' ? 104 : 88, alignment: c.alignment || 'CENTER', textColorHex: c.accent || '#01E1A4', openAnimation: 'ZOOM_IN', loopTextAnimation: 'NONE' });
      if (title) els.push({ id: 'title', kind: 'TEXT', visible: true, xPct: 0.5, yPct: hasT ? 0.58 : 0.43, widthPct: 0.84, scale: 1, text: title, fontFamilyCss: "'Space Grotesk', sans-serif", fontWeightCss: 900, fontSizeSp: 58, letterSpacingEm: -0.025, lineHeightMult: 1.08, alignment: c.alignment || 'CENTER', textColorHex: c.textColor || '#ECFFF9', shadowEnabled: true, openAnimation: c.animation || 'FADE_IN', loopTextAnimation: 'NONE' });
      if (body) els.push({ id: 'body', kind: 'TEXT', visible: true, xPct: 0.5, yPct: hasT ? 0.74 : 0.61, widthPct: 0.82, scale: 1, text: body, fontFamilyCss: "'Inter', sans-serif", fontWeightCss: 600, fontSizeSp: 30, lineHeightMult: 1.32, alignment: c.alignment || 'CENTER', textColorHex: c.mutedColor || '#8BE0C8', openAnimation: c.animation || 'FADE_IN', loopTextAnimation: c.animation === 'MARQUEE' ? 'MARQUEE' : 'NONE' });
      if (footer) els.push({ id: 'footer', kind: 'TEXT', visible: true, xPct: 0.5, yPct: 0.87, widthPct: 0.8, scale: 1, text: footer, fontFamilyCss: "'JetBrains Mono', ui-monospace, monospace", fontWeightCss: 500, fontSizeSp: 18, alignment: c.alignment || 'CENTER', textColorHex: c.mutedColor || '#8BE0C8', openAnimation: 'FADE_IN', loopTextAnimation: 'NONE' });
      return Object.assign({}, c, { schemaVersion: 2, background: { type: 'RADIAL_GRADIENT', startHex: c.bgStart || '#084D3F', endHex: c.bgEnd || '#02100D', loopAnimation: 'NONE', motionSpeed: 1 }, elements: els });
    }

    function resolveContrastPartner(accent, isLight) {
      const a = String(accent || '#01E1A4').toUpperCase();
      if (a.indexOf('01E1A4') !== -1) return '#38BDF8';
      if (a.indexOf('38BDF8') !== -1) return '#A78BFA';
      if (a.indexOf('FF8A4C') !== -1) return '#F43F5E';
      if (a.indexOf('FF2D55') !== -1) return '#FACC15';
      if (a.indexOf('FACC15') !== -1) return '#FB7185';
      return isLight ? '#0284C7' : '#38BDF8';
    }

    function renderBgAnimationLayer(layer, bgAnim, accent, sHex, mutedCol, speed, isLight, secondaryAccent) {
      if (!layer) return;
      layer.innerHTML = '';
      const sp = Math.max(0.4, Math.min(2.2, Number(speed || 1)));
      const secCol = secondaryAccent || resolveContrastPartner(accent, isLight);
      if (bgAnim === 'MOVING_BLURS') {
        const specs = [
          { w: '58%', h: '58%', l: '-8%', t: '-10%', col: accent, anim: 'bBlobDrift1', dur: 14 },
          { w: '54%', h: '54%', l: '54%', t: '34%', col: secCol, anim: 'bBlobDrift2', dur: 17 },
          { w: '46%', h: '46%', l: '24%', t: '52%', col: mutedCol, anim: 'bBlobDrift3', dur: 20 },
        ];
        specs.forEach((b) => {
          const el = document.createElement('div');
          el.className = 'b-aurora-blob';
          el.style.width = b.w; el.style.height = b.h;
          el.style.left = b.l; el.style.top = b.t;
          el.style.background = 'radial-gradient(circle, ' + hexToRgba(b.col, isLight ? 0.65 : 0.85) + ' 0%, transparent 70%)';
          el.style.animation = b.anim + ' ' + (b.dur / sp).toFixed(1) + 's ease-in-out infinite';
          layer.appendChild(el);
        });
      } else if (bgAnim === 'M3_SHAPES') {
        const shapes = [
          { w: '24%', h: '20%', l: '5%', t: '8%', r: '9999px', anim: 'bShapeFloatA', dur: 12, col: accent },
          { w: '18%', h: '32%', l: '77%', t: '12%', r: '34%', anim: 'bShapeFloatB', dur: 14, col: secCol },
          { w: '22%', h: '38%', l: '74%', t: '62%', r: '50%', anim: 'bShapeSpinSlow', dur: 26, col: accent },
          { w: '16%', h: '28%', l: '9%', t: '64%', r: '26%', anim: 'bShapeFloatB', dur: 16, col: secCol },
          { w: '11%', h: '19%', l: '44%', t: '6%', r: '50%', anim: 'bShapeFloatA', dur: 10, col: secCol },
        ];
        shapes.forEach((s) => {
          const el = document.createElement('div');
          el.className = 'b-m3-shape';
          el.style.width = s.w; el.style.height = s.h;
          el.style.left = s.l; el.style.top = s.t;
          el.style.borderRadius = s.r;
          el.style.background = 'linear-gradient(135deg, ' + hexToRgba(s.col, isLight ? 0.34 : 0.42) + ', ' + hexToRgba(s.col, isLight ? 0.14 : 0.18) + ')';
          el.style.border = 'calc(2.2px * var(--b-scale)) solid ' + hexToRgba(s.col, 0.85);
          el.style.boxShadow = '0 10px 28px ' + hexToRgba(s.col, isLight ? 0.18 : 0.28);
          el.style.animation = s.anim + ' ' + (s.dur / sp).toFixed(1) + 's ease-in-out infinite';
          layer.appendChild(el);
        });
      } else if (bgAnim === 'BOKEH_GLOW') {
        const orbs = [
          { sz: '14%', l: '12%', t: '18%', dur: 9, d: 0 },
          { sz: '9.5%', l: '28%', t: '68%', dur: 11, d: 1.4 },
          { sz: '16%', l: '72%', t: '24%', dur: 13, d: 0.7 },
          { sz: '11%', l: '84%', t: '64%', dur: 10, d: 2.1 },
          { sz: '7.5%', l: '52%', t: '14%', dur: 8.5, d: 0.9 },
          { sz: '12.5%', l: '48%', t: '76%', dur: 12.5, d: 1.9 },
          { sz: '8.5%', l: '18%', t: '44%', dur: 9.5, d: 2.8 },
        ];
        orbs.forEach((o, i) => {
          const el = document.createElement('div');
          el.className = 'b-bokeh-orb';
          el.style.width = o.sz; el.style.aspectRatio = '1 / 1';
          el.style.left = o.l; el.style.top = o.t;
          const col = i % 2 === 0 ? accent : secCol;
          el.style.background = 'radial-gradient(circle, ' + hexToRgba(col, 0.82) + ' 0%, ' + hexToRgba(col, 0.34) + ' 55%, ' + hexToRgba(col, 0.0) + ' 74%)';
          el.style.border = 'calc(1.6px * var(--b-scale)) solid ' + hexToRgba(col, 0.72);
          el.style.boxShadow = '0 0 calc(20px * var(--b-scale)) ' + hexToRgba(col, 0.38);
          el.style.animation = 'bBokehRise ' + (o.dur / sp).toFixed(1) + 's ease-in-out ' + o.d + 's infinite';
          layer.appendChild(el);
        });
      } else if (bgAnim === 'PULSE_WAVE') {
        const core = document.createElement('div');
        core.className = 'b-pulse-core';
        core.style.background = 'radial-gradient(circle, ' + hexToRgba(accent, isLight ? 0.28 : 0.38) + ' 0%, ' + hexToRgba(secCol, isLight ? 0.14 : 0.18) + ' 45%, transparent 72%)';
        layer.appendChild(core);
        [0, 1.35, 2.7, 4.05].forEach((delay, idx) => {
          const ring = document.createElement('div');
          const rCol = idx % 2 === 0 ? accent : secCol;
          ring.className = 'b-pulse-ring';
          ring.style.borderColor = rCol;
          ring.style.boxShadow = '0 0 calc(22px * var(--b-scale)) ' + hexToRgba(rCol, 0.55) + ', inset 0 0 calc(14px * var(--b-scale)) ' + hexToRgba(rCol, 0.25);
          ring.style.animation = 'bWaveExpand ' + (5.4 / sp).toFixed(1) + 's ease-out ' + (delay / sp).toFixed(2) + 's infinite';
          layer.appendChild(ring);
        });
      }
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
      const bgAnimLayer = document.getElementById('boardBgAnimLayer');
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
      const isLight = isLightHex(sHex);
      const secondaryAccent = c.secondaryAccent || resolveContrastPartner(accent, isLight);
      stage.classList.toggle('light-theme', isLight);

      const layoutName = String(c.layout || 'CUSTOM').toUpperCase();
      const addonKind = String(c.addonKind || 'NONE').toUpperCase();
      const isStruct = layoutName !== 'CUSTOM';
      const photoUri = bg.imageDataUri ? bg.imageDataUri : (bg.imagePath ? $urlResolverName(bg.imagePath) : '');
      const usesSplitPhoto = isStruct && !!photoUri && (layoutName === 'WELCOME_SPLIT' || addonKind === 'PHOTO');

      bgImg.style.display = 'none';
      bgScrim.style.display = 'none';
      if (bgType === 'SOLID') {
        stage.style.background = sHex;
      } else if (bgType === 'LINEAR_GRADIENT') {
        stage.style.background = 'linear-gradient(' + (bg.angleDeg || 145) + 'deg, ' + sHex + ' 0%, ' + mHex + ' 48%, ' + eHex + ' 100%)';
      } else if (bgType === 'IMAGE' && photoUri && !usesSplitPhoto) {
        stage.style.background = eHex;
        bgImg.src = photoUri;
        bgImg.style.display = 'block';
        bgScrim.style.opacity = String(typeof bg.imageScrimOpacity === 'number' ? bg.imageScrimOpacity : 0.45);
        bgScrim.style.display = 'block';
      } else {
        stage.style.background = 'radial-gradient(circle at 50% 24%, ' + sHex + ' 0%, ' + mHex + ' 52%, ' + eHex + ' 100%)';
      }

      // Type 2A: Looping Background Animation
      const bgAnim = (bg.loopAnimation || 'NONE').toUpperCase();
      const motionSpeed = Math.max(0.4, Math.min(2.2, Number(bg.motionSpeed || 1.0)));
      renderBgAnimationLayer(bgAnimLayer, bgAnim, accent, sHex, mutedCol, motionSpeed, isLight, secondaryAccent);

      // High-contrast Grid + Glowing Dots (with optional GRID_DRIFT motion) & Film Grain overlays
      const showLed = !!(bg.ledGridEnabled || bgAnim === 'GRID_DRIFT');
      ledEl.style.display = showLed ? 'block' : 'none';
      if (showLed) {
        const op = typeof bg.ledGridOpacity === 'number' ? bg.ledGridOpacity : 0.24;
        const lineAlpha = Math.max(0.20, Math.min(0.36, op));
        const dotAlpha = Math.max(0.50, Math.min(0.75, op * 2.2));
        ledEl.style.backgroundImage =
          'radial-gradient(circle, ' + hexToRgba(accent, dotAlpha) + ' 1.6px, transparent 1.6px), ' +
          'linear-gradient(to right, ' + hexToRgba(accent, lineAlpha) + ' 1px, transparent 1px), ' +
          'linear-gradient(to bottom, ' + hexToRgba(accent, lineAlpha) + ' 1px, transparent 1px)';
        ledEl.style.backgroundSize = '24px 24px';
        ledEl.style.animation = bgAnim === 'GRID_DRIFT'
          ? ('bGridDrift ' + (2.6 / motionSpeed).toFixed(2) + 's linear infinite')
          : 'none';
      } else {
        ledEl.style.animation = 'none';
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
      stage.classList.remove('tr-fade', 'tr-slide', 'tr-zoom');
      void stage.offsetWidth;
      if (tr === 'FADE') stage.classList.add('tr-fade');
      else if (tr === 'SLIDE') stage.classList.add('tr-slide');
      else if (tr === 'ZOOM') stage.classList.add('tr-zoom');

      // Render Structured Layout OR Legacy Custom Multi-Element Layers
      layersWrap.innerHTML = '';
      const tm = (c.timerMode || 'NONE').toUpperCase();
      const timerNodes = [];
      const clockNodes = [];
      const glassOn = !!bg.glassEnabled;
      const isCountdown = tm === 'COUNTDOWN' || tm === 'COUNTDOWN_TO_TIME';
      const useWarn = c.timerWarnings !== false;
      const allowOt = !!c.allowOvertime;
      const finishedTxt = (c.timerFinishedText || 'Starting now').trim();
      const totalDurSec = Math.max(1, Number(c.countdownDurationSec || 300));

      let structUpdater = null;
      let structHasClock = false;

      if (isStruct) {
        const els = Array.isArray(c.elements) ? c.elements : [];
        const findById = (id) => els.find(e => e && e.id === id) || null;
        const findWidget = (wk) => els.find(e => e && e.kind === 'WIDGET' && String(e.widgetKind || '').toUpperCase() === wk) || null;
        const titleEl = findById('title');
        const bodyEl = findById('body');
        const badgeEl = findById('badge');
        const qrEl = findWidget('QR_CODE');
        const embedEl = findWidget('EMBED_LINK');
        const agendaEl = findWidget('AGENDA');
        const titleFont = (titleEl && titleEl.fontFamilyCss) || "'Space Grotesk', sans-serif";
        const bodyFont = (bodyEl && bodyEl.fontFamilyCss) || "'Plus Jakarta Sans', 'Inter', sans-serif";
        const titleText = (titleEl && titleEl.text ? titleEl.text : (fallbackTitle || '')).trim();
        const bodyText = (bodyEl && bodyEl.text ? bodyEl.text : '').trim();
        const shadowCss = (!isLight && (!titleEl || titleEl.shadowEnabled !== false)) ? '0 10px 30px rgba(0,0,0,0.42)' : 'none';

        const struct = document.createElement('div');
        struct.className = 'b-struct-stage';

        // Full-screen web page add-on when not shown as QR
        const embedUrlRaw = (embedEl && embedEl.embedUrl) ? String(embedEl.embedUrl).trim() : '';
        const embedIsSafe = /^https?:\/\//i.test(embedUrlRaw);
        if (addonKind === 'WEB_PAGE' && !c.embedAsQr) {
          struct.classList.add('is-embed-full');
          const card = document.createElement('div');
          card.className = 'b-embed-card';
          if (embedIsSafe) {
            const wrap = document.createElement('div');
            wrap.className = 'b-embed-frame-wrap';
            const iframe = document.createElement('iframe');
            iframe.className = 'b-embed-frame';
            iframe.src = embedUrlRaw;
            iframe.setAttribute('sandbox', 'allow-scripts allow-same-origin allow-presentation allow-popups');
            iframe.setAttribute('allowfullscreen', 'true');
            iframe.setAttribute('referrerpolicy', 'no-referrer-when-downgrade');
            wrap.appendChild(iframe);
            card.appendChild(wrap);
          } else {
            const empty = document.createElement('div');
            empty.className = 'b-embed-empty';
            const ttl = document.createElement('div');
            ttl.className = 'b-struct-title b-fit';
            ttl.dataset.fitMin = '40'; ttl.dataset.fitMax = '110'; ttl.dataset.fitHshare = '0.5';
            ttl.textContent = titleText || 'Web Page';
            empty.appendChild(ttl);
            card.appendChild(empty);
          }
          struct.appendChild(card);
          layersWrap.appendChild(struct);
        } else {
          const main = document.createElement('div');
          const isLeftLayout = layoutName === 'LEFT_ANNOUNCEMENT' || layoutName === 'WIFI_SPLIT' || layoutName === 'SCHEDULE_TWO_LEVEL';
          main.className = 'b-struct-main ' + (isLeftLayout ? 'is-left' : 'is-centered');

          const makeQrSide = (matrix, qSize, caption) => {
            const side = document.createElement('div');
            side.className = 'b-struct-side';
            const card = document.createElement('div');
            card.className = 'b-struct-qr-card';
            const qc = document.createElement('canvas');
            qc.dataset.structQr = '1';
            qc.dataset.hasCap = caption ? '1' : '0';
            drawQrCanvas(qc, matrix || '', Number(qSize || 0));
            card.appendChild(qc);
            if (caption) {
              const cap = document.createElement('div');
              cap.className = 'b-struct-qr-cap';
              cap.textContent = caption;
              card.appendChild(cap);
            }
            side.appendChild(card);
            return side;
          };

          let builtSide = null;
          const hasQrMatrix = !!(qrEl && Number(qrEl.qrSize || 0) > 0 && qrEl.qrMatrix);

          if (layoutName === 'CENTERED_TIMER') {
            const kicker = document.createElement('div');
            kicker.className = 'b-struct-kicker b-fit';
            kicker.dataset.fitMin = '32'; kicker.dataset.fitMax = '54'; kicker.dataset.fitHshare = '0.16';
            kicker.textContent = titleText ? (titleText + ' starts in') : 'Starting in';
            const tEl = document.createElement('div');
            tEl.className = 'b-struct-timer b-fit';
            tEl.dataset.fitMin = '110'; tEl.dataset.fitMax = '350'; tEl.dataset.fitHshare = bodyText ? '0.52' : '0.66';
            tEl.style.textShadow = shadowCss;
            const doneEl = document.createElement('div');
            doneEl.className = 'b-struct-title b-fit';
            doneEl.dataset.fitMin = '48'; doneEl.dataset.fitMax = '160'; doneEl.dataset.fitHshare = bodyText ? '0.56' : '0.78';
            doneEl.style.fontFamily = titleFont;
            doneEl.style.textShadow = shadowCss;
            doneEl.textContent = finishedTxt || 'Starting now';
            doneEl.style.display = 'none';
            main.appendChild(kicker);
            main.appendChild(tEl);
            main.appendChild(doneEl);
            if (bodyText) {
              const det = document.createElement('div');
              det.className = 'b-struct-detail b-fit';
              det.dataset.fitMin = '32'; det.dataset.fitMax = '54'; det.dataset.fitHshare = '0.24';
              det.style.fontFamily = bodyFont;
              det.textContent = bodyText;
              main.appendChild(det);
            }
            let lastDone = null;
            structUpdater = (now) => {
              const rem = computeBoardCountdownRem(c, now);
              const isDone = rem <= 0 && !allowOt;
              tEl.classList.remove('b-warn', 'b-urgent');
              tEl.style.color = accent;
              if (isDone) {
                kicker.style.display = 'none';
                tEl.style.display = 'none';
                doneEl.style.display = 'block';
              } else {
                kicker.style.display = 'block';
                tEl.style.display = 'block';
                doneEl.style.display = 'none';
                tEl.textContent = rem <= 0 ? ('-' + fmtBoardClock(Math.floor(Math.abs(rem)))) : fmtBoardClock(Math.ceil(rem));
                if (useWarn && rem <= 15) tEl.classList.add('b-urgent');
                else if (useWarn && rem <= 60) tEl.classList.add('b-warn');
              }
              if (lastDone !== isDone) { lastDone = isDone; refitStructuredBoard(); }
            };
          } else if (layoutName === 'TIMER_QR') {
            const kicker = document.createElement('div');
            kicker.className = 'b-struct-kicker b-fit';
            kicker.dataset.fitMin = '32'; kicker.dataset.fitMax = '54'; kicker.dataset.fitHshare = '0.16';
            kicker.textContent = (titleText && titleText.toUpperCase() !== 'Q&A') ? (titleText + ' in') : 'Q&A in';
            const tEl = document.createElement('div');
            tEl.className = 'b-struct-timer b-fit';
            tEl.dataset.fitMin = '110'; tEl.dataset.fitMax = '350'; tEl.dataset.fitHshare = bodyText ? '0.52' : '0.66';
            tEl.style.textShadow = shadowCss;
            const liveTitle = document.createElement('div');
            liveTitle.className = 'b-struct-title b-fit';
            liveTitle.dataset.fitMin = '48'; liveTitle.dataset.fitMax = '150'; liveTitle.dataset.fitHshare = bodyText ? '0.54' : '0.76';
            liveTitle.style.fontFamily = titleFont;
            liveTitle.style.textShadow = shadowCss;
            liveTitle.textContent = finishedTxt || 'Ask your questions';
            liveTitle.style.display = 'none';
            main.appendChild(kicker);
            main.appendChild(tEl);
            main.appendChild(liveTitle);
            if (bodyText) {
              const det = document.createElement('div');
              det.className = 'b-struct-detail b-fit';
              det.dataset.fitMin = '32'; det.dataset.fitMax = '52'; det.dataset.fitHshare = '0.24';
              det.style.fontFamily = bodyFont;
              det.textContent = bodyText;
              main.appendChild(det);
            }
            if (hasQrMatrix) {
              builtSide = makeQrSide(qrEl.qrMatrix, qrEl.qrSize, (qrEl.text || '').trim());
              builtSide.style.display = 'none';
            }
            let lastQaLive = null;
            structUpdater = (now) => {
              const rem = computeBoardCountdownRem(c, now);
              const qaLive = rem <= 0;
              tEl.classList.remove('b-warn', 'b-urgent');
              tEl.style.color = accent;
              if (qaLive) {
                kicker.style.display = 'none';
                tEl.style.display = 'none';
                liveTitle.style.display = 'block';
                if (builtSide) {
                  builtSide.style.display = 'flex';
                  struct.classList.add('has-split');
                  main.classList.remove('is-centered');
                  main.classList.add('is-left');
                }
              } else {
                kicker.style.display = 'block';
                tEl.style.display = 'block';
                liveTitle.style.display = 'none';
                if (builtSide) builtSide.style.display = 'none';
                struct.classList.remove('has-split');
                main.classList.add('is-centered');
                main.classList.remove('is-left');
                tEl.textContent = fmtBoardClock(Math.ceil(rem));
                if (useWarn && rem <= 15) tEl.classList.add('b-urgent');
                else if (useWarn && rem <= 60) tEl.classList.add('b-warn');
              }
              if (lastQaLive !== qaLive) { lastQaLive = qaLive; refitStructuredBoard(); }
            };
          } else if (layoutName === 'LARGE_TIME') {
            const headEl = document.createElement('div');
            headEl.className = 'b-struct-title b-fit';
            headEl.dataset.fitMin = '48'; headEl.dataset.fitMax = '140'; headEl.dataset.fitHshare = '0.36';
            headEl.style.fontFamily = titleFont;
            headEl.style.textShadow = shadowCss;
            const remEl = document.createElement('div');
            remEl.className = 'b-struct-timer b-fit';
            remEl.dataset.fitMin = '88'; remEl.dataset.fitMax = '240'; remEl.dataset.fitHshare = bodyText ? '0.38' : '0.48';
            remEl.style.textShadow = shadowCss;
            main.appendChild(headEl);
            main.appendChild(remEl);
            if (bodyText) {
              const det = document.createElement('div');
              det.className = 'b-struct-detail b-fit';
              det.dataset.fitMin = '32'; det.dataset.fitMax = '52'; det.dataset.fitHshare = '0.22';
              det.style.fontFamily = bodyFont;
              det.textContent = bodyText;
              main.appendChild(det);
            }
            let prevLen = -1;
            structUpdater = (now) => {
              const prefix = titleText || 'Back at';
              const headStr = prefix + ' ' + formatBoardTargetTime(c, now);
              if (headEl.textContent !== headStr) headEl.textContent = headStr;
              const rem = computeBoardCountdownRem(c, now);
              remEl.textContent = rem <= 0 ? (finishedTxt || 'Starting now') : fmtBoardClock(Math.ceil(rem));
              if (prevLen !== headStr.length) { prevLen = headStr.length; refitStructuredBoard(); }
            };
          } else if (layoutName === 'WIFI_SPLIT') {
            const parsed = qrEl ? parseWifiQrPayload(qrEl.qrPayload) : null;
            const ssid = (parsed && parsed.ssid) ? parsed.ssid : (titleText || 'Guest Wi-Fi');
            const pass = parsed ? (parsed.sec === 'OPEN' || parsed.sec === 'NOPASS' ? 'Open network' : (parsed.pass || '')) : (bodyText || '');
            const netBlock = document.createElement('div');
            netBlock.className = 'b-struct-wifi-block';
            const netLbl = document.createElement('div');
            netLbl.className = 'b-struct-wifi-label';
            netLbl.textContent = 'NETWORK';
            const netVal = document.createElement('div');
            netVal.className = 'b-struct-title b-fit';
            netVal.dataset.fitMin = '44'; netVal.dataset.fitMax = '128'; netVal.dataset.fitHshare = pass ? '0.46' : '0.70';
            netVal.style.fontFamily = titleFont;
            netVal.style.textShadow = shadowCss;
            netVal.textContent = ssid;
            netBlock.appendChild(netLbl);
            netBlock.appendChild(netVal);
            main.appendChild(netBlock);
            if (pass) {
              const pBlock = document.createElement('div');
              pBlock.className = 'b-struct-wifi-block';
              const pLbl = document.createElement('div');
              pLbl.className = 'b-struct-wifi-label';
              pLbl.textContent = 'PASSWORD';
              const pVal = document.createElement('div');
              pVal.className = 'b-struct-wifi-pass b-fit';
              pVal.dataset.fitMin = '34'; pVal.dataset.fitMax = '64'; pVal.dataset.fitHshare = '0.26';
              pVal.textContent = pass;
              pBlock.appendChild(pLbl);
              pBlock.appendChild(pVal);
              main.appendChild(pBlock);
            }
            if (hasQrMatrix) {
              builtSide = makeQrSide(qrEl.qrMatrix, qrEl.qrSize, (qrEl.text || '').trim());
            }
          } else if (layoutName === 'SCHEDULE_TWO_LEVEL') {
            const rawAgenda = agendaEl ? (agendaEl.text || '') : '';
            const kickerEl = document.createElement('div');
            kickerEl.className = 'b-struct-kicker b-fit';
            kickerEl.dataset.fitMin = '32'; kickerEl.dataset.fitMax = '46'; kickerEl.dataset.fitHshare = '0.14';
            const curEl = document.createElement('div');
            curEl.className = 'b-struct-title b-fit';
            curEl.dataset.fitMin = '44'; curEl.dataset.fitMax = '136'; curEl.dataset.fitHshare = '0.50';
            curEl.style.fontFamily = titleFont;
            curEl.style.textShadow = shadowCss;
            const nextCard = document.createElement('div');
            nextCard.className = 'b-struct-next-card';
            const nextK = document.createElement('span');
            nextK.className = 'b-struct-kicker';
            nextK.textContent = 'NEXT';
            const nextT = document.createElement('span');
            nextT.style.fontFamily = "'JetBrains Mono', ui-monospace, monospace";
            nextT.style.fontWeight = '800';
            nextT.style.fontSize = 'calc(38px * var(--b-scale))';
            nextT.style.color = accent;
            nextT.style.flexShrink = '0';
            const nextV = document.createElement('span');
            nextV.className = 'b-struct-detail b-fit';
            nextV.dataset.fitMin = '32'; nextV.dataset.fitMax = '48'; nextV.dataset.fitHshare = '0.18';
            nextV.style.fontFamily = bodyFont;
            nextV.style.color = textCol;
            nextCard.appendChild(nextK);
            nextCard.appendChild(nextT);
            nextCard.appendChild(nextV);
            main.appendChild(kickerEl);
            main.appendChild(curEl);
            main.appendChild(nextCard);
            let lastSchedKey = '';
            structUpdater = (now) => {
              const ev = evaluateBoardSchedule(rawAgenda, now);
              const key = ev.state + '|' + (ev.current ? ev.current.timeText + ':' + ev.current.title : '') + '|' + (ev.next ? ev.next.timeText + ':' + ev.next.title : '');
              if (key === lastSchedKey) return;
              lastSchedKey = key;
              if (ev.state === 'EMPTY') {
                kickerEl.style.display = 'none';
                curEl.textContent = titleText || 'No schedule items';
                nextCard.style.display = 'none';
              } else if (ev.state === 'BEFORE_FIRST') {
                kickerEl.style.display = 'block';
                kickerEl.textContent = 'NEXT' + (ev.next && ev.next.timeText ? (' · ' + ev.next.timeText) : '');
                curEl.textContent = ev.next ? ev.next.title : '';
                nextCard.style.display = 'none';
              } else if (ev.state === 'FINISHED') {
                kickerEl.style.display = 'none';
                curEl.textContent = 'All done for today';
                nextCard.style.display = 'none';
              } else {
                kickerEl.style.display = 'block';
                kickerEl.textContent = 'NOW' + (ev.current && ev.current.timeText ? (' · ' + ev.current.timeText) : '');
                curEl.textContent = ev.current ? ev.current.title : '';
                if (ev.next) {
                  nextCard.style.display = 'flex';
                  nextT.textContent = ev.next.timeText || '';
                  nextT.style.display = ev.next.timeText ? 'inline' : 'none';
                  nextV.textContent = ev.next.title || '';
                } else {
                  nextCard.style.display = 'none';
                }
              }
              refitStructuredBoard();
            };
          } else if (layoutName === 'DND_MESSAGE') {
            const ttl = document.createElement('div');
            ttl.className = 'b-struct-title b-fit';
            ttl.dataset.fitMin = '48'; ttl.dataset.fitMax = '160'; ttl.dataset.fitHshare = (c.dndHasEndTime || bodyText) ? '0.56' : '0.80';
            ttl.style.fontFamily = titleFont;
            ttl.style.textShadow = shadowCss;
            ttl.textContent = titleText || 'Do not disturb';
            main.appendChild(ttl);
            if (c.dndHasEndTime) {
              const untilEl = document.createElement('div');
              untilEl.className = 'b-struct-detail b-fit';
              untilEl.dataset.fitMin = '34'; untilEl.dataset.fitMax = '64'; untilEl.dataset.fitHshare = '0.22';
              untilEl.style.fontFamily = bodyFont;
              untilEl.style.color = accent;
              untilEl.textContent = 'Until ' + formatBoardTargetTime(c, Date.now());
              main.appendChild(untilEl);
              structUpdater = (now) => {
                untilEl.textContent = 'Until ' + formatBoardTargetTime(c, now);
              };
            }
            if (bodyText) {
              const det = document.createElement('div');
              det.className = 'b-struct-detail b-fit';
              det.dataset.fitMin = '32'; det.dataset.fitMax = '52'; det.dataset.fitHshare = '0.22';
              det.style.fontFamily = bodyFont;
              det.textContent = bodyText;
              main.appendChild(det);
            }
          } else if (layoutName === 'NOW_SERVING') {
            const kEl = document.createElement('div');
            kEl.className = 'b-struct-kicker b-fit';
            kEl.dataset.fitMin = '32'; kEl.dataset.fitMax = '48'; kEl.dataset.fitHshare = '0.16';
            kEl.textContent = (badgeEl && badgeEl.text && badgeEl.text.trim()) ? badgeEl.text.trim() : 'NOW SERVING';
            const numEl = document.createElement('div');
            numEl.className = 'b-struct-serving b-fit';
            const isShort = (titleText || '42').length <= 6;
            numEl.dataset.fitMin = '48';
            numEl.dataset.fitMax = isShort ? '280' : '150';
            numEl.dataset.fitHshare = bodyText ? '0.58' : '0.76';
            numEl.style.fontFamily = titleFont;
            numEl.style.textShadow = shadowCss;
            numEl.textContent = titleText || '1';
            main.appendChild(kEl);
            main.appendChild(numEl);
            if (bodyText) {
              const det = document.createElement('div');
              det.className = 'b-struct-detail b-fit';
              det.dataset.fitMin = '32'; det.dataset.fitMax = '52'; det.dataset.fitHshare = '0.22';
              det.style.fontFamily = bodyFont;
              det.textContent = bodyText;
              main.appendChild(det);
            }
          } else {
            // LEFT_ANNOUNCEMENT or WELCOME_SPLIT
            if (titleText) {
              const ttl = document.createElement('div');
              ttl.className = 'b-struct-title b-fit';
              ttl.dataset.fitMin = '44'; ttl.dataset.fitMax = '160'; ttl.dataset.fitHshare = bodyText ? '0.58' : '0.84';
              ttl.style.fontFamily = titleFont;
              ttl.style.textShadow = shadowCss;
              ttl.textContent = titleText;
              main.appendChild(ttl);
            }
            if (bodyText) {
              const det = document.createElement('div');
              det.className = 'b-struct-detail b-fit';
              det.dataset.fitMin = '32'; det.dataset.fitMax = '56'; det.dataset.fitHshare = titleText ? '0.32' : '0.80';
              det.style.fontFamily = bodyFont;
              det.textContent = bodyText;
              main.appendChild(det);
            }
          }

          // Optional right-hand add-on pane (max 1 add-on, skipped if layout already uses split side)
          if (!builtSide) {
            if (addonKind === 'PHOTO' || (layoutName === 'WELCOME_SPLIT' && photoUri)) {
              if (photoUri) {
                builtSide = document.createElement('div');
                builtSide.className = 'b-struct-side';
                const img = document.createElement('img');
                img.className = 'b-struct-photo';
                img.src = photoUri;
                img.alt = '';
                builtSide.appendChild(img);
              }
            } else if (addonKind === 'QR_CODE' && hasQrMatrix) {
              builtSide = makeQrSide(qrEl.qrMatrix, qrEl.qrSize, (qrEl.text || '').trim());
            } else if (addonKind === 'WEB_PAGE' && c.embedAsQr && hasQrMatrix) {
              builtSide = makeQrSide(qrEl.qrMatrix, qrEl.qrSize, (qrEl.text || (embedEl && embedEl.embedLabel) || '').trim());
            }
          }

          if (builtSide && builtSide.style.display !== 'none') {
            struct.classList.add('has-split');
            main.classList.remove('is-centered');
            main.classList.add('is-left');
          }
          struct.appendChild(main);
          if (builtSide) struct.appendChild(builtSide);

          if (addonKind === 'CLOCK') {
            structHasClock = true;
            const cPill = document.createElement('div');
            cPill.className = 'b-struct-clock-pill';
            cPill.id = 'boardStructClock';
            struct.appendChild(cPill);
          }

          layersWrap.appendChild(struct);
          refitStructuredBoard();
          if (document.fonts && document.fonts.ready) {
            document.fonts.ready.then(() => refitStructuredBoard());
          }
        }

        const showBar = isCountdown && c.showProgressBar !== false;
        cornerEl.style.display = 'none';
        progressWrapEl.style.display = showBar ? 'block' : 'none';

        const updateStructuredDynamic = () => {
          const now = Date.now();
          if (structUpdater) structUpdater(now);
          if (structHasClock) {
            const cPill = document.getElementById('boardStructClock');
            if (cPill) {
              const dNow = new Date(now);
              cPill.textContent = formatBoardClockParts(dNow.getHours(), dNow.getMinutes(), !!c.use24Hour);
            }
          }
          if (showBar) {
            const rem = computeBoardCountdownRem(c, now);
            if (rem <= 0) {
              progressBarEl.style.width = '0%';
              progressBarEl.style.backgroundColor = useWarn ? '#FF3B30' : accent;
            } else {
              if (useWarn && rem <= 15) progressBarEl.style.backgroundColor = '#FF3B30';
              else if (useWarn && rem <= 60) progressBarEl.style.backgroundColor = '#FACC15';
              else progressBarEl.style.backgroundColor = accent;
              const pct = Math.max(0, Math.min(100, (rem / totalDurSec) * 100));
              progressBarEl.style.width = pct.toFixed(2) + '%';
            }
          }
        };

        updateStructuredDynamic();
        if (structUpdater || structHasClock || showBar) {
          boardTickTimer = setInterval(updateStructuredDynamic, 450);
        }
      } else {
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
          layer.style.setProperty('--el-sc', String(sc));
          layer.style.transform = 'translate(-50%, -50%) scale(' + sc + ')';

          const align = (el.alignment || 'CENTER').toLowerCase();
          layer.style.textAlign = align === 'left' ? 'left' : align === 'right' ? 'right' : 'center';

          const legacyAnim = (el.animation || 'NONE').toUpperCase();
          const openAnim = el.openAnimation ? String(el.openAnimation).toUpperCase() : (
            legacyAnim === 'FADE_IN' ? 'FADE_IN' :
            legacyAnim === 'SLIDE_UP' ? 'SLIDE_UP' :
            legacyAnim === 'ZOOM_IN' ? 'ZOOM_IN' :
            legacyAnim === 'TYPEWRITER' ? 'TYPEWRITER' :
            legacyAnim === 'MARQUEE' ? 'NONE' : 'FADE_IN'
          );
          const loopAnim = el.loopTextAnimation ? String(el.loopTextAnimation).toUpperCase() : (
            legacyAnim === 'PULSE_GLOW' ? 'PULSE_GLOW' :
            legacyAnim === 'MARQUEE' ? 'MARQUEE' : 'NONE'
          );

          const stagger = Math.min(0.32, idx * 0.06).toFixed(2) + 's';
          if (openAnim === 'FADE_IN') layer.style.animation = 'bElFade 0.65s ease-out ' + stagger + ' both';
          else if (openAnim === 'SLIDE_UP') layer.style.animation = 'bElSlide 0.65s cubic-bezier(0.22,1,0.36,1) ' + stagger + ' both';
          else if (openAnim === 'ZOOM_IN') layer.style.animation = 'bElZoom 0.58s cubic-bezier(0.22,1,0.36,1) ' + stagger + ' both';
          else if (openAnim === 'POP_BOUNCE') layer.style.animation = 'bElBounce 0.78s cubic-bezier(0.22,1,0.36,1) ' + stagger + ' both';
          else if (openAnim === 'WIPE_REVEAL') layer.style.animation = 'bElWipe 0.72s cubic-bezier(0.22,1,0.36,1) ' + stagger + ' both';
          else if (openAnim === 'FLIP_IN') layer.style.animation = 'bElFlip 0.72s cubic-bezier(0.22,1,0.36,1) ' + stagger + ' both';

          const loopWrap = document.createElement('div');
          loopWrap.className = 'b-loop-inner';
          const lDur = (v) => (v / motionSpeed).toFixed(2) + 's';
          if (loopAnim === 'FLOAT') loopWrap.style.animation = 'bLoopFloat ' + lDur(3.6) + ' ease-in-out infinite';
          else if (loopAnim === 'PULSE_GLOW') loopWrap.style.animation = 'bPulseGlow ' + lDur(2.4) + ' ease-in-out infinite';
          else if (loopAnim === 'SHIMMER') loopWrap.style.animation = 'bLoopShimmer ' + lDur(2.8) + ' ease-in-out infinite';
          else if (loopAnim === 'JIGGLE') loopWrap.style.animation = 'bLoopJiggle ' + lDur(1.8) + ' ease-in-out infinite';
          else if (loopAnim === 'RAINBOW') loopWrap.style.animation = 'bLoopRainbow ' + lDur(4.2) + ' linear infinite';

          if (kind === 'SHAPE') {
            layer.style.height = ((el.heightPct || 0.14) * 100) + '%';
            const shape = document.createElement('div');
            shape.className = 'b-shape' + (glassOn ? ' glass' : '');
            const st = (el.shapeType || 'ROUNDED_RECT').toUpperCase();
            shape.style.background = hexToRgba(el.fillColorHex || accent, el.fillOpacity != null ? el.fillOpacity : 0.18);
            const bw = Number(el.borderWidthPx || 0);
            if (bw > 0) shape.style.border = 'calc(' + bw + 'px * var(--b-scale)) solid ' + (el.borderColorHex || accent);
            shape.style.borderRadius = st === 'PILL' ? '9999px' : st === 'CIRCLE' ? '50%' : st === 'DIVIDER' ? '9999px' : 'calc(24px * var(--b-scale))';
            if (st === 'DIVIDER') layer.style.height = 'calc(8px * var(--b-scale))';
            loopWrap.style.height = '100%';
            loopWrap.appendChild(shape);
            layer.appendChild(loopWrap);
            layersWrap.appendChild(layer);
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
              loopWrap.appendChild(card);
              layer.appendChild(loopWrap);
            } else if (wk === 'CLOCK') {
              const cEl = document.createElement('div');
              cEl.style.fontFamily = el.fontFamilyCss || "'JetBrains Mono', ui-monospace, monospace";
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
              loopWrap.appendChild(cEl);
              loopWrap.appendChild(dEl);
              layer.appendChild(loopWrap);
              clockNodes.push({ timeEl: cEl, dateEl: dEl, use24: !!el.use24Hour, showSec: !!el.showSeconds, showDate: el.showDate !== false });
            } else if (wk === 'TIMER') {
              const tEl = document.createElement('div');
              tEl.style.fontFamily = el.fontFamilyCss || "'JetBrains Mono', ui-monospace, monospace";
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
              sEl.style.display = (tm === 'COUNTDOWN_TO_TIME') ? 'block' : 'none';
              sEl.textContent = 'UNTIL ' + formatBoardTargetTime(c, Date.now());
              loopWrap.appendChild(tEl);
              loopWrap.appendChild(sEl);
              layer.appendChild(loopWrap);
              timerNodes.push({ el: tEl, baseColor: el.textColorHex || accent });
            } else if (wk === 'EMBED_LINK') {
              layer.style.height = ((el.heightPct || 0.68) * 100) + '%';
              loopWrap.style.height = '100%';
              const card = document.createElement('div');
              card.className = 'b-embed-card';
              const rawUrl = String(el.embedUrl || '').trim();
              const isSafe = /^https?:\/\//i.test(rawUrl);
              let domainTxt = '';
              if (isSafe) {
                try { domainTxt = new URL(rawUrl).hostname.replace(/^www\./i, ''); } catch (_) {}
              }
              if (el.showEmbedChrome !== false) {
                const bar = document.createElement('div');
                bar.className = 'b-embed-bar';
                bar.style.color = el.textColorHex || textCol;
                const dot = document.createElement('span');
                dot.className = 'b-embed-dot';
                const titleSpan = document.createElement('span');
                titleSpan.className = 'b-embed-title';
                titleSpan.textContent = el.embedLabel || domainTxt || 'Live Embed';
                bar.appendChild(dot);
                bar.appendChild(titleSpan);
                if (domainTxt) {
                  const domSpan = document.createElement('span');
                  domSpan.className = 'b-embed-domain';
                  domSpan.textContent = domainTxt;
                  bar.appendChild(domSpan);
                }
                card.appendChild(bar);
              }
              const wrap = document.createElement('div');
              wrap.className = 'b-embed-frame-wrap';
              if (isSafe) {
                const iframe = document.createElement('iframe');
                iframe.className = 'b-embed-frame';
                iframe.src = rawUrl;
                iframe.setAttribute('sandbox', 'allow-scripts allow-same-origin allow-presentation allow-popups');
                iframe.setAttribute('allowfullscreen', 'true');
                iframe.setAttribute('referrerpolicy', 'no-referrer-when-downgrade');
                iframe.setAttribute('loading', 'lazy');
                wrap.appendChild(iframe);
              } else {
                const empty = document.createElement('div');
                empty.className = 'b-embed-empty';
                const badge = document.createElement('div');
                badge.className = 'b-embed-badge';
                badge.textContent = 'EMBED READY';
                const msg = document.createElement('div');
                msg.style.fontWeight = '700';
                msg.style.fontSize = 'calc(22px * var(--b-scale))';
                msg.style.color = el.textColorHex || textCol;
                msg.textContent = 'Paste a web page or slides link';
                empty.appendChild(badge);
                empty.appendChild(msg);
                wrap.appendChild(empty);
              }
              card.appendChild(wrap);
              loopWrap.appendChild(card);
              layer.appendChild(loopWrap);
            } else if (wk === 'INFO_CARD') {
              const parts = String(el.text || 'LABEL\nKey Info\nShort supporting note')
                .split(/\n|\|/).map((s) => s.trim()).filter(Boolean);
              const card = document.createElement('div');
              card.className = 'b-info-card';
              card.style.color = el.textColorHex || textCol;
              if (parts[0]) {
                const k = document.createElement('div');
                k.className = 'b-info-kicker';
                k.textContent = parts[0];
                card.appendChild(k);
              }
              if (parts[1]) {
                const v = document.createElement('div');
                v.className = 'b-info-value';
                v.style.fontFamily = el.fontFamilyCss || "'Inter', sans-serif";
                v.style.fontSize = 'calc(' + (el.fontSizeSp || 34) + 'px * var(--b-scale))';
                v.textContent = parts[1];
                card.appendChild(v);
              }
              if (parts[2]) {
                const n = document.createElement('div');
                n.className = 'b-info-note';
                n.style.color = mutedCol;
                n.textContent = parts[2];
                card.appendChild(n);
              }
              loopWrap.appendChild(card);
              layer.appendChild(loopWrap);
            } else if (wk === 'AGENDA') {
              const rows = String(el.text || '').split('\n').map((s) => s.trim()).filter(Boolean).slice(0, 6);
              const card = document.createElement('div');
              card.className = 'b-agenda-card';
              card.style.color = el.textColorHex || textCol;
              rows.forEach((line) => {
                const idx = line.indexOf('|');
                const tTxt = idx > 0 ? line.slice(0, idx).trim() : '•';
                const lTxt = idx > 0 ? line.slice(idx + 1).trim() : line;
                const row = document.createElement('div');
                row.className = 'b-agenda-row';
                const tEl = document.createElement('div');
                tEl.className = 'b-agenda-time';
                tEl.style.fontSize = 'calc(' + ((el.fontSizeSp || 24) * 0.85) + 'px * var(--b-scale))';
                tEl.textContent = tTxt;
                const lEl = document.createElement('div');
                lEl.className = 'b-agenda-title';
                lEl.style.fontFamily = el.fontFamilyCss || "'Inter', sans-serif";
                lEl.style.fontSize = 'calc(' + (el.fontSizeSp || 24) + 'px * var(--b-scale))';
                lEl.textContent = lTxt;
                row.appendChild(tEl);
                row.appendChild(lEl);
                card.appendChild(row);
              });
              loopWrap.appendChild(card);
              layer.appendChild(loopWrap);
            } else if (wk === 'PROGRESS') {
              const pct = Math.max(0, Math.min(100, Number(el.progressPct != null ? el.progressPct : 65)));
              const card = document.createElement('div');
              card.className = 'b-progress-card';
              card.style.color = el.textColorHex || textCol;
              const head = document.createElement('div');
              head.className = 'b-progress-head';
              const lbl = document.createElement('div');
              lbl.className = 'b-progress-label';
              lbl.textContent = el.text || 'Progress';
              const pctEl = document.createElement('div');
              pctEl.className = 'b-progress-pct';
              pctEl.textContent = Math.round(pct) + '%';
              head.appendChild(lbl);
              head.appendChild(pctEl);
              const track = document.createElement('div');
              track.className = 'b-progress-track';
              const fill = document.createElement('div');
              fill.className = 'b-progress-fill';
              fill.style.width = pct + '%';
              track.appendChild(fill);
              card.appendChild(head);
              card.appendChild(track);
              loopWrap.appendChild(card);
              layer.appendChild(loopWrap);
            }
            layersWrap.appendChild(layer);
          } else {
            const txt = el.text || '';
            if (!txt) return;
            const box = document.createElement('div');
            box.className = 'b-text-box' + ((el.pillEnabled && glassOn) ? ' glass-pill' : '');
            box.style.fontFamily = el.fontFamilyCss || "'Inter', sans-serif";
            box.style.fontWeight = String(el.fontWeightCss || 700);
            box.style.fontSize = 'calc(' + (el.fontSizeSp || 44) + 'px * var(--b-scale))';
            box.style.letterSpacing = (el.letterSpacingEm || 0) + 'em';
            box.style.lineHeight = String(el.lineHeightMult || 1.15);
            box.style.color = el.textColorHex || textCol;
            box.style.whiteSpace = loopAnim === 'MARQUEE' ? 'nowrap' : 'pre-wrap';

            if (el.pillEnabled) {
              box.style.display = 'inline-flex';
              box.style.padding = 'calc(10px * var(--b-scale)) calc(24px * var(--b-scale))';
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

            if (loopAnim === 'MARQUEE') {
              const mWrap = document.createElement('div');
              mWrap.className = 'b-marquee-wrap';
              const mTrack = document.createElement('div');
              mTrack.className = 'b-marquee-track';
              const gapVw = Math.round((Number(el.marqueeGapPct || 0.25)) * 100);
              const dur = Math.max(4, Number(el.marqueeSpeedSec || 14) / motionSpeed);
              const dirName = (el.marqueeDirection || 'LEFT').toUpperCase() === 'RIGHT' ? 'bMarqueeRight' : 'bMarqueeLeft';
              mTrack.style.animation = dirName + ' ' + dur.toFixed(1) + 's linear infinite';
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
            } else if (openAnim === 'TYPEWRITER') {
              box.textContent = '';
              let ti = 0;
              const tt = setInterval(() => {
                ti++;
                box.textContent = txt.slice(0, ti);
                if (ti >= txt.length) clearInterval(tt);
              }, 28);
              boardTypeTimers.push(tt);
            } else {
              box.textContent = txt;
            }
            loopWrap.appendChild(box);
            layer.appendChild(loopWrap);
            layersWrap.appendChild(layer);
            if (el.autoFit && loopAnim !== 'MARQUEE' && openAnim !== 'TYPEWRITER') {
              box.dataset.autofit = '1';
              box.dataset.baseFont = String(el.fontSizeSp || 44);
              const maxH = (stage.clientHeight || 720) * 0.44;
              let mult = 1.0;
              while (mult > 0.42 && (box.scrollWidth > layer.clientWidth + 2 || box.scrollHeight > maxH)) {
                mult *= 0.88;
                box.style.fontSize = 'calc(' + ((el.fontSizeSp || 44) * mult).toFixed(1) + 'px * var(--b-scale))';
              }
            }
          }
        });

        const showCorner = !!c.showClockCorner && tm !== 'CLOCK';
        const showBar = isCountdown && c.showProgressBar !== false;
        cornerEl.style.display = showCorner ? 'block' : 'none';
        progressWrapEl.style.display = showBar ? 'block' : 'none';

        const updateDynamicWidgets = () => {
          const now = Date.now();
          const dNow = new Date(now);
          if (showCorner) {
            cornerEl.textContent = dNow.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: !c.use24Hour });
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
              el.textContent = dNow.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: !c.use24Hour });
            } else if (isCountdown) {
              const rem = computeBoardCountdownRem(c, now);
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
      }

      const burnBtn = document.getElementById('burnInBtn');
      if (burnBtn) burnBtn.style.display = 'inline-flex';
      applyBurnInTimer();
      applyBoardLayerTransform(false);
    }
    """.trimIndent()
}
