(() => {
  try {
    const out = {
      pageUrl: String(window.location.href || ""),
      title: "",
      thumbnail: "",
      hlsUrl: "",
      durationSeconds: 0,
      streams: [],
    };
    const seen = new Set();

    // Silence and pause any auto-playing media inside the locked preview box immediately
    try {
      document.querySelectorAll("video, audio").forEach((el) => {
        el.muted = true;
        if (typeof el.pause === "function" && !el.paused) el.pause();
      });
    } catch (_) {}

    const stripByteRange = (rawUrl) => {
      try {
        const u = new URL(rawUrl);
        if (u.pathname.includes("/videoplayback") || u.hostname.includes("googlevideo.com")) {
          u.searchParams.delete("range");
          u.searchParams.delete("rn");
          u.searchParams.delete("rbuf");
        }
        return u.href;
      } catch (_) {
        return rawUrl;
      }
    };

    const parseHeightFromLabel = (label) => {
      if (!label || typeof label !== "string") return 0;
      const m = label.match(/(\d{3,4})\s*p/i);
      return m ? Number(m[1]) || 0 : 0;
    };

    const cleanUrl = (u) => {
      if (!u || typeof u !== "string") return "";
      const s = u.trim().replace(/\\u0026/g, "&").replace(/\\u003d/g, "=").replace(/\\\//g, "/");
      if (!s || s.startsWith("blob:") || s.startsWith("data:") || s.startsWith("javascript:")) return "";
      try {
        return stripByteRange(new URL(s, window.location.href).href);
      } catch (_) {
        return s.startsWith("http://") || s.startsWith("https://") ? stripByteRange(s) : "";
      }
    };

    const isNoiseUrl = (lower) =>
      lower.includes("blank.mp4") ||
      lower.includes("/pixel.") ||
      lower.includes("doubleclick.net") ||
      lower.includes("googlesyndication.com") ||
      lower.includes("/ads/") ||
      lower.includes("/adserver");

    const addStream = (opts) => {
      const url = cleanUrl(opts && opts.url);
      if (!url || seen.has(url)) return;
      const lower = url.toLowerCase();
      if (isNoiseUrl(lower)) return;
      seen.add(url);
      const cleanPath = lower.split("#")[0].split("?")[0];
      const mime = String((opts && opts.mimeType) || "").toLowerCase();
      const isHls = Boolean(opts && opts.isHls) || cleanPath.endsWith(".m3u8") || mime.includes("mpegurl");
      const rawH = Number((opts && opts.height) || 0) || 0;
      const qualityLabel = String((opts && opts.qualityLabel) || "");
      const height = rawH > 0 ? rawH : parseHeightFromLabel(qualityLabel);
      out.streams.push({
        url,
        mimeType: mime,
        height,
        width: Number((opts && opts.width) || 0) || 0,
        bitrate: Number((opts && opts.bitrate) || 0) || 0,
        itag: (opts && opts.itag) != null ? String(opts.itag) : "",
        qualityLabel,
        isHls,
        hasVideo: opts && opts.hasVideo !== undefined ? Boolean(opts.hasVideo) : !mime.startsWith("audio/"),
        hasAudio: opts && opts.hasAudio !== undefined ? Boolean(opts.hasAudio) : true,
        source: String((opts && opts.source) || "dom"),
      });
    };

    const collectFromDocument = (doc, depth) => {
      if (!doc || depth > 1) return;

      // 1. Metadata (OG + Twitter + Schema.org)
      const metaVal = (selector) => {
        const el = doc.querySelector(selector);
        return el ? (el.getAttribute("content") || el.getAttribute("href") || "").trim() : "";
      };
      if (!out.title) {
        out.title =
          metaVal('meta[property="og:title"]') ||
          metaVal('meta[name="twitter:title"]') ||
          (doc.title || "").trim();
      }
      if (!out.thumbnail) {
        out.thumbnail =
          cleanUrl(metaVal('meta[property="og:image"]')) ||
          cleanUrl(metaVal('meta[name="twitter:image"]'));
      }

      // 2. OpenGraph / Twitter / Schema.org direct media tags
      [
        'meta[property="og:video:secure_url"]',
        'meta[property="og:video:url"]',
        'meta[property="og:video"]',
        'meta[name="twitter:player:stream"]',
        'meta[itemprop="contentUrl"]',
      ].forEach((sel) => {
        const val = metaVal(sel);
        if (val) addStream({ url: val, source: "meta" });
      });

      // 3. DOM <video>, <source>, and common player data-* attributes
      doc.querySelectorAll("video").forEach((v) => {
        try {
          if (v.duration && isFinite(v.duration) && v.duration > out.durationSeconds) {
            out.durationSeconds = Math.round(v.duration);
          }
          if (!out.thumbnail && v.poster) out.thumbnail = cleanUrl(v.poster);
        } catch (_) {}
        if (v.currentSrc) {
          addStream({
            url: v.currentSrc,
            height: v.videoHeight || 0,
            width: v.videoWidth || 0,
            source: "video_current",
          });
        }
        if (v.src) {
          addStream({
            url: v.src,
            height: v.videoHeight || 0,
            width: v.videoWidth || 0,
            source: "video_src",
          });
        }
        ["data-src", "data-hls", "data-mp4", "data-video", "data-stream"].forEach((attr) => {
          const val = v.getAttribute(attr);
          if (val) addStream({ url: val, source: "video_data" });
        });
        v.querySelectorAll("source").forEach((s) => {
          const src = s.src || s.getAttribute("data-src") || "";
          if (src) {
            addStream({
              url: src,
              mimeType: s.type || "",
              height: v.videoHeight || 0,
              qualityLabel: s.getAttribute("label") || s.getAttribute("res") || "",
              source: "video_source",
            });
          }
        });
      });

      // 4. Generic elements exposing data-hls / data-mp4 URLs
      doc.querySelectorAll("[data-hls], [data-mp4], [data-video-url]").forEach((el) => {
        ["data-hls", "data-mp4", "data-video-url"].forEach((attr) => {
          const val = el.getAttribute(attr);
          if (val) addStream({ url: val, source: "data_attr" });
        });
      });

      // 5. JSON-LD contentUrl
      doc.querySelectorAll('script[type="application/ld+json"]').forEach((el) => {
        try {
          const parsed = JSON.parse(el.textContent || "");
          const stack = Array.isArray(parsed) ? [...parsed] : [parsed];
          while (stack.length > 0) {
            const node = stack.pop();
            if (!node || typeof node !== "object") continue;
            if (typeof node.contentUrl === "string") {
              addStream({ url: node.contentUrl, source: "json_ld" });
            }
            if (typeof node.name === "string" && !out.title) {
              out.title = node.name.trim();
            }
            if (typeof node.thumbnailUrl === "string" && !out.thumbnail) {
              out.thumbnail = cleanUrl(node.thumbnailUrl);
            }
            Object.values(node).forEach((val) => {
              if (val && typeof val === "object") stack.push(val);
            });
          }
        } catch (_) {}
      });

      // 6. Lightweight inline script scan for embedded .m3u8 / .mp4 player configs
      const scriptUrlRegex = /https?:\\?\/\\?\/[^\s"'<>\\]+?\.(?:m3u8|mp4|webm)(?:\?[^\s"'<>\\]*)?/gi;
      const scripts = doc.querySelectorAll("script:not([src])");
      for (let i = 0; i < Math.min(scripts.length, 30); i++) {
        const text = scripts[i].textContent || "";
        if (text.length < 16 || text.length > 250000) continue;
        if (!text.includes(".m3u8") && !text.includes(".mp4") && !text.includes(".webm")) continue;
        let match;
        let hitCount = 0;
        while ((match = scriptUrlRegex.exec(text)) !== null && hitCount < 12) {
          addStream({ url: match[0], source: "inline_script" });
          hitCount++;
        }
        scriptUrlRegex.lastIndex = 0;
      }

      // 7. Same-origin iframes (depth <= 1)
      doc.querySelectorAll("iframe").forEach((frame) => {
        try {
          if (frame.contentDocument) collectFromDocument(frame.contentDocument, depth + 1);
        } catch (_) {}
      });
    };

    // Inspect YouTube player response globals first (richer title, duration, and adaptive metadata)
    const playerResponses = [];
    if (window.ytInitialPlayerResponse && typeof window.ytInitialPlayerResponse === "object") {
      playerResponses.push(window.ytInitialPlayerResponse);
    }
    try {
      const cfg = window.ytplayer && window.ytplayer.config && window.ytplayer.config.args;
      if (cfg && cfg.raw_player_response) playerResponses.push(cfg.raw_player_response);
      if (cfg && typeof cfg.player_response === "string") {
        playerResponses.push(JSON.parse(cfg.player_response));
      }
    } catch (_) {}

    for (const pr of playerResponses) {
      if (!pr || typeof pr !== "object") continue;
      if (pr.videoDetails) {
        if (pr.videoDetails.title) out.title = String(pr.videoDetails.title).trim();
        const lenSec = Number(pr.videoDetails.lengthSeconds || 0);
        if (isFinite(lenSec) && lenSec > out.durationSeconds) out.durationSeconds = Math.round(lenSec);
        const thumbs = pr.videoDetails.thumbnail && pr.videoDetails.thumbnail.thumbnails;
        if (Array.isArray(thumbs) && thumbs.length > 0) {
          const bestThumb = thumbs[thumbs.length - 1];
          if (bestThumb && bestThumb.url) out.thumbnail = cleanUrl(bestThumb.url) || out.thumbnail;
        }
      }
      const sd = pr.streamingData;
      if (sd && typeof sd === "object") {
        if (sd.hlsManifestUrl) {
          const hls = cleanUrl(sd.hlsManifestUrl);
          if (hls) {
            out.hlsUrl = hls;
            addStream({
              url: hls,
              mimeType: "application/vnd.apple.mpegurl",
              height: 0,
              isHls: true,
              hasVideo: true,
              hasAudio: true,
              qualityLabel: "Auto",
              source: "yt_hls",
            });
          }
        }
        const inspectYtFormats = (arr, isAdaptive) => {
          if (!Array.isArray(arr)) return;
          for (const f of arr) {
            if (!f || typeof f !== "object" || !f.url) continue;
            const mime = String(f.mimeType || "");
            const isVideo = mime.startsWith("video/") || Number(f.height || 0) > 0;
            const isAudioOnly = mime.startsWith("audio/");
            addStream({
              url: f.url,
              mimeType: mime.split(";")[0],
              height: f.height || 0,
              width: f.width || 0,
              bitrate: f.bitrate || 0,
              itag: f.itag,
              qualityLabel: f.qualityLabel || "",
              isHls: false,
              hasVideo: isVideo,
              hasAudio: isAudioOnly || !isAdaptive,
              source: isAdaptive ? "yt_adaptive" : "yt_muxed",
            });
          }
        };
        inspectYtFormats(sd.formats, false);
        inspectYtFormats(sd.adaptiveFormats, true);
      }
    }

    collectFromDocument(document, 0);

    // 8. Live browser resource entries (.m3u8, .mp4, .webm, /videoplayback)
    if (window.performance && typeof window.performance.getEntriesByType === "function") {
      window.performance.getEntriesByType("resource").forEach((entry) => {
        const name = entry && entry.name ? String(entry.name) : "";
        if (!name) return;
        const lower = name.toLowerCase();
        const path = lower.split("#")[0].split("?")[0];
        if (
          path.endsWith(".m3u8") ||
          path.endsWith(".mp4") ||
          path.endsWith(".webm") ||
          (lower.includes("/videoplayback") && (lower.includes("mime=video") || lower.includes("mime%3dvideo")))
        ) {
          addStream({ url: name, source: "perf_resource" });
        }
      });
    }

    return JSON.stringify(out);
  } catch (e) {
    return JSON.stringify({
      pageUrl: String(window.location.href || ""),
      title: "",
      thumbnail: "",
      hlsUrl: "",
      durationSeconds: 0,
      streams: [],
      error: String((e && e.message) || e || "script_error"),
    });
  }
})();
