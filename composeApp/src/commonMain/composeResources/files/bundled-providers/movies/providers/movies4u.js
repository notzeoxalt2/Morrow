var __defProp = Object.defineProperty;
var __defProps = Object.defineProperties;
var __getOwnPropDescs = Object.getOwnPropertyDescriptors;
var __getOwnPropSymbols = Object.getOwnPropertySymbols;
var __hasOwnProp = Object.prototype.hasOwnProperty;
var __propIsEnum = Object.prototype.propertyIsEnumerable;
var __defNormalProp = (_0xe7b8a6, _0xa6dae8, _0x22d250) => _0xa6dae8 in _0xe7b8a6 ? __defProp(_0xe7b8a6, _0xa6dae8, {
  enumerable: true,
  configurable: true,
  writable: true,
  value: _0x22d250
}) : _0xe7b8a6[_0xa6dae8] = _0x22d250;
var __spreadValues = (_0x49c0be, _0x14d8e8) => {
  for (var _0x56c2b6 in _0x14d8e8 ||= {}) {
    if (__hasOwnProp.call(_0x14d8e8, _0x56c2b6)) {
      __defNormalProp(_0x49c0be, _0x56c2b6, _0x14d8e8[_0x56c2b6]);
    }
  }
  if (__getOwnPropSymbols) {
    for (var _0x56c2b6 of __getOwnPropSymbols(_0x14d8e8)) {
      if (__propIsEnum.call(_0x14d8e8, _0x56c2b6)) {
        __defNormalProp(_0x49c0be, _0x56c2b6, _0x14d8e8[_0x56c2b6]);
      }
    }
  }
  return _0x49c0be;
};
var __spreadProps = (_0x3f3092, _0x2293c1) => __defProps(_0x3f3092, __getOwnPropDescs(_0x2293c1));
var __async = (_0xcd979, _0x57d1c8, _0x15291f) => {
  return new Promise((_0x27250d, _0x20c5a0) => {
    var _0x4cc8ae = _0x45aa8d => {
      try {
        _0x3c92fb(_0x15291f.next(_0x45aa8d));
      } catch (_0x3b9a61) {
        _0x20c5a0(_0x3b9a61);
      }
    };
    var _0x4820d3 = _0x529f0e => {
      try {
        _0x3c92fb(_0x15291f.throw(_0x529f0e));
      } catch (_0x459d8f) {
        _0x20c5a0(_0x459d8f);
      }
    };
    var _0x3c92fb = _0x672cc4 => _0x672cc4.done ? _0x27250d(_0x672cc4.value) : Promise.resolve(_0x672cc4.value).then(_0x4cc8ae, _0x4820d3);
    _0x3c92fb((_0x15291f = _0x15291f.apply(_0xcd979, _0x57d1c8)).next());
  });
};
var DOMAINS_URL = "https://raw.githubusercontent.com/phisher98/TVVVV/refs/heads/main/domains.json";
var FALLBACK_URL = "https://new9.movies4u.garden";
var USE_WORKER_PROXY = false;
var WORKER_PROXY = "https://lucky-star-3059.salman-sohail93.workers.dev";
var TMDB_API_KEY = "1865f43a0549ca50d341dd9ab8b29f49";
var HEADERS = {
  "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
  Referer: FALLBACK_URL,
  Cookie: "xla=s4t"
};
var cachedBaseUrl = null;
// The site moved its WordPress search to a JS page backed by /lookup.php (JSON). Pick the
// first candidate domain whose lookup endpoint answers.
function getBaseUrl() {
  return __async(this, null, function* () {
    if (cachedBaseUrl) {
      return cachedBaseUrl;
    }
    const cands = [];
    try {
      const r = yield withTimeout(fetch(DOMAINS_URL, {
        skipSizeCheck: true
      }), 8000);
      const j = yield r.json();
      const d = j.movies4u || j.movies4uhd;
      if (d && /movies4u/i.test(d)) {
        cands.push(String(d).replace(/\/+$/, ""));
      }
    } catch (e) {}
    if (cands.indexOf(FALLBACK_URL) < 0) {
      cands.push(FALLBACK_URL);
    }
    const oks = yield Promise.all(cands.map(c => withTimeout(fetch(c + "/lookup.php?q=test&page=1&per_page=1", {
      headers: HEADERS,
      skipSizeCheck: true
    }), 8000).then(r => r.ok ? r.text() : "").then(t => /"hits"\s*:/.test(t || "")).catch(() => false)));
    const i = oks.indexOf(true);
    cachedBaseUrl = cands[i >= 0 ? i : 0];
    return cachedBaseUrl;
  });
}
function withTimeout(promise, ms) {
  return Promise.race([promise, new Promise((_, rej) => setTimeout(() => rej(new Error("timeout")), ms || 10000))]);
}
function normTitle(t) {
  return String(t || "").toLowerCase().replace(/&#8211;|&#8217;|&amp;/g, " ").replace(/\[[^\]]*\]/g, " ").replace(/[^a-z0-9]+/g, " ").trim();
}
function seasonFitsTitle(title, season) {
  if (!season || isNaN(season)) return true;
  const t = String(title || "");
  const r = t.match(/(?:Season|S)\s*0*(\d{1,2})\s*(?:-|–|to|&)\s*(?:Season|S)?\s*0*(\d{1,2})/i);
  if (r) return season >= parseInt(r[1]) && season <= parseInt(r[2]);
  const one = t.match(/(?:Season\s*|\bS)0*(\d{1,2})\b/i);
  if (one) return parseInt(one[1]) === season;
  return true;
}
function searchCandidates(base, title, year, isTv, season) {
  return __async(this, null, function* () {
    let hits = [];
    try {
      const r = yield withTimeout(fetch(base + "/lookup.php?q=" + encodeURIComponent(title) + "&page=1&per_page=30", {
        headers: __spreadProps(__spreadValues({}, HEADERS), {
          Accept: "application/json, text/plain, */*"
        }),
        skipSizeCheck: true
      }), 10000);
      const j = yield r.json();
      hits = (j && j.hits || []).filter(h => h && h.permalink && h.post_title).map(h => ({
        url: h.permalink.indexOf("http") === 0 ? h.permalink : base + h.permalink,
        title: h.post_title
      }));
    } catch (e) {}
    if (!hits.length) {
      try {
        const r = yield withTimeout(fetch(base + "/?s=" + encodeURIComponent(title), {
          headers: HEADERS,
          skipSizeCheck: true
        }), 10000);
        const html = yield r.text();
        hits = [...html.matchAll(/<article[\s\S]*?<a href="([^"]+)"[^>]*rel="bookmark">([^<]+)<\/a>/gi)].map(m => ({
          url: m[1],
          title: m[2]
        }));
      } catch (e) {}
    }
    const want = normTitle(title);
    const out = [];
    for (const h of hits) {
      const nt = normTitle(h.title).replace(/^18\s+/, "");
      // Title must lead the post title, e.g. "fight club 1999 bluray ..." for "Fight Club".
      if (nt !== want && nt.indexOf(want + " ") !== 0) continue;
      if (isTv) {
        if (!/season|series|\bS\d{1,2}\b|episode/i.test(h.title)) continue;
        if (!seasonFitsTitle(h.title, season)) continue;
      } else {
        if (/\bseason\b/i.test(h.title)) continue;
        const py = h.title.match(/\((19\d{2}|20\d{2})\)/);
        if (year && py && Math.abs(parseInt(py[1]) - parseInt(year)) > 1) continue;
      }
      out.push(h);
    }
    if (isTv) {
      const exact = t => {
        const m = String(t).match(/(?:Season\s*|\bS)0*(\d{1,2})\b/i);
        return m && parseInt(m[1]) === season && !/(?:Season|S)\s*0*\d{1,2}\s*(?:-|–|to|&)/i.test(t) ? 1 : 0;
      };
      out.sort((a, b) => exact(b.title) - exact(a.title));
    }
    return out;
  });
}
function getInvertedSortTag(_0x47bc3b, _0x25072e = 999999) {
  const _0x345928 = Math.max(0, parseInt(_0x47bc3b, 10) || 0);
  const _0x2a18f5 = Math.max(0, _0x25072e - _0x345928);
  const _0x1a9ad7 = _0x2a18f5.toString(2).padStart(20, "0");
  return _0x1a9ad7.split("").map(_0xfad711 => _0xfad711 === "1" ? "﻿" : "​").join("");
}
function getQualityRank(_0x33dc9b) {
  const _0x3dba7c = String(_0x33dc9b || "").toLowerCase();
  if (_0x3dba7c.includes("2160") || _0x3dba7c.includes("4k") || _0x3dba7c.includes("uhd")) {
    return 4;
  }
  if (_0x3dba7c.includes("1080") || _0x3dba7c.includes("fhd") || _0x3dba7c.includes("fullhd")) {
    return 3;
  }
  if (_0x3dba7c.includes("720") || _0x3dba7c.includes("hd")) {
    return 2;
  }
  if (_0x3dba7c.includes("480") || _0x3dba7c.includes("sd") || _0x3dba7c.includes("360")) {
    return 1;
  }
  return 0;
}
function parseSizeToMB(_0x4b58bf) {
  if (!_0x4b58bf || _0x4b58bf === "N/A") {
    return 0;
  }
  const _0x1d73c1 = String(_0x4b58bf).match(/([\d.]+)\s*(GB|MB)/i);
  if (!_0x1d73c1) {
    return 0;
  }
  const _0x48b74f = parseFloat(_0x1d73c1[1]);
  const _0x3994b5 = _0x1d73c1[2].toUpperCase();
  if (_0x3994b5 === "GB") {
    return Math.floor(_0x48b74f * 1024);
  }
  if (_0x3994b5 === "MB") {
    return Math.floor(_0x48b74f);
  }
  return 0;
}
function getResolutionEmoji(_0x424c50) {
  const _0x310ef4 = String(_0x424c50 || "").toLowerCase();
  if (_0x310ef4.includes("2160") || _0x310ef4.includes("4k") || _0x310ef4.includes("uhd")) {
    return "🌟 4K";
  }
  if (_0x310ef4.includes("1080") || _0x310ef4.includes("fhd")) {
    return "🔥 1080p";
  }
  if (_0x310ef4.includes("720") || _0x310ef4.includes("hd")) {
    return "💎 720p";
  }
  if (_0x310ef4.includes("480") || _0x310ef4.includes("sd")) {
    return "📱 480p";
  }
  return "📺 " + (_0x424c50 || "1080p");
}
function extractQuality(_0x156177) {
  const _0x54c068 = (_0x156177 || "").toLowerCase();
  // Explicit resolutions win over "UHD"/"4K" tags (e.g. "1080p.UHD.BluRay" is 1080p).
  if (/\b2160p\b/.test(_0x54c068)) {
    return "4K";
  }
  if (/\b(1080p|1080)(?!(?:\s*gb|\s*mb|\s*b))\b/.test(_0x54c068)) {
    return "1080p";
  }
  if (/\b(720p|720)(?!(?:\s*gb|\s*mb|\s*b))\b/.test(_0x54c068)) {
    return "720p";
  }
  if (/\b(480p|480)(?!(?:\s*gb|\s*mb|\s*b))\b/.test(_0x54c068)) {
    return "480p";
  }
  if (/\b(360p|360)(?!(?:\s*gb|\s*mb|\s*b))\b/.test(_0x54c068)) {
    return "360p";
  }
  if (/\b(4k|uhd)\b/.test(_0x54c068)) {
    return "4K";
  }
  return "Unknown";
}
function parseExtraMetadata(_0x1e72cd, _0x5b6cdf = "") {
  const _0x5a4692 = (_0x1e72cd + " " + _0x5b6cdf).toUpperCase();
  let _0x4e328c = "Multi-Audio";
  if (_0x5a4692.includes("DUAL")) {
    _0x4e328c = "Multi Audio";
  }
  if (_0x5a4692.includes("ENGLISH") && !_0x5a4692.includes("HINDI")) {
    _0x4e328c = "English";
  }
  if (/HINDI|(^|[^A-Z])HIN([^A-Z]|$)/.test(_0x5a4692) && _0x4e328c !== "English") {
    _0x4e328c += " (Hindi)";
  }
  const _0x1f6a3c = _0x5a4692.match(/(\d+(?:\.\d+)?\s*[MGB]B)/i);
  let _0x37b22b = _0x1f6a3c ? _0x1f6a3c[0].replace(/\s+/g, "") : "N/A";
  if (_0x37b22b === "N/A") {
    const _0x7912c4 = _0x5a4692.match(/(\d+\.\d+)\s?G/);
    if (_0x7912c4) {
      _0x37b22b = _0x7912c4[1] + "GB";
    }
  }
  let _0x35a35e = "MKV";
  if (_0x5a4692.includes("MP4")) {
    _0x35a35e = "MP4";
  }
  let _0x33fc10 = "✨ H.264";
  if (_0x5a4692.includes("HDR") || _0x5a4692.includes("DV") || _0x5a4692.includes("VISION")) {
    _0x33fc10 = "🌈 HDR";
  } else if (_0x5a4692.includes("HEVC") || _0x5a4692.includes("X265") || _0x5a4692.includes("H265") || _0x5a4692.includes("H.265")) {
    _0x33fc10 = "✨ HEVC";
  } else if (_0x5a4692.includes("X264") || _0x5a4692.includes("H264") || _0x5a4692.includes("H.264")) {
    _0x33fc10 = "✨ H.264";
  }
  let _0x55e959 = "🎧 DDP5.1";
  if (_0x5a4692.includes("ATMOS")) {
    _0x55e959 = "🎧 Dolby Atmos";
  } else if (_0x5a4692.includes("DD5") || _0x5a4692.includes("DDP5") || _0x5a4692.includes("5.1")) {
    _0x55e959 = "🎧 DDP5.1";
  } else if (_0x5a4692.includes("AAC")) {
    _0x55e959 = "🎧 AAC";
  }
  const _0x493e81 = _0x5a4692.includes("IMAX") ? "👁️ IMAX" : null;
  return {
    language: _0x4e328c,
    size: _0x37b22b,
    format: _0x35a35e,
    codecTag: _0x33fc10,
    audioCodec: _0x55e959,
    isImax: _0x493e81
  };
}
function safeUrl(_0x597ccf) {
  if (!_0x597ccf) {
    return null;
  }
  try {
    const _0x3c0b4f = new URL(_0x597ccf);
    _0x3c0b4f.pathname = _0x3c0b4f.pathname.split("/").map(_0xacfe96 => {
      try {
        return encodeURIComponent(decodeURIComponent(_0xacfe96));
      } catch (_0x19a269) {
        return encodeURIComponent(_0xacfe96);
      }
    }).join("/");
    return _0x3c0b4f.toString();
  } catch (_0x39c446) {
    return _0x597ccf;
  }
}
function wrapFslMkvUrl(_0x192570) {
  // The lucky-star worker proxy now answers 404 for every request while the signed R2 URL
  // itself serves ranges fine, so return the direct URL.
  if (!USE_WORKER_PROXY) {
    return _0x192570;
  }
  try {
    const _0x5d24df = new URL(_0x192570);
    const _0x246b05 = _0x5d24df.hostname.toLowerCase();
    if (_0x246b05 !== "r2.cloudflarestorage.com" && !_0x246b05.endsWith(".r2.cloudflarestorage.com")) {
      return _0x192570;
    }
    return WORKER_PROXY + "/media/file.mkv?url=" + encodeURIComponent(_0x192570);
  } catch (_0x97b723) {
    return _0x192570;
  }
}
function hubCloudServer(_0xb90b38, _0x39f2a7) {
  const _0x102e41 = ((_0xb90b38 || "") + " " + (_0x39f2a7 || "")).toLowerCase();
  if (/gpdl\.|server\s*:\s*10gbps/.test(_0x102e41)) {
    return "HubCloud Pixel 10Gbps";
  }
  if (/fslv2/.test(_0x102e41)) {
    return "HubCloud FSLv2";
  }
  if (/fsl/.test(_0x102e41)) {
    return "HubCloud FSL";
  }
  if (/s3 server/.test(_0x102e41)) {
    return "HubCloud S3";
  }
  if (/mega server/.test(_0x102e41)) {
    return "HubCloud Mega";
  }
  if (/pdl server/.test(_0x102e41)) {
    return "HubCloud PDL";
  }
  if (/buzzserver/.test(_0x102e41)) {
    return "HubCloud BuzzServer";
  }
  if (/pixeldrain/.test(_0x102e41)) {
    return "HubCloud Pixeldrain";
  }
  if (/pixel\.|pixelserver/.test(_0x102e41)) {
    return "HubCloud Pixel";
  }
  if (/workers\.dev|download file/.test(_0x102e41)) {
    return "HubCloud Direct";
  }
  return "HubCloud";
}
function detectFileSize(_0x35ad52) {
  return __async(this, arguments, function* (_0x4f8380, _0x3811b5 = {}) {
    try {
      const _0x3d3b5b = yield fetch(_0x4f8380, {
        method: "HEAD",
        headers: _0x3811b5,
        skipSizeCheck: true,
        redirect: "follow"
      });
      const _0x114e07 = _0x3d3b5b.headers.get("content-length");
      if (!_0x114e07) {
        return null;
      }
      const _0x596e1a = parseInt(_0x114e07);
      let _0x1f26ae = _0x596e1a >= 1073741824 ? (_0x596e1a / 1073741824).toFixed(1) + "GB" : Math.round(_0x596e1a / 1048576) + "MB";
      return {
        bytes: _0x596e1a,
        string: _0x1f26ae
      };
    } catch (_0x375d25) {}
    return null;
  });
}
function detectDynamicQuality(_0x4103a4) {
  return __async(this, arguments, function* (_0x59debe, _0x373968 = {}, _0x432b7b = "", _0x2e2b80 = 120) {
    try {
      if (!_0x59debe) {
        return "1080p";
      }
      const _0x3f24e8 = decodeURIComponent(_0x59debe).toLowerCase();
      let _0x4f614b = extractQuality(_0x3f24e8);
      if (_0x4f614b !== "Unknown") {
        return _0x4f614b;
      }
      if (_0x432b7b) {
        _0x4f614b = extractQuality(_0x432b7b.toLowerCase());
        if (_0x4f614b !== "Unknown") {
          return _0x4f614b;
        }
      }
      const _0x424124 = yield detectFileSize(_0x59debe, _0x373968);
      if (_0x424124 && _0x424124.bytes) {
        const _0x5ed04a = _0x424124.bytes / 1073741824;
        const _0x183060 = (parseInt(_0x2e2b80) || 120) / 60;
        const _0x27833f = _0x5ed04a / _0x183060;
        if (_0x27833f >= 6.5) {
          return "4K";
        }
        if (_0x27833f >= 0.95) {
          return "1080p";
        }
        if (_0x27833f >= 0.35) {
          return "720p";
        }
        return "480p";
      }
    } catch (_0x5b6e7b) {}
    return "1080p";
  });
}
function makeStream(_0x1bbc01, _0x5e27d5, _0x4d0d8c, _0x4a308b, _0x47a5ac, _0x53e62f, _0x575102, _0x4f421e) {
  const _0x410f8e = getQualityRank(_0x4d0d8c);
  const _0x3b9868 = parseSizeToMB(_0x4a308b);
  const _0x407563 = getInvertedSortTag(_0x410f8e * 100000 + _0x3b9868, 999999);
  const _0x577439 = getResolutionEmoji(_0x4d0d8c);
  const _0x47e071 = (_0x53e62f || "").replace(/[^a-zA-Z0-9]/g, ".");
  const _0x465bf7 = _0x47e071 + "." + (_0x575102 || "2026") + "." + (_0x4f421e.isImax ? "IMAX." : "") + _0x4d0d8c + ".AMZN.WEB-DL." + _0x4f421e.language.replace(/\s+/g, ".") + "." + _0x4f421e.audioCodec.replace(/[^\w.]/g, "") + "." + _0x4f421e.format + ".MSubs";
  const _0x50dc7a = "🎬 " + _0x53e62f + (_0x575102 ? " (" + _0x575102 + ")" : "");
  const _0x17ffd2 = _0x577439 + " | 🗣️ " + _0x4f421e.language + " | 💾 " + _0x4a308b;
  const _0x277dc8 = "🎞️ " + _0x4f421e.format + " | " + _0x4f421e.codecTag + " | " + _0x4f421e.audioCodec;
  const _0x34661a = _0x4f421e.isImax ? "👁️ IMAX | 🌐 Movies4u | 📦 " + _0x47a5ac : "🌐 Movies4u | 📦 " + _0x47a5ac;
  const _0x672309 = _0x465bf7;
  const _0xc647ea = _0x407563 + "Movies4u • " + _0x4d0d8c + " • " + _0x47a5ac;
  const _0x29bc21 = [_0x50dc7a, _0x17ffd2, _0x277dc8, _0x34661a, _0x672309].join("\n");
  return {
    qualityRank: _0x410f8e,
    sizeInMB: _0x3b9868,
    data: {
      name: _0xc647ea,
      title: _0x29bc21,
      size: _0x29bc21,
      description: _0x29bc21,
      url: _0x1bbc01,
      behaviorHints: {
        notWebReady: true,
        proxyHeaders: {
          request: _0x5e27d5
        }
      }
    }
  };
}
function unpackJS(_0x1b3202, _0x1e040c, _0x1048a1, _0x25adb8) {
  while (_0x1048a1--) {
    if (_0x25adb8[_0x1048a1]) {
      _0x1b3202 = _0x1b3202.replace(new RegExp("\\b" + _0x1048a1.toString(_0x1e040c) + "\\b", "g"), _0x25adb8[_0x1048a1]);
    }
  }
  return _0x1b3202;
}
function extractDirectM3u8(_0x30f88c) {
  return __async(this, null, function* () {
    var _0xce9c3e;
    var _0x4399ab;
    var _0x1980ab;
    var _0x20fad6;
    var _0x54ce43;
    var _0x381f3b;
    try {
      const _0xf7fede = yield fetch(_0x30f88c, {
        headers: __spreadProps(__spreadValues({}, HEADERS), {
          Referer: "https://m4uplay.store/"
        }),
        skipSizeCheck: true
      });
      const _0x597a9e = yield _0xf7fede.text();
      let _0x103fc6 = ((_0xce9c3e = _0x597a9e.match(/https?:\/\/[^\s"'<>]+\.m3u8[^\s"'<>]*/i)) == null ? undefined : _0xce9c3e[0]) || ((_0x4399ab = _0x597a9e.match(/https?:\/\/[^\s"'<>]+master\.txt[^\s"'<>]*/i)) == null ? undefined : _0x4399ab[0]);
      if (!_0x103fc6) {
        const _0x527418 = (_0x1980ab = _0x597a9e.match(/\/(?:3o|stream)\/[^\s"'<>]+(?:m3u8|txt)/i)) == null ? undefined : _0x1980ab[0];
        if (_0x527418) {
          _0x103fc6 = "https://m4uplay.store" + _0x527418;
        }
      }
      if (!_0x103fc6) {
        const _0x1ecd50 = _0x597a9e.match(new RegExp("eval\\(function\\(p,a,c,k,e,d\\).*?\\}\\('(.*)',(\\d+),(\\d+),'(.*)'\\.split\\('\\|'\\)", "s"));
        if (_0x1ecd50) {
          const _0x5f1203 = unpackJS(_0x1ecd50[1], parseInt(_0x1ecd50[2]), parseInt(_0x1ecd50[3]), _0x1ecd50[4].split("|"));
          _0x103fc6 = ((_0x20fad6 = _0x5f1203.match(/https?:\/\/[^\s"'<>]+\.m3u8[^\s"'<>]*/i)) == null ? undefined : _0x20fad6[0]) || ((_0x54ce43 = _0x5f1203.match(/https?:\/\/[^\s"'<>]+master\.txt[^\s"'<>]*/i)) == null ? undefined : _0x54ce43[0]);
          if (!_0x103fc6) {
            const _0x3f9d7d = (_0x381f3b = _0x5f1203.match(/\/(?:3o|stream)\/[^\s"'<>]+(?:m3u8|txt)/i)) == null ? undefined : _0x381f3b[0];
            if (_0x3f9d7d) {
              _0x103fc6 = "https://m4uplay.store" + _0x3f9d7d;
            }
          }
        }
      }
      if (_0x103fc6) {
        return _0x103fc6.replace("master.txt", "master.m3u8");
      }
    } catch (_0x587606) {
      console.error("[Movies4u] Player direct parsing failed:", _0x587606);
    }
    return null;
  });
}
function extractHubCloud(_0x5abc86, _0x120686) {
  return __async(this, null, function* () {
    var _0xe1924f;
    var _0x18dcdd;
    var _0x36621a;
    var _0x5a7d55;
    var _0x3f5c68;
    var _0x512139;
    var _0x296153;
    try {
      let _0x558d3a = _0x5abc86.replace("hubcloud.foo", "hubcloud.cx").replace("hubcloud.ink", "hubcloud.dad");
      let _0x324e04 = yield fetch(_0x558d3a, {
        headers: __spreadProps(__spreadValues({}, HEADERS), {
          Referer: _0x120686
        }),
        skipSizeCheck: true
      });
      let _0x3cff71 = yield _0x324e04.text();
      let _0x2683f1 = _0x324e04.url || _0x558d3a;
      const _0x317a20 = ((_0xe1924f = _0x3cff71.match(/<a[^>]+href="([^"]*hubcloud\.php[^"]*)"/i)) == null ? undefined : _0xe1924f[1]) || ((_0x18dcdd = _0x3cff71.match(/id="download"[^>]+href="([^"]+)"/i)) == null ? undefined : _0x18dcdd[1]) || ((_0x36621a = _0x3cff71.match(/var url = '([^']+)'/)) == null ? undefined : _0x36621a[1]);
      if (_0x317a20) {
        const _0x31211c = new URL(_0x317a20, _0x2683f1).href;
        _0x324e04 = yield fetch(_0x31211c, {
          headers: __spreadProps(__spreadValues({}, HEADERS), {
            Referer: _0x2683f1
          }),
          skipSizeCheck: true
        });
        _0x3cff71 = yield _0x324e04.text();
        _0x2683f1 = _0x324e04.url || _0x31211c;
      }
      const _0x10f273 = ((_0x5a7d55 = _0x3cff71.match(/class="card-header">([^<]+)</i)) == null ? undefined : _0x5a7d55[1]) || ((_0x3f5c68 = _0x3cff71.match(/<title>([^<]+)<\/title>/i)) == null ? undefined : _0x3f5c68[1]) || "";
      const _0x4761d7 = ((_0x512139 = _0x3cff71.match(/id="size">([^<]+)</i)) == null ? undefined : _0x512139[1]) || ((_0x296153 = _0x3cff71.match(/([\d.]+\s*(?:GB|MB))/i)) == null ? undefined : _0x296153[1]);
      const _0x3637af = _0x4761d7 ? _0x4761d7.trim() : undefined;
      const _0x22d949 = extractQuality(_0x10f273);
      const _0x2db4c2 = [..._0x3cff71.matchAll(/<a[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi)];
      const _0x232306 = [];
      for (const _0x21ef4e of _0x2db4c2) {
        const _0x23a9bf = _0x21ef4e[1];
        const _0x493d37 = _0x21ef4e[2].replace(/<[^>]+>/g, " ").toLowerCase();
        if (!_0x23a9bf || !/(download file|download\s*\[server|fsl|buzzserver|pixeldra|pixelserver|pixel server|s3 server|mega server|pdl server)/i.test(_0x493d37)) {
          continue;
        }
        if (/workers\.dev/i.test(_0x23a9bf) && /download file/i.test(_0x493d37)) {
          continue;
        }
        _0x232306.push({
          link: new URL(_0x23a9bf, _0x2683f1).href,
          text: _0x493d37
        });
      }
      const _0x567937 = yield Promise.all(_0x232306.map(_0x17ef86 => __async(this, null, function* () {
        let _0x5d3523 = _0x17ef86.link;
        if (/pixeldra|pixelserver|pixel server/i.test(_0x17ef86.text)) {
          return null;
        } else if (/gpdl\.|download\s*\[server\s*:\s*10gbps/i.test(_0x17ef86.link + " " + _0x17ef86.text)) {
          try {
            const _0x403967 = yield fetch(_0x5d3523, {
              redirect: "manual",
              headers: __spreadProps(__spreadValues({}, HEADERS), {
                Referer: _0x2683f1
              }),
              skipSizeCheck: true
            });
            const _0x1f788d = _0x403967.headers.get("location");
            if (!_0x1f788d) {
              return null;
            }
            const _0x12c9d5 = yield fetch(new URL(_0x1f788d, _0x5d3523).href, {
              redirect: "manual",
              headers: __spreadProps(__spreadValues({}, HEADERS), {
                Referer: _0x5d3523
              }),
              skipSizeCheck: true
            });
            const _0x6699ff = _0x12c9d5.headers.get("location");
            if (!_0x6699ff) {
              return null;
            }
            _0x5d3523 = new URL(_0x6699ff).searchParams.get("link");
            if (!_0x5d3523) {
              return null;
            }
          } catch (_0x6325aa) {
            return null;
          }
        } else if (/buzzserver/i.test(_0x17ef86.text)) {
          try {
            const _0x25b54b = yield fetch(_0x5d3523, {
              redirect: "manual",
              headers: __spreadProps(__spreadValues({}, HEADERS), {
                Referer: _0x2683f1
              }),
              skipSizeCheck: true
            });
            _0x5d3523 = _0x25b54b.headers.get("hx-redirect") || _0x25b54b.headers.get("location");
            if (!_0x5d3523) {
              return null;
            }
            _0x5d3523 = new URL(_0x5d3523, _0x17ef86.link).href;
          } catch (_0x13b124) {
            return null;
          }
        }
        const _0x3cd30a = hubCloudServer(_0x17ef86.text, _0x17ef86.link);
        if (/HubCloud FSL/i.test(_0x3cd30a)) {
          _0x5d3523 = wrapFslMkvUrl(_0x5d3523);
        }
        return {
          source: _0x3cd30a,
          url: safeUrl(_0x5d3523),
          quality: _0x22d949,
          size: _0x3637af,
          headers: __spreadProps(__spreadValues({}, HEADERS), {
            Referer: _0x2683f1
          })
        };
      })));
      return _0x567937.filter(Boolean);
    } catch (_0x572efb) {
      return [];
    }
  });
}
function getStreams(_0x5f5bbb, _0x40ca68, _0x7a567d = 1, _0x41b1bf = 1) {
  return __async(this, null, function* () {
    const _0x5f262e = yield getBaseUrl();
    console.log("[Movies4u] Site: " + _0x5f262e);
    const _0x591755 = _0x5f5bbb.toString().replace("tmdb:", "");
    let _0x209ac5 = "";
    let _0x49e594 = "";
    try {
      const _0x8f8199 = _0x40ca68 === "tv" ? "tv" : "movie";
      const _0x1f99d4 = yield withTimeout(fetch("https://api.themoviedb.org/3/" + _0x8f8199 + "/" + _0x591755 + "?api_key=" + TMDB_API_KEY, {
        skipSizeCheck: true
      }), 10000);
      const _0x4d91a2 = yield _0x1f99d4.json();
      _0x209ac5 = _0x8f8199 === "tv" ? _0x4d91a2.name : _0x4d91a2.title;
      const _0x5a075c = _0x8f8199 === "tv" ? _0x4d91a2.first_air_date : _0x4d91a2.release_date;
      if (_0x5a075c) {
        _0x49e594 = _0x5a075c.split("-")[0];
      }
    } catch (_0x40893d) {}
    if (!_0x209ac5) {
      return [];
    }
    const _cands = yield searchCandidates(_0x5f262e, _0x209ac5, _0x49e594, _0x40ca68 === "tv", parseInt(_0x7a567d));
    if (!_cands.length) {
      console.log("[Movies4u] No matching post for " + _0x209ac5 + " (" + _0x49e594 + ")");
      return [];
    }
    const _0x5ab329 = _cands[0].url;
    console.log("[Movies4u] Post: " + _cands[0].title);
    let _0x122273 = "";
    try {
      const _0x265552 = yield fetch(_0x5ab329, {
        headers: HEADERS,
        skipSizeCheck: true
      });
      _0x122273 = yield _0x265552.text();
    } catch (_0x5f1d7e) {
      return [];
    }
    const _0xa3c685 = [];
    const _0xbba4b0 = [..._0x122273.matchAll(/<a[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi)];
    for (const _0xf680bb of _0xbba4b0) {
      const _0x1152f2 = _0xf680bb[1];
      const _0x565945 = _0xf680bb[2].replace(/<[^>]+>/g, " ").trim();
      if (_0x1152f2.includes("m4uplay.store")) {
        const _0x45918d = yield extractDirectM3u8(_0x1152f2);
        if (_0x45918d) {
          const _0x5ad9c4 = __spreadProps(__spreadValues({}, HEADERS), {
            Referer: "https://m4uplay.store/",
            Origin: "https://m4uplay.store"
          });
          const _0x409dd8 = parseExtraMetadata(_0x565945, _0x1152f2);
          const _0x16f3ca = yield detectDynamicQuality(_0x45918d, _0x5ad9c4, _0x565945);
          const _0x4c4496 = yield detectFileSize(_0x45918d, _0x5ad9c4);
          const _0x4bcd95 = _0x4c4496 && _0x4c4496.string ? _0x4c4496.string : _0x409dd8.size !== "N/A" ? _0x409dd8.size : "Unknown";
          _0xa3c685.push(makeStream(_0x45918d, _0x5ad9c4, _0x16f3ca, _0x4bcd95, "M4U Player Direct", _0x209ac5, _0x49e594, _0x409dd8));
        }
      }
    }
    const _0x4dc574 = [];
    const _0x17e325 = [..._0x122273.matchAll(/<h4[^>]*>([\s\S]*?)<\/h4>([\s\S]*?)(?=<h4|$)/gi)];
    for (const _0xd7a2e8 of _0x17e325) {
      const _0x57daf9 = _0xd7a2e8[1].replace(/<[^>]+>/g, " ").trim();
      const _0x136746 = _0xd7a2e8[2];
      if (_0x40ca68 === "tv" && !new RegExp("season\\s*0?" + _0x7a567d + "(?:\\D|$)", "i").test(_0x57daf9)) {
        continue;
      }
      const _0x5d78cf = extractQuality(_0x57daf9);
      const _0x425392 = _0x57daf9.match(/\b\d+(?:\.\d+)?\s*(?:GB|MB)(?:\/E)?\b/i);
      const _0xc72384 = _0x425392 ? _0x425392[0] : undefined;
      const _0x4da227 = [..._0x136746.matchAll(/<a[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi)];
      for (const _0x3ecdc8 of _0x4da227) {
        const _0x488df3 = _0x3ecdc8[1];
        const _0x180336 = _0x3ecdc8[2].replace(/<[^>]+>/g, "").trim();
        if (/m4ulinks\./i.test(_0x488df3) && !/zip|batch/i.test(_0x180336)) {
          _0x4dc574.push({
            url: _0x488df3,
            quality: _0x5d78cf,
            size: _0xc72384,
            label: _0x57daf9,
            anchorText: _0x180336
          });
        }
      }
    }
    yield Promise.all(_0x4dc574.map(_0x121684 => __async(this, null, function* () {
      try {
        const _0x56e0c9 = yield withTimeout(fetch(_0x121684.url, {
          headers: __spreadProps(__spreadValues({}, HEADERS), {
            Referer: _0x5ab329
          }),
          skipSizeCheck: true
        }), 10000);
        const _0x4ee7ac = yield _0x56e0c9.text();
        const _0x1dbb15 = [];
        const _0x271c9f = [..._0x4ee7ac.matchAll(/<h[45][^>]*>([\s\S]*?)<\/h[45]>([\s\S]*?)(?=<h[45]|$)/gi)];
        for (const _0x54e84c of _0x271c9f) {
          const _0x5bec18 = _0x54e84c[1].replace(/<[^>]+>/g, "").trim();
          const _0x57059b = _0x54e84c[2];
          if (_0x40ca68 === "tv") {
            const _0x2d03fd = _0x5bec18.match(/episodes?\s*:\s*0*(\d+)/i);
            if (!_0x2d03fd || parseInt(_0x2d03fd[1]) !== parseInt(_0x41b1bf)) {
              continue;
            }
          }
          const _0x2f870b = [..._0x57059b.matchAll(/<a[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi)];
          for (const _0x50e9b0 of _0x2f870b) {
            _0x1dbb15.push({
              url: _0x50e9b0[1],
              label: _0x50e9b0[2].replace(/<[^>]+>/g, "").trim()
            });
          }
        }
        yield Promise.all(_0x1dbb15.map(_0x5bb679 => __async(this, null, function* () {
          const _0x43d695 = (_0x5bb679.label + " " + _0x5bb679.url).toLowerCase();
          if (_0x43d695.includes("hubcloud")) {
            const _0x579a9a = yield extractHubCloud(_0x5bb679.url, _0x121684.url);
            yield Promise.all(_0x579a9a.map(_0x378bae => __async(this, null, function* () {
              const _0x5ce204 = parseExtraMetadata(_0x121684.label + " " + (_0x121684.size || ""), _0x5bb679.label);
              // Prefer the quality in the hubcloud file name; the post heading is often off.
              const _0x3447b1 = _0x378bae.quality && _0x378bae.quality !== "Unknown" ? _0x378bae.quality : yield detectDynamicQuality(_0x378bae.url, _0x378bae.headers, _0x121684.quality);
              const _0x56b339 = _0x378bae.size || _0x5ce204.size;
              _0xa3c685.push(makeStream(_0x378bae.url, _0x378bae.headers, _0x3447b1, _0x56b339, _0x378bae.source, _0x209ac5, _0x49e594, _0x5ce204));
            })));
          } else if (_0x5bb679.url.includes("m4uplay.store") || _0x43d695.includes("m4uplay")) {
            const _0x3a2934 = yield extractDirectM3u8(_0x5bb679.url);
            if (_0x3a2934) {
              const _0x2edc38 = parseExtraMetadata(_0x121684.label + " " + (_0x121684.size || ""), _0x5bb679.label);
              const _0x478097 = __spreadProps(__spreadValues({}, HEADERS), {
                Referer: "https://m4uplay.store/",
                Origin: "https://m4uplay.store"
              });
              const _0x5f441b = yield detectDynamicQuality(_0x3a2934, _0x478097, _0x121684.quality);
              const _0x3d014e = yield detectFileSize(_0x3a2934, _0x478097);
              const _0x231c9d = _0x3d014e && _0x3d014e.string ? _0x3d014e.string : _0x2edc38.size !== "N/A" ? _0x2edc38.size : "Unknown";
              _0xa3c685.push(makeStream(_0x3a2934, _0x478097, _0x5f441b, _0x231c9d, "M4U Player Direct", _0x209ac5, _0x49e594, _0x2edc38));
            }
          }
        })));
      } catch (_0x298347) {}
    })));
    const _0xaf93ed = new Set();
    const _0x1ff7e3 = _0xa3c685.filter(_0x3560c1 => {
      if (!_0x3560c1.data.url || _0xaf93ed.has(_0x3560c1.data.url)) {
        return false;
      }
      _0xaf93ed.add(_0x3560c1.data.url);
      return true;
    });
    _0x1ff7e3.sort((_0x229f5f, _0x4d893c) => {
      if (_0x4d893c.qualityRank !== _0x229f5f.qualityRank) {
        return _0x4d893c.qualityRank - _0x229f5f.qualityRank;
      }
      return _0x4d893c.sizeInMB - _0x229f5f.sizeInMB;
    });
    const _epTag = _0x40ca68 === "tv" ? " S" + String(_0x7a567d).padStart(2, "0") + "E" + String(_0x41b1bf).padStart(2, "0") : "";
    return _0x1ff7e3.map(_0x58c7de => {
      const d = _0x58c7de.data;
      if (_epTag) {
        // Label the episode so TV results are distinguishable in the picker.
        d.title = d.title.replace(/^(🎬 [^\n]*)/, "$1" + _epTag);
        d.size = d.title;
        d.description = d.title;
      }
      return d;
    });
  });
}
module.exports = {
  getStreams: getStreams
};
// --- Morrow: Hindi audio label (shared snippet, keep identical across providers) ---
// Puts "(Hindi)" at the front of every stream whose name/title/language says it carries
// Hindi audio, so viewers can spot Hindi links without trying each one.
(function () {
  var HINDI_RE = /\bhindi\b|\bhin\b|\[\s*hi\s*\]|\(\s*hi\s*\)|🇮🇳|हिन्दी|हिंदी/i;
  function isHindi(stream) {
    if (!stream || typeof stream !== "object") return false;
    var lang = String(stream.language || "").toLowerCase();
    if (lang === "hi" || lang === "hin" || lang.indexOf("hindi") !== -1) return true;
    return HINDI_RE.test(String(stream.name || "") + " " + String(stream.title || "") + " " + String(stream.description || ""));
  }
  function tag(list) {
    if (!Array.isArray(list)) return list;
    list.forEach(function (stream) {
      if (!isHindi(stream)) return;
      var name = String(stream.name || "");
      if (/^[​‌‍﻿]*\(Hindi\)/.test(name)) return;
      // Keep any leading zero-width sort tag in front.
      stream.name = name.replace(/^([​‌‍﻿]*)/, "$1(Hindi) ");
      if (!stream.language) stream.language = "hi";
    });
    return list;
  }
  function wrap(fn) {
    if (typeof fn !== "function" || fn.__morrowHindi) return fn;
    var wrapped = function () {
      return Promise.resolve(fn.apply(this, arguments)).then(tag);
    };
    wrapped.__morrowHindi = true;
    return wrapped;
  }
  if (typeof module !== "undefined" && module.exports && typeof module.exports.getStreams === "function") {
    module.exports.getStreams = wrap(module.exports.getStreams);
  }
  var g = typeof globalThis !== "undefined" ? globalThis : typeof global !== "undefined" ? global : null;
  if (g && typeof g.getStreams === "function") g.getStreams = wrap(g.getStreams);
})();
