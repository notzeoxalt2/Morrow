// 4KHDHub — readable build (deobfuscated 2026-12 for maintenance).
// 2026-12 changes:
//  * every link is checked before it is listed (HEAD, falling back to a 2-byte
//    Range GET); dead/expired links are dropped and live ones are marked ✅;
//  * HubCloud "Server : 10Gbps" links are resolved to their direct
//    googleusercontent file (the workers.dev mirrors are often banned/expired:
//    "Access Denied ! Please Generate Link Again");
//  * page requests have a timeout and one retry, so a single slow hop no longer
//    empties the whole result.
var __create = Object.create;
var __defProp = Object.defineProperty;
var __defProps = Object.defineProperties;
var __getOwnPropDesc = Object.getOwnPropertyDescriptor;
var __getOwnPropDescs = Object.getOwnPropertyDescriptors;
var __getOwnPropNames = Object.getOwnPropertyNames;
var __getOwnPropSymbols = Object.getOwnPropertySymbols;
var __getProtoOf = Object.getPrototypeOf;
var __hasOwnProp = Object.prototype.hasOwnProperty;
var __propIsEnum = Object.prototype.propertyIsEnumerable;
var __defNormalProp = (_0x4e72ae, _0x3282fc, _0x221b73) => _0x3282fc in _0x4e72ae ? __defProp(_0x4e72ae, _0x3282fc, {
  enumerable: true,
  configurable: true,
  writable: true,
  value: _0x221b73
}) : _0x4e72ae[_0x3282fc] = _0x221b73;
var __spreadValues = (_0x4d6a07, _0x5914a3) => {
  for (var _0x32fca5 in _0x5914a3 ||= {}) {
    if (__hasOwnProp.call(_0x5914a3, _0x32fca5)) {
      __defNormalProp(_0x4d6a07, _0x32fca5, _0x5914a3[_0x32fca5]);
    }
  }
  if (__getOwnPropSymbols) {
    for (var _0x32fca5 of __getOwnPropSymbols(_0x5914a3)) {
      if (__propIsEnum.call(_0x5914a3, _0x32fca5)) {
        __defNormalProp(_0x4d6a07, _0x32fca5, _0x5914a3[_0x32fca5]);
      }
    }
  }
  return _0x4d6a07;
};
var __spreadProps = (_0x52825b, _0xd74939) => __defProps(_0x52825b, __getOwnPropDescs(_0xd74939));
var __copyProps = (_0x4cbd15, _0x15a416, _0x5eab40, _0x1f3bf3) => {
  if (_0x15a416 && typeof _0x15a416 === "object" || typeof _0x15a416 === "function") {
    for (let _0x1989d1 of __getOwnPropNames(_0x15a416)) {
      if (!__hasOwnProp.call(_0x4cbd15, _0x1989d1) && _0x1989d1 !== _0x5eab40) {
        __defProp(_0x4cbd15, _0x1989d1, {
          get: () => _0x15a416[_0x1989d1],
          enumerable: !(_0x1f3bf3 = __getOwnPropDesc(_0x15a416, _0x1989d1)) || _0x1f3bf3.enumerable
        });
      }
    }
  }
  return _0x4cbd15;
};
var __toESM = (_0x39ed5c, _0x3259c6, _0x27c5fe) => {
  _0x27c5fe = _0x39ed5c != null ? __create(__getProtoOf(_0x39ed5c)) : {};
  return __copyProps(_0x3259c6 || !_0x39ed5c || !_0x39ed5c.__esModule ? __defProp(_0x27c5fe, "default", {
    value: _0x39ed5c,
    enumerable: true
  }) : _0x27c5fe, _0x39ed5c);
};
var __async = (_0x4c12ba, _0x33dc1c, _0x14776b) => {
  return new Promise((_0x1a2e5a, _0x54d7fb) => {
    var _0x269212 = _0x4db031 => {
      try {
        _0x4492b0(_0x14776b.next(_0x4db031));
      } catch (_0x343140) {
        _0x54d7fb(_0x343140);
      }
    };
    var _0x46683d = _0xbc53a0 => {
      try {
        _0x4492b0(_0x14776b.throw(_0xbc53a0));
      } catch (_0x328dfc) {
        _0x54d7fb(_0x328dfc);
      }
    };
    var _0x4492b0 = _0x1c8fe3 => _0x1c8fe3.done ? _0x1a2e5a(_0x1c8fe3.value) : Promise.resolve(_0x1c8fe3.value).then(_0x269212, _0x46683d);
    _0x4492b0((_0x14776b = _0x14776b.apply(_0x4c12ba, _0x33dc1c)).next());
  });
};
var import_cheerio_without_node_native = __toESM(require("cheerio-without-node-native"));
var PROVIDER_NAME = "4KHDHub";
var BASE_URL = "https://4khdhub.one";
var TMDB_URL = "https://api.themoviedb.org/3";
var TMDB_KEY = "439c478a771f35c05022f9feabcca01c";
var USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36";
var HEADERS = {
  "User-Agent": USER_AGENT,
  Referer: BASE_URL + "/"
};
function getInvertedSortTag(_0x368260, _0x392912 = 999999) {
  const _0x2c6b4d = Math.max(0, parseInt(_0x368260, 10) || 0);
  const _0x1aaba3 = Math.max(0, _0x392912 - _0x2c6b4d);
  const _0x5cc5d7 = _0x1aaba3.toString(2).padStart(20, "0");
  return _0x5cc5d7.split("").map(_0x3fbe34 => _0x3fbe34 === "1" ? "﻿" : "​").join("");
}
function resolveSettings(_0x1910f8) {
  let _0x34e00e = {
    sortBy: "quality"
  };
  try {
    let _0x1ec629 = _0x1910f8;
    if (!_0x1ec629 && typeof globalThis !== "undefined") {
      _0x1ec629 = globalThis.SCRAPER_SETTINGS || globalThis.SETTINGS || globalThis.settings;
    }
    if (!_0x1ec629 && typeof global !== "undefined") {
      _0x1ec629 = global.SCRAPER_SETTINGS || global.SETTINGS || global.settings;
    }
    if (!_0x1ec629 && typeof window !== "undefined") {
      _0x1ec629 = window.SCRAPER_SETTINGS || window.SETTINGS || window.settings;
    }
    if (_0x1ec629) {
      var _0x269144 = _0x1ec629.sortBy || _0x1ec629.sort_by || _0x1ec629.sort || "";
      if (typeof _0x269144 === "object" && _0x269144 !== null) {
        _0x269144 = _0x269144.value || _0x269144.label || "";
      }
      var _0x10e861 = String(_0x269144).toLowerCase();
      if (_0x10e861.includes("size") || _0x10e861.includes("largest")) {
        _0x34e00e.sortBy = "size";
      } else {
        _0x34e00e.sortBy = "quality";
      }
    }
  } catch (_0xc1b87b) {
    console.error("[" + PROVIDER_NAME + "] Error parsing settings:", _0xc1b87b);
  }
  return _0x34e00e;
}
function onSettings() {
  return [{
    type: "select",
    key: "sortBy",
    name: "sort_by",
    label: "Sort By",
    options: [{
      label: "Quality Score",
      value: "quality"
    }, {
      label: "Largest Size",
      value: "size"
    }],
    default: "quality"
  }];
}
var REQUEST_TIMEOUT_MS = 10000;
var CHECK_TIMEOUT_MS = 3500;
// Speed: once a working 2160p and a working 1080p link are verified, wait only this much
// longer for the rest; past SOFT_DEADLINE_MS return whatever is ready (unchecked = unverified).
var EARLY_GRACE_MS = 400;
var SOFT_DEADLINE_MS = 7000;
// Per-session caches (kept while the runtime keeps this module loaded).
var META_CACHE = {};
var PAGE_CACHE = {};
var CACHE_TTL_MS = 30 * 60 * 1000;
function cacheGet(store, key) {
  const hit = store[key];
  if (hit && Date.now() - hit.at < CACHE_TTL_MS) return hit.value;
  return undefined;
}
function cachePut(store, key, value) {
  store[key] = { at: Date.now(), value: value };
  return value;
}
function fetchWithTimeout(url, options, timeoutMs) {
  const ms = timeoutMs || REQUEST_TIMEOUT_MS;
  let timer;
  const timeout = new Promise((_, reject) => {
    timer = setTimeout(() => reject(new Error("timeout " + url)), ms + 500);
  });
  return Promise.race([fetch(url, Object.assign({ timeoutMs: ms }, options || {})), timeout]).finally(() => clearTimeout(timer));
}
// Hedged page fetch: under load, TCP connects to these hosts intermittently hang
// (seen: one attempt never connects, the next connects in 0.2 s). If an attempt has
// not answered within HEDGE_DELAYS[i], start another connection in parallel and take
// the first good answer. Definite HTTP refusals (4xx other than 429) stop early.
var HEDGE_DELAYS = [0, 1500, 3500];
var PROVIDER_START = Date.now();
var CHECK_DEADLINE_MS = 20000; // the app gives a provider 30 s; leave room to return
// Start make() now and again after each delay until one answers with an HTTP status.
function hedged(make, delays) {
  return new Promise((resolve) => {
    let pending = delays.length;
    let settled = false;
    const timers = [];
    const finish = (res) => {
      pending--;
      if (settled) return;
      if ((res && res.status) || pending === 0) {
        settled = true;
        timers.forEach((t) => clearTimeout(t));
        resolve(res || null);
      }
    };
    delays.forEach((d) => timers.push(setTimeout(() => {
      if (settled) { pending--; return; }
      make().then(finish, () => finish(null));
    }, d)));
  });
}
function fetchText(url, referer = BASE_URL) {
  return new Promise((resolve, reject) => {
    let settled = false;
    let finished = 0;
    let lastError = null;
    const timers = [];
    const done = (fn, value) => {
      if (settled) return;
      settled = true;
      timers.forEach((t) => clearTimeout(t));
      fn(value);
    };
    const attempt = () => {
      if (settled) return;
      fetchWithTimeout(url, {
        headers: __spreadProps(__spreadValues({}, HEADERS), { Referer: referer + "/" })
      }).then((res) => {
        if (res && res.ok) {
          return res.text().then((text) => done(resolve, text));
        }
        lastError = new Error("HTTP " + (res && res.status) + ": " + url);
        if (res && res.status && res.status !== 429 && res.status < 500) done(reject, lastError);
      }, (e) => {
        lastError = e;
      }).then(() => {
        finished++;
        if (finished === HEDGE_DELAYS.length) done(reject, lastError || new Error("request failed: " + url));
      });
    };
    HEDGE_DELAYS.forEach((delay) => timers.push(setTimeout(attempt, delay)));
  });
}
function absoluteUrl(_0xd4ed16, _0x5995bd = BASE_URL) {
  if (!_0xd4ed16) {
    return "";
  }
  if (/^https?:\/\//i.test(_0xd4ed16)) {
    return _0xd4ed16;
  }
  try {
    return new URL(_0xd4ed16, _0x5995bd).toString();
  } catch (_0x46dae5) {
    return "";
  }
}
function decodeBase64(_0x490bc1) {
  const _0x4340f8 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=";
  const _0x10c34c = String(_0x490bc1 || "").replace(/=+$/, "");
  let _0x512aa0 = "";
  let _0x2b565d = 0;
  let _0x1958f1;
  let _0xfebcb9;
  let _0x15a46f = 0;
  while (_0xfebcb9 = _0x10c34c.charAt(_0x15a46f++)) {
    _0xfebcb9 = _0x4340f8.indexOf(_0xfebcb9);
    if (_0xfebcb9 < 0) {
      continue;
    }
    _0x1958f1 = _0x2b565d % 4 ? _0x1958f1 * 64 + _0xfebcb9 : _0xfebcb9;
    if (_0x2b565d++ % 4) {
      _0x512aa0 += String.fromCharCode(_0x1958f1 >> (_0x2b565d * -2 & 6) & 255);
    }
  }
  return _0x512aa0;
}
function rot13(_0x1d0b77) {
  return String(_0x1d0b77 || "").replace(/[a-zA-Z]/g, _0xbf39d4 => {
    const _0x4bed69 = _0xbf39d4.charCodeAt(0) + 13;
    const _0xa5374d = _0xbf39d4 <= "Z" ? 90 : 122;
    return String.fromCharCode(_0x4bed69 <= _0xa5374d ? _0x4bed69 : _0x4bed69 - 26);
  });
}
function decodeEntities(_0x303951) {
  if (!_0x303951) {
    return "";
  }
  var _0x34a0f1 = /&(nbsp|amp|quot|lt|gt|#038);/g;
  var _0x2c764a = {
    nbsp: " ",
    amp: "&",
    quot: "\"",
    lt: "<",
    gt: ">",
    "#038": "&"
  };
  return _0x303951.replace(_0x34a0f1, function (_0x2accd4, _0x5f5a15) {
    return _0x2c764a[_0x5f5a15];
  }).replace(/&#(\d+);/g, function (_0xa19e75, _0x72ee48) {
    return String.fromCharCode(_0x72ee48);
  });
}
function normalizeTitle(_0x5ce934) {
  return String(_0x5ce934 || "").toLowerCase().replace(/\[[^\]]*]/g, " ").replace(/\b(the|a|an|directors?|cut)\b/g, " ").replace(/[^a-z0-9]+/g, " ").replace(/\s+/g, " ").trim();
}
function titleScore(_0x156f79, _0x5d13ff) {
  const _0xc838ae = normalizeTitle(_0x156f79).split(" ").filter(Boolean);
  const _0x3040ed = new Set(normalizeTitle(_0x5d13ff).split(" ").filter(Boolean));
  if (!_0xc838ae.length) {
    return 0;
  }
  const _0x38bf61 = _0xc838ae.filter(_0x153939 => _0x3040ed.has(_0x153939)).length;
  return _0x38bf61 / _0xc838ae.length;
}
function parseQuality(_0x210c38) {
  var _0x6dc707 = String(_0x210c38 || "").toLowerCase();
  if (_0x6dc707.indexOf("2160") >= 0 || _0x6dc707.indexOf("4k") >= 0) {
    return "2160p";
  }
  if (_0x6dc707.indexOf("1080") >= 0) {
    return "1080p";
  }
  if (_0x6dc707.indexOf("720") >= 0) {
    return "720p";
  }
  if (_0x6dc707.indexOf("480") >= 0) {
    return "480p";
  }
  return "1080p";
}
function getQualityRank(_0x510a11) {
  const _0x11b8a1 = String(_0x510a11).toLowerCase();
  if (_0x11b8a1.includes("2160") || _0x11b8a1.includes("4k") || _0x11b8a1.includes("uhd")) {
    return 4;
  }
  if (_0x11b8a1.includes("1080") || _0x11b8a1.includes("fhd")) {
    return 3;
  }
  if (_0x11b8a1.includes("720") || _0x11b8a1.includes("hd")) {
    return 2;
  }
  if (_0x11b8a1.includes("480") || _0x11b8a1.includes("sd")) {
    return 1;
  }
  return 0;
}
function parseSize(_0x2850ee) {
  const _0x541d3c = String(_0x2850ee || "").match(/([\d.]+)\s*(GB|MB|KB)/i);
  if (_0x541d3c) {
    return _0x541d3c[1] + " " + _0x541d3c[2].toUpperCase();
  } else {
    return "N/A";
  }
}
function isDirectVideo(_0x27bcf1) {
  try {
    const _0x3fd1b0 = new URL(_0x27bcf1).hostname.toLowerCase();
    return _0x3fd1b0.endsWith(".workers.dev") || _0x3fd1b0.endsWith(".r2.cloudflarestorage.com") || _0x3fd1b0.endsWith(".googleusercontent.com");
  } catch (_0x210f80) {
    return false;
  }
}
function getMetadata(_0x1952be, _0x5639a9) {
  return __async(this, null, function* () {
    const _0x50edbd = _0x5639a9 === "tv" || _0x5639a9 === "series" ? "tv" : "movie";
    const _0x4d7c47 = yield fetch(TMDB_URL + "/" + _0x50edbd + "/" + encodeURIComponent(_0x1952be) + "?api_key=" + TMDB_KEY + "&language=en-US", {
      headers: {
        Accept: "application/json",
        "User-Agent": USER_AGENT
      }
    });
    if (!_0x4d7c47.ok) {
      throw new Error("TMDB HTTP " + _0x4d7c47.status);
    }
    const _0x5dc2b0 = yield _0x4d7c47.json();
    const _0x1616ab = _0x50edbd === "tv" ? _0x5dc2b0.first_air_date : _0x5dc2b0.release_date;
    return {
      title: _0x50edbd === "tv" ? _0x5dc2b0.name : _0x5dc2b0.title,
      year: _0x1616ab ? Number(_0x1616ab.slice(0, 4)) : null
    };
  });
}
function findPage(_0x1eb567, _0xa464cf, _0x2f9291) {
  return __async(this, null, function* () {
    const _0x231005 = _0xa464cf && _0x2f9291 ? _0x1eb567.title + " Season " + _0x2f9291 : (_0x1eb567.title + " " + (_0x1eb567.year || "")).trim();
    const _0x4c5d2c = yield fetchText(BASE_URL + "/?s=" + encodeURIComponent(_0x231005));
    const _0x4818c3 = import_cheerio_without_node_native.default.load(_0x4c5d2c);
    let _0x4a60da = null;
    _0x4818c3(".movie-card").each((_0x585828, _0x3ae420) => {
      const _0x38e970 = _0x4818c3(_0x3ae420);
      const _0x4a0ae5 = _0x38e970.find(".movie-card-title").text().trim();
      const _0x25cdf7 = _0x38e970.find(".movie-card-format").text().trim();
      const _0x5117ed = _0x38e970.find(".movie-card-meta").text();
      const _0x4c1acf = _0x38e970.attr("href") || _0x38e970.find("a[href]").first().attr("href");
      if (!_0x4a0ae5 || !_0x4c1acf) {
        return;
      }
      if (_0xa464cf && !/series/i.test(_0x25cdf7)) {
        return;
      }
      if (!_0xa464cf && !/movies?/i.test(_0x25cdf7)) {
        return;
      }
      const _0x37a30d = _0x5117ed.match(/\b(19|20)\d{2}\b/);
      const _0x2eb904 = _0x37a30d ? Number(_0x37a30d[0]) : null;
      let _0xb15b51 = titleScore(_0x1eb567.title, _0x4a0ae5);
      if (_0x1eb567.year && _0x2eb904 === _0x1eb567.year) {
        _0xb15b51 += 0.35;
      } else if (_0x1eb567.year && _0x2eb904 && Math.abs(_0x2eb904 - _0x1eb567.year) > 1) {
        _0xb15b51 -= 0.5;
      }
      if (_0xa464cf && _0x2f9291) {
        const _0x167b50 = _0x4a0ae5.match(/(?:season\s*|s)(\d+)/i);
        if (_0x167b50 && Number(_0x167b50[1]) === Number(_0x2f9291)) {
          _0xb15b51 += 0.4;
        } else if (_0x167b50) {
          _0xb15b51 -= 0.6;
        }
      }
      if (!_0x4a60da || _0xb15b51 > _0x4a60da.score) {
        _0x4a60da = {
          url: absoluteUrl(_0x4c1acf),
          score: _0xb15b51,
          title: _0x4a0ae5
        };
      }
    });
    if (_0x4a60da && _0x4a60da.score >= 0.7) {
      return _0x4a60da.url;
    } else {
      return "";
    }
  });
}
function decodeRedirect(_0x25a3da) {
  return __async(this, null, function* () {
    var _0x264ecf;
    var _0x39a16a;
    if (/hubcloud|hubdrive/i.test(_0x25a3da)) {
      return _0x25a3da;
    }
    try {
      const _0x2cd8ab = yield fetchText(_0x25a3da);
      const _0x111de3 = ((_0x264ecf = _0x2cd8ab.match(/['"]o['"]\s*,\s*['"]([^'"]+)['"]/)) == null ? undefined : _0x264ecf[1]) || ((_0x39a16a = _0x2cd8ab.match(/'o','([^']+)'/)) == null ? undefined : _0x39a16a[1]);
      if (!_0x111de3) {
        return _0x25a3da;
      }
      const _0x4064ac = decodeBase64(rot13(decodeBase64(decodeBase64(_0x111de3))));
      const _0xdc982f = JSON.parse(_0x4064ac);
      if (_0xdc982f.o) {
        return decodeBase64(_0xdc982f.o).trim();
      } else {
        return _0x25a3da;
      }
    } catch (_0x321cd) {
      return _0x25a3da;
    }
  });
}
function findHubCloud(_0x5481da, _0x9f0fbf, _0x38473f) {
  return __async(this, null, function* () {
    const _0x22a7eb = _0x5481da.find("a[href]").get();
    for (const _0x5ac0ef of _0x22a7eb) {
      const _0x37ee63 = _0x38473f(_0x5ac0ef);
      const _0x169c98 = _0x37ee63.attr("href");
      const _0x38d549 = _0x37ee63.text();
      if (!_0x169c98) {
        continue;
      }
      if (/hubcloud/i.test(_0x38d549) || /hubcloud/i.test(_0x169c98)) {
        return decodeRedirect(absoluteUrl(_0x169c98, _0x9f0fbf));
      }
      if (/hubdrive/i.test(_0x38d549) || /hubdrive/i.test(_0x169c98)) {
        const _0x45c0de = yield decodeRedirect(absoluteUrl(_0x169c98, _0x9f0fbf));
        try {
          const _0x472e84 = yield fetchText(_0x45c0de, _0x9f0fbf);
          const _0x15118c = import_cheerio_without_node_native.default.load(_0x472e84);
          const _0x253b74 = _0x15118c("a[href]").filter((_0x34b742, _0x3ffd9e) => {
            const _0x4f309a = _0x15118c(_0x3ffd9e);
            return /hubcloud/i.test(_0x4f309a.text() + " " + (_0x4f309a.attr("href") || ""));
          }).first().attr("href");
          if (_0x253b74) {
            return absoluteUrl(_0x253b74, _0x45c0de);
          }
        } catch (_0x5971b2) {}
      }
    }
    return "";
  });
}
function isTenGbpsLink(url) {
  try {
    const u = new URL(url);
    return /(^|\.)hubcloud\.[a-z]+$/i.test(u.hostname) && /^(pixel|gpdl|fsl|10gbps)/i.test(u.hostname) && u.searchParams.has("id");
  } catch (e) {
    return false;
  }
}
// The 10Gbps button redirects (hubcloud -> *.workers.dev -> link-generator page) and the
// generator page's ?link= is the real file. Walk the Location headers instead of loading
// the slow generator page; fall back to a followed fetch if a hop doesn't expose Location.
function linkParam(url) {
  try {
    return new URL(url).searchParams.get("link") || "";
  } catch (e) {
    return "";
  }
}
function resolveTenGbps(url) {
  return __async(this, null, function* () {
    try {
      let current = url;
      for (let hop = 0; hop < 4; hop++) {
        const hopUrl = current;
        const res = yield hedged(() => fetchWithTimeout(hopUrl, { redirect: "manual", headers: { "User-Agent": USER_AGENT, Referer: "https://hubcloud.mov/" } }, CHECK_TIMEOUT_MS), [0, 1500]);
        const location = res && res.headers && res.headers.get && res.headers.get("location");
        if (!location) break;
        current = new URL(location, current).toString();
        const direct = linkParam(current);
        if (direct && isDirectVideo(direct)) return direct;
        if (isDirectVideo(current) && /googleusercontent/i.test(current)) return current;
      }
    } catch (e) {}
    try {
      const res = yield fetchWithTimeout(url, { headers: { "User-Agent": USER_AGENT, Referer: "https://hubcloud.mov/" } });
      const finalUrl = res && res.url || "";
      let link = "";
      try {
        link = new URL(finalUrl).searchParams.get("link") || "";
      } catch (e) {}
      if (!link && res && typeof res.text === "function") {
        const html = yield res.text();
        const m = html.match(/https:\/\/video-downloads\.googleusercontent\.com\/[^"'\s<>]+/);
        link = m ? m[0].replace(/&amp;/g, "&") : "";
      }
      return link && isDirectVideo(link) ? link : null;
    } catch (e) {
      return null;
    }
  });
}
// "ok": host answered with a non-HTML body (video/octet-stream);
// "dead": a definite refusal (403/404/410, 5xx, or an HTML error page);
// "unknown": the check itself timed out, so the link may still play.
function checkLink(url, headers) {
  return __async(this, null, function* () {
    const looksLikeVideo = (res) => {
      if (!res || !(res.status === 200 || res.status === 206)) return false;
      const ct = String(res.headers && res.headers.get && res.headers.get("content-type") || "").toLowerCase();
      return !/text\/|json|html/.test(ct);
    };
    try {
      // Past the overall deadline, report "unknown" instead of waiting (kept, marked unverified).
      if (Date.now() - PROVIDER_START > CHECK_DEADLINE_MS) return "unknown";
      // Hedge the HEAD: a second connection after 1.2 s if the first hangs.
      const head = yield hedged(() => fetchWithTimeout(url, { method: "HEAD", headers }, CHECK_TIMEOUT_MS), [0, 1200]);
      if (looksLikeVideo(head)) return "ok";
      // A stalled host (status 0 = timeout) or a definite refusal is final, so we never wait twice;
      // only an odd HEAD answer (405, 200 text, ...) is retried with a 2-byte ranged GET.
      if (!head || !head.status) return "unknown";
      if (head.status === 403 || head.status === 404 || head.status === 410 || head.status >= 500) return "dead";
    } catch (e) {
      return "unknown";
    }
    try {
      const get = yield fetchWithTimeout(url, { headers: Object.assign({}, headers, { Range: "bytes=0-1" }) }, CHECK_TIMEOUT_MS);
      if (!get || !get.status) return "unknown";
      return looksLikeVideo(get) ? "ok" : "dead";
    } catch (e) {
      return "unknown";
    }
  });
}
function extractHubCloud(_0x59ad34, _0x226bb1) {
  return __async(this, null, function* () {
    var _0x54edc1;
    try {
      let _0x279e05 = yield fetchText(_0x59ad34, _0x59ad34);
      let _0x15aa61 = _0x59ad34;
      const _0x1763cb = ((_0x54edc1 = _0x279e05.match(/var url\s*=\s*['"]([^'"]+)['"]/)) == null ? undefined : _0x54edc1[1]) || import_cheerio_without_node_native.default.load(_0x279e05)("#download").attr("href");
      if (_0x1763cb) {
        _0x15aa61 = absoluteUrl(_0x1763cb, _0x59ad34);
        _0x279e05 = yield fetchText(_0x15aa61, _0x59ad34);
      }
      const _0x5837b5 = import_cheerio_without_node_native.default.load(_0x279e05);
      const _0x40e73e = _0x5837b5("div.card-header").text().replace(/\s+/g, " ").trim() || _0x5837b5("title").text().trim() || _0x226bb1.title;
      const _0x24960f = parseSize(_0x5837b5("i#size, #size").first().text());
      const _0x20594d = _0x24960f !== "N/A" ? _0x24960f : _0x226bb1.size;
      const _0x4d7da4 = parseQuality(_0x40e73e);
      const _0x629cc1 = [];
      const tenGbps = [];
      _0x5837b5("a[href]").each((_0x2a6cdd, _0x5beb9e) => {
        const _0x11b500 = _0x5837b5(_0x5beb9e).attr("href");
        if (!_0x11b500) {
          return;
        }
        if (isTenGbpsLink(_0x11b500)) {
          tenGbps.push(_0x11b500);
          return;
        }
        if (!isDirectVideo(_0x11b500)) {
          return;
        }
        _0x629cc1.push({
          url: _0x11b500,
          title: _0x40e73e,
          quality: _0x4d7da4,
          size: _0x20594d,
          server: "Worker"
        });
      });
      const resolved = yield Promise.all(tenGbps.slice(0, 2).map(resolveTenGbps));
      resolved.filter(Boolean).forEach((url) => _0x629cc1.unshift({
        url: url,
        title: _0x40e73e,
        quality: _0x4d7da4,
        size: _0x20594d,
        server: "10Gbps"
      }));
      return _0x629cc1;
    } catch (_0x340fa7) {
      return [];
    }
  });
}
function extractStreams(_0x7c28ce, _0x30eca4, _0x1b24e2, _0x7b2be7, onItems) {
  return __async(this, null, function* () {
    // The post page lists every episode of the season, so other episodes reuse it.
    let _0xb5ca78 = cacheGet(PAGE_CACHE, "post:" + _0x7c28ce);
    if (_0xb5ca78 === undefined) _0xb5ca78 = cachePut(PAGE_CACHE, "post:" + _0x7c28ce, yield fetchText(_0x7c28ce));
    const _0x350f69 = import_cheerio_without_node_native.default.load(_0xb5ca78);
    const _0x1bada5 = [];
    if (_0x30eca4 && _0x1b24e2 && _0x7b2be7) {
      const _0x485870 = "S" + String(_0x1b24e2).padStart(2, "0");
      const _0x353328 = "Episode-" + String(_0x7b2be7).padStart(2, "0");
      _0x350f69(".episode-item").each((_0x553eb6, _0x14c596) => {
        const _0x4792c8 = _0x350f69(_0x14c596);
        if (!_0x4792c8.find(".episode-title").text().includes(_0x485870)) {
          return;
        }
        _0x4792c8.find(".episode-download-item").each((_0x49c959, _0x1becc0) => {
          if (_0x350f69(_0x1becc0).text().includes(_0x353328)) {
            _0x1bada5.push(_0x350f69(_0x1becc0));
          }
        });
      });
    } else {
      _0x350f69(".download-item").each((_0x432228, _0x5bebd3) => _0x1bada5.push(_0x350f69(_0x5bebd3)));
    }
    const _0x4e9611 = yield Promise.all(_0x1bada5.map(_0x5ad8f6 => __async(this, null, function* () {
      const _0x274bac = _0x5ad8f6.text().replace(/\s+/g, " ").trim();
      const _0x116ac9 = {
        title: _0x5ad8f6.find(".file-title, .episode-file-title").text().trim() || _0x274bac,
        quality: parseQuality(_0x274bac),
        size: parseSize(_0x274bac)
      };
      const _0x71d80f = yield findHubCloud(_0x5ad8f6, _0x7c28ce, _0x350f69);
      const found = _0x71d80f ? yield extractHubCloud(_0x71d80f, _0x116ac9) : [];
      // Hand links over as soon as this quality is resolved, so checks start right away.
      if (onItems && found.length) onItems(found);
      return found;
    })));
    return _0x4e9611.flat();
  });
}
function buildStreamObject(_0x2aeb97, _0x229304, _0x441cb2, _0x5659e5, _0x2d13bd, _0x53c941, _0x7800d4, _0x560ef7, _0x128f64) {
  var _0xf0f028 = "";
  try {
    _0xf0f028 = decodeURIComponent(_0x441cb2 || "");
  } catch (_0x575bae) {
    _0xf0f028 = _0x441cb2 || "";
  }
  var _0x545d58 = decodeEntities(_0x229304 || "").replace(/[\n\t]+/g, " ").replace(/\s{2,}/g, " ").trim();
  var _0x3b32cb = (_0x545d58 + " " + _0xf0f028).toLowerCase();
  var _0x2e0ad7 = _0x5659e5;
  var _0x6ed6e1 = _0x3b32cb.match(/\b(2160p|4k|1080p|720p|480p)\b/i);
  if (_0x6ed6e1) {
    var _0x31548f = _0x6ed6e1[1].toLowerCase();
    if (_0x31548f === "4k" || _0x31548f === "2160p") {
      _0x2e0ad7 = "2160p";
    } else if (_0x31548f === "1080p") {
      _0x2e0ad7 = "1080p";
    } else if (_0x31548f === "720p") {
      _0x2e0ad7 = "720p";
    } else if (_0x31548f === "480p") {
      _0x2e0ad7 = "480p";
    }
  }
  if (!_0x2e0ad7 || _0x2e0ad7 === "N/A") {
    _0x2e0ad7 = parseQuality(_0x3b32cb);
  }
  var _0x1ebd5a = getQualityRank(_0x2e0ad7);
  var _0xb1414a = "Single-Audio";
  if (/\b(multi|multi\-audio)\b/i.test(_0x3b32cb)) {
    _0xb1414a = "Multi-Audio";
  } else if (/\b(dual|dual\-audio|dubbed|hindi)\b/i.test(_0x3b32cb) || decodeEntities(_0x2aeb97 || "").toLowerCase().includes("dual audio")) {
    _0xb1414a = "Dual-Audio";
  }
  if (/hindi|(^|[^a-z])hin([^a-z]|$)/i.test(_0x3b32cb)) {
    _0xb1414a += " (Hindi)";
  }
  var _0x2f1555 = _0x2d13bd && _0x2d13bd !== "N/A" ? _0x2d13bd : "N/A";
  var _0x4809f9 = _0x545d58.match(/\[\s*(\d+(?:\.\d+)?\s*[MG]B)\s*\]/i) || _0x545d58.match(/(\d+(?:\.\d+)?\s*[MG]B)/i) || _0xf0f028.match(/(\d+(?:\.\d+)?\s*[MG]B)/i);
  if (_0x4809f9) {
    _0x2f1555 = _0x4809f9[1].toUpperCase().replace(/\s+/g, "");
  }
  var _0xda9764 = 0;
  if (_0x2f1555 !== "N/A") {
    var _0x42d8b8 = _0x2f1555.match(/([\d.]+)\s*(GB|MB)/i);
    if (_0x42d8b8) {
      var _0x51c865 = parseFloat(_0x42d8b8[1]);
      var _0x5ed9ca = _0x42d8b8[2].toUpperCase();
      _0xda9764 = Math.floor(_0x5ed9ca.includes("GB") ? _0x51c865 * 1024 : _0x51c865);
    }
  }
  var _0x232b9b = "";
  if (_0x128f64 === "size") {
    _0x232b9b = getInvertedSortTag(_0xda9764, 999999);
  } else {
    _0x232b9b = getInvertedSortTag(_0x1ebd5a * 100000 + _0xda9764, 999999);
  }
  var _0x211183 = "" + _0x232b9b + PROVIDER_NAME + " | " + _0x2e0ad7 + " | " + _0xb1414a;
  var _0x12001b = _0x560ef7 && _0x560ef7.title ? _0x560ef7.title : _0x2aeb97;
  var _0x10d114 = _0x560ef7 && _0x560ef7.year ? _0x560ef7.year : "2026";
  var _0x33cd67 = _0x7800d4 && (_0x7800d4.startsWith("S") || _0x7800d4.includes("E")) ? "🎬 " + _0x12001b + " - (" + _0x10d114 + ") | " + _0x7800d4.replace(/E0*(\d+)/i, "E$1").replace(/S0*(\d+)/i, "S$1") : "🎬 " + _0x12001b + " - (" + _0x10d114 + ")";
  var _0x823426 = _0x2e0ad7 === "2160p" ? "⚡" : _0x2e0ad7 === "720p" ? "💎" : "🔥";
  var _0x2d728e = /\.mp4($|\?)/i.test(_0xf0f028) || /\.mp4\b/i.test(_0x545d58) ? "MP4" : "MKV";
  var _0x3c3b37 = _0x823426 + " " + _0x2e0ad7 + " | 💾 " + _0x2f1555 + " | 📼 " + _0x2d728e;
  var _0x42cf24 = /\bhdr10\+/i.test(_0x3b32cb) ? "HDR10+" : /\bhdr10\b/i.test(_0x3b32cb) ? "HDR10" : "HDR";
  var _0x15341d = /\b(h\.?265|x265|hevc)\b/i.test(_0x3b32cb) ? "H.265" : "H.264";
  var _0x7ca5cb = ["🌈 " + _0x42cf24, "🎥 " + _0x15341d];
  if (/\b(dolby\s*vision|dovi|\.dv\.)\b/i.test(_0x3b32cb) || /[\.\-_]dv[\.\-_]/i.test(_0x3b32cb)) {
    _0x7ca5cb.push("👁️ DV");
  }
  var _0x5dd2c5 = _0x7ca5cb.join(" | ");
  var _0x4816c3 = /\btruehd\s*7\.1\b/i.test(_0x3b32cb) ? "TrueHD 7.1" : /\bddp5\.1\b/i.test(_0x3b32cb) || /\beac3\b/i.test(_0x3b32cb) ? "DDP5.1" : "DD5.1";
  var _0x50e897 = /\batmos\b/i.test(_0x3b32cb) ? " • 🔊 Atmos" : "";
  var _0x5420e5 = "🌍 " + _0xb1414a + " | 🎧 " + _0x4816c3 + _0x50e897;
  var _0x56bb12 = /\b(bluray|blu\-ray)\b/i.test(_0x3b32cb) ? "BluRay" : "WEB-DL";
  var _0x5366fc = "⛓️‍💥 4KHDHub.com 📥 " + _0x56bb12;
  var _0x357d0a = _0x33cd67 + "\n" + _0x3c3b37 + "\n" + _0x5dd2c5 + "\n" + _0x5420e5 + "\n" + _0x5366fc;
  return {
    qualityRank: _0x1ebd5a,
    sizeInMB: _0xda9764,
    data: {
      name: _0x211183,
      title: _0x357d0a,
      size: _0x357d0a,
      description: _0x357d0a,
      url: _0x441cb2 || "",
      behaviorHints: {
        notWebReady: !String(_0x441cb2 || "").includes("r2.cloudflarestorage.com"),
        proxyHeaders: String(_0x441cb2 || "").includes("r2.cloudflarestorage.com") ? {} : {
          request: _0x53c941 || {
            Referer: BASE_URL + "/"
          }
        }
      }
    }
  };
}
function getStreams(_0x4254aa, _0xc04dac, _0x5fa589 = null, _0x4eb021 = null, _0x30b283 = {}) {
  return __async(this, null, function* () {
    const _0x2494e0 = _0xc04dac === "tv" || _0xc04dac === "series";
    if (!_0x4254aa || !_0x2494e0 && _0xc04dac !== "movie") {
      return [];
    }
    try {
      PROVIDER_START = Date.now();
      const _0x7a8d6e = resolveSettings(_0x30b283);
      console.log("[" + PROVIDER_NAME + "] Request: tmdbId=" + _0x4254aa + " type=" + _0xc04dac + " S=" + _0x5fa589 + " E=" + _0x4eb021 + " mode=" + _0x7a8d6e.sortBy);
      const metaKey = (_0x2494e0 ? "tv:" : "movie:") + _0x4254aa;
      let _0x39a46f = cacheGet(META_CACHE, metaKey);
      if (!_0x39a46f) _0x39a46f = cachePut(META_CACHE, metaKey, yield getMetadata(_0x4254aa, _0xc04dac));
      // Search result (post URL) per show+season, so the next episode skips the search.
      const pageKey = metaKey + ":" + (_0x2494e0 ? _0x5fa589 : "");
      let _0x1bc24e = cacheGet(PAGE_CACHE, "find:" + pageKey);
      if (_0x1bc24e === undefined) {
        _0x1bc24e = yield findPage(_0x39a46f, _0x2494e0, _0x5fa589);
        if (_0x1bc24e) cachePut(PAGE_CACHE, "find:" + pageKey, _0x1bc24e);
      }
      if (!_0x1bc24e) {
        return [];
      }
      const playHeaders = { Referer: BASE_URL + "/", "User-Agent": USER_AGENT };
      // Check each link the moment it is resolved (all in parallel), and stop waiting once
      // a working 2160p and a working 1080p are in hand (plus a short grace for the rest),
      // or at the soft deadline. Anything not checked by then is kept as unverified.
      const _0x306e5c = {};
      const candidates = [];
      const pendingChecks = [];
      let signalEnough;
      const enough = new Promise((resolve) => { signalEnough = resolve; });
      const qualityOf = (item) => {
        const text = (item.quality || "") + " " + (item.title || "");
        return /2160p|\b4k\b/i.test(text) ? "2160p" : /1080p/i.test(text) ? "1080p" : "";
      };
      const haveEnough = () => {
        const ok = candidates.filter((c) => c.check === "ok").map(qualityOf);
        return ok.indexOf("2160p") !== -1 && ok.indexOf("1080p") !== -1;
      };
      const onItems = (items) => {
        items.forEach((item) => {
          if (!isDirectVideo(item.url) || _0x306e5c[item.url]) return;
          _0x306e5c[item.url] = true;
          candidates.push(item);
          pendingChecks.push(checkLink(item.url, playHeaders).then((verdict) => {
            item.check = verdict;
            if (haveEnough()) signalEnough();
          }));
        });
      };
      const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
      const allDone = extractStreams(_0x1bc24e, _0x2494e0, _0x5fa589, _0x4eb021, onItems)
        .catch(() => [])
        .then(() => Promise.all(pendingChecks));
      const softDeadline = sleep(Math.max(0, SOFT_DEADLINE_MS - (Date.now() - PROVIDER_START))).then(() => {
        // Nothing found yet: keep waiting for the full run instead of returning empty.
        return candidates.length ? null : allDone;
      });
      yield Promise.race([allDone, enough.then(() => sleep(EARLY_GRACE_MS)), softDeadline]);
      const _0x5e6439 = candidates.slice();
      var _0xef19b6 = "";
      if (_0x2494e0) {
        var _0x3055c2 = parseInt(_0x5fa589, 10) || 1;
        var _0x39d3f9 = parseInt(_0x4eb021, 10) || 1;
        _0xef19b6 = "S" + (_0x3055c2 < 10 ? "0" : "") + _0x3055c2 + "E" + (_0x39d3f9 < 10 ? "0" : "") + _0x39d3f9;
      }
      const _0x3d0688 = [];
      _0x5e6439.forEach((item) => { if (!item.check) item.check = "unknown"; });
      const checks = _0x5e6439.map((item) => item.check);
      const live = _0x5e6439.filter((item) => item.check !== "dead");
      console.log("[" + PROVIDER_NAME + "] Link check: " + checks.filter((c) => c === "ok").length + " working, " + checks.filter((c) => c === "unknown").length + " unverified, " + checks.filter((c) => c === "dead").length + " dead of " + _0x5e6439.length + " after " + (Date.now() - PROVIDER_START) + " ms");
      for (let _0x47c1f0 = 0; _0x47c1f0 < live.length; _0x47c1f0++) {
        const _0x54b73a = live[_0x47c1f0];
        const _0x2ed82f = _0x54b73a.title + " [" + _0x54b73a.size + "] " + _0x54b73a.quality;
        const _0x413a01 = buildStreamObject(_0x39a46f.title, _0x2ed82f, _0x54b73a.url, _0x54b73a.quality, _0x54b73a.size, {
          Referer: BASE_URL + "/",
          "User-Agent": USER_AGENT
        }, _0xef19b6.trim(), _0x39a46f, _0x7a8d6e.sortBy);
        const verified = _0x54b73a.check === "ok";
        const badge = verified ? "✅ Working" : "⚠️ Unverified";
        // Leading zero-width tag keeps verified links ahead of unverified ones in name-sorted lists.
        _0x413a01.data.name = (verified ? "​" : "﻿") + _0x413a01.data.name.replace(PROVIDER_NAME + " |", PROVIDER_NAME + " " + (verified ? "✅" : "⚠️") + " |") + " | " + (_0x54b73a.server || "Worker");
        _0x413a01.data.title += " | " + badge;
        _0x413a01.data.description = _0x413a01.data.title;
        _0x413a01.data.size = _0x413a01.data.title;
        _0x413a01.verified = verified;
        _0x3d0688.push(_0x413a01);
      }
      _0x3d0688.sort((_0x584dc8, _0x54da6d) => {
        if (_0x584dc8.verified !== _0x54da6d.verified) {
          return _0x584dc8.verified ? -1 : 1;
        }
        if (_0x7a8d6e.sortBy === "size") {
          return _0x54da6d.sizeInMB - _0x584dc8.sizeInMB;
        } else {
          if (_0x54da6d.qualityRank !== _0x584dc8.qualityRank) {
            return _0x54da6d.qualityRank - _0x584dc8.qualityRank;
          }
          return _0x54da6d.sizeInMB - _0x584dc8.sizeInMB;
        }
      });
      console.log("[" + PROVIDER_NAME + "] Returning " + _0x3d0688.length + " stream(s) sorted by " + _0x7a8d6e.sortBy);
      return _0x3d0688.map(_0x2e2404 => _0x2e2404.data);
    } catch (_0x453f29) {
      console.error("[" + PROVIDER_NAME + "] Execution error: " + _0x453f29.message);
      return [];
    }
  });
}
module.exports = {
  getStreams: getStreams,
  onSettings: onSettings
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
