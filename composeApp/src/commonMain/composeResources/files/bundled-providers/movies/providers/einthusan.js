'use strict';

// Einthusan via the asaddon Stremio addon (einthusan.asaddon.com).
// 2026-12: the addon now returns signed CDN URLs under "/d/etv/content/...".
// The old provider rebuilt "cdn1.einthusan.io/etv/content/D<id>.mp4" (no "/d/")
// and "cdn2 .../B<id>.mp4", both of which now 404, so we use the addon URL as-is.
// einthusan.tv itself (premium login) no longer resolves, so that path was dropped.

var EINTHUSAN_BASE = "https://einthusan.asaddon.com";
var TMDB_API_KEY = "439c478a771f35c05022f9feabcca01c";
var PROVIDER_NAME = "Einthusan";
var REQUEST_TIMEOUT_MS = 10000;

var LANGUAGES = {
  langHindi: { path: "hindi", label: "Hindi 🇮🇳" },
  langTamil: { path: "tamil", label: "Tamil" },
  langTelugu: { path: "telugu", label: "Telugu" },
  langMalayalam: { path: "malayalam", label: "Malayalam" },
  langKannada: { path: "kannada", label: "Kannada" },
  langBengali: { path: "bengali", label: "Bengali 🇧🇩" }
};
var LANGUAGE_ORDER = ["hindi", "tamil", "telugu", "malayalam", "kannada", "bengali"];

var DEFAULT_HEADERS = {
  "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
  Accept: "application/json,text/plain,*/*",
  "Accept-Language": "en-US,en;q=0.9"
};
var STREAM_HEADERS = {
  "User-Agent": DEFAULT_HEADERS["User-Agent"],
  Referer: "https://einthusan.tv/"
};

function onSettings() {
  return Promise.resolve([
    { type: "header", label: "Language Preferences" },
    { type: "toggle", key: "langHindi", label: "Enable Hindi 🇮🇳", defaultValue: true },
    { type: "toggle", key: "langTamil", label: "Enable Tamil 🇮🇳", defaultValue: true },
    { type: "toggle", key: "langTelugu", label: "Enable Telugu 🇮🇳", defaultValue: true },
    { type: "toggle", key: "langMalayalam", label: "Enable Malayalam 🇮🇳", defaultValue: true },
    { type: "toggle", key: "langKannada", label: "Enable Kannada 🇮🇳", defaultValue: true },
    { type: "toggle", key: "langBengali", label: "Enable Bengali 🇧🇩", defaultValue: true }
  ]);
}

function withTimeout(promise, ms) {
  return new Promise(function (resolve, reject) {
    var t = setTimeout(function () { reject(new Error("timeout")); }, ms);
    promise.then(function (v) { clearTimeout(t); resolve(v); }, function (e) { clearTimeout(t); reject(e); });
  });
}

function fetchJson(url) {
  return withTimeout(fetch(url, { headers: DEFAULT_HEADERS }), REQUEST_TIMEOUT_MS)
    .then(function (res) { return res.ok ? res.json() : null; })
    .catch(function () { return null; });
}

var pad2 = function (n) { return String(parseInt(n == null ? 0 : n, 10) || 0).padStart(2, "0"); };

function isProxyUrl(u) {
  u = String(u || "");
  return u.indexOf("workers.dev") !== -1 || /[?&]url=/.test(u);
}

function resolveProxyUrl(url) {
  return withTimeout(fetch(url, { redirect: "follow", headers: DEFAULT_HEADERS }), REQUEST_TIMEOUT_MS)
    .then(function (res) {
      var finalUrl = res.url || url;
      if ([".m3u8", ".mp4", ".mkv"].some(function (x) { return finalUrl.indexOf(x) !== -1; })) return finalUrl;
      var ct = (res.headers.get("content-type") || "");
      if (ct.indexOf("text/plain") !== -1) return res.text().then(function (t) { return t.trim(); });
      if (ct.indexOf("application/json") !== -1) {
        return res.json().then(function (j) { return j && (j.url || j.stream || j.src) || null; });
      }
      return finalUrl;
    })
    .catch(function () { return null; });
}

function parseQuality(title) {
  var m = String(title || "").match(/(2160p|1440p|1080p|720p|480p|360p|4k)/i);
  if (!m) return "1080p";
  return m[1].toLowerCase() === "4k" ? "2160p" : m[1].toLowerCase();
}

function parseSize(title) {
  var m = String(title || "").match(/([\d.]+\s*(?:GB|MB))/i);
  return m ? m[1] : null;
}

function getStreams(tmdbId, mediaType, season, episode) {
  var isTv = mediaType === "tv" || mediaType === "series";
  var settings = globalThis.SCRAPER_SETTINGS || {};
  var langs = Object.keys(LANGUAGES)
    .filter(function (k) { return settings[k] !== false; })
    .map(function (k) { return LANGUAGES[k]; });

  var tmdbUrl = "https://api.themoviedb.org/3/" + (isTv ? "tv" : "movie") + "/" + tmdbId +
    "?api_key=" + TMDB_API_KEY + "&append_to_response=external_ids";

  return fetchJson(tmdbUrl).then(function (meta) {
    if (!meta) return [];
    var imdbId = (meta.external_ids && meta.external_ids.imdb_id) || meta.imdb_id;
    if (!imdbId) return [];
    var title = meta.title || meta.name || "Movie";
    var date = meta.release_date || meta.first_air_date || "";
    var yearPart = date ? " - (" + date.substring(0, 4) + ")" : "";
    var epPart = isTv ? " S" + pad2(season || 1) + "E" + pad2(episode || 1) : "";
    var suffix = isTv ? "/stream/series/" + imdbId + ":" + (season || 1) + ":" + (episode || 1) + ".json"
      : "/stream/movie/" + imdbId + ".json";

    return Promise.all(langs.map(function (lang) {
      return fetchJson(EINTHUSAN_BASE + "/" + lang.path + suffix).then(function (data) {
        var list = data && Array.isArray(data.streams) ? data.streams : [];
        return Promise.all(list.map(function (s) {
          if (!s || typeof s.url !== "string" || !/^https/.test(s.url) || s.externalUrl || s.url.indexOf("github.com") !== -1) {
            return null;
          }
          var urlP = isProxyUrl(s.url) ? resolveProxyUrl(s.url) : Promise.resolve(s.url);
          return urlP.then(function (url) {
            if (!url) return null;
            var quality = parseQuality(s.title);
            var size = parseSize(s.title);
            var desc = "🎦 " + title + epPart + yearPart + "\n⚡ " + quality + " | 🗣️ " + lang.label +
              "\n🎞️ MP4" + (size ? " | 💾 " + size : "");
            return {
              name: PROVIDER_NAME + " | " + quality + " | " + lang.label,
              title: desc,
              size: size || undefined,
              description: desc,
              url: url,
              quality: quality,
              headers: STREAM_HEADERS,
              langKey: lang.path,
              behaviorHints: s.behaviorHints || {}
            };
          });
        }));
      });
    })).then(function (groups) {
      var out = [];
      var seen = {};
      groups.forEach(function (g) {
        g.forEach(function (s) {
          if (s && !seen[s.url]) { seen[s.url] = true; out.push(s); }
        });
      });
      return out.sort(function (a, b) {
        return LANGUAGE_ORDER.indexOf(a.langKey) - LANGUAGE_ORDER.indexOf(b.langKey);
      });
    });
  }).catch(function (e) {
    console.error("[Einthusan] failure:", e && e.message);
    return [];
  });
}

if (typeof module !== "undefined" && module.exports) {
  module.exports = { getStreams: getStreams, onSettings: onSettings };
} else {
  global.getStreams = getStreams;
  global.onSettings = onSettings;
}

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
