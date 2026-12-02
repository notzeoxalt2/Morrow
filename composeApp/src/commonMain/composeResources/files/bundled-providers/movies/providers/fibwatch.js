// FibWatch (fibwatch.art)
// 2026-12 rewrite: the site now serves the direct b-cdn file in a <source src> on every
// /watch/ page, and /ajax/resolution_switcher.php returns /watch/<id> pages (not shortener
// links), so the old shortener parser found nothing. Series episodes are listed by
// /ajax/episodes.php with a "display" field (S01E01, S01E04-05, "S02" season packs).
// Search must use a mobile UA (desktop UA gets a Cloudflare challenge). The b-cdn files
// require a fibwatch Referer.

var cheerio = require("cheerio-without-node-native");

var BASE_URL = "https://fibwatch.art";
var TMDB_API_KEY = "439c478a771f35c05022f9feabcca01c";
var REQUEST_TIMEOUT_MS = 10000;
var BROWSER_UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Mobile Safari/537.36";
var HEADERS = {
  "User-Agent": BROWSER_UA,
  Referer: BASE_URL + "/"
};
var PLAYBACK_HEADERS = {
  "User-Agent": BROWSER_UA,
  Referer: BASE_URL + "/"
};
var QUALITY_RANK = { "4K": 5, "1080p": 4, "720p": 3, "480p": 2, "360p": 1, Unknown: 0 };

function withTimeout(promise, ms) {
  return new Promise(function (resolve, reject) {
    var t = setTimeout(function () { reject(new Error("timeout")); }, ms || REQUEST_TIMEOUT_MS);
    promise.then(function (v) { clearTimeout(t); resolve(v); }, function (e) { clearTimeout(t); reject(e); });
  });
}

function getText(url, referer) {
  var h = Object.assign({}, HEADERS);
  if (referer) h.Referer = referer;
  return withTimeout(fetch(url, { headers: h })).then(function (r) { return r.ok ? r.text() : ""; }).catch(function () { return ""; });
}

function getJson(url, referer) {
  return getText(url, referer).then(function (t) {
    try { return JSON.parse(t); } catch (e) { return null; }
  });
}

function absUrl(u) {
  if (!u) return "";
  u = u.replace(/\\\//g, "/");
  return /^https?:/.test(u) ? u : BASE_URL + (u.charAt(0) === "/" ? "" : "/") + u;
}

function extractQuality(s) {
  s = (s || "").toLowerCase();
  if (s.indexOf("2160") !== -1 || s.indexOf("4k") !== -1) return "4K";
  if (s.indexOf("1080") !== -1) return "1080p";
  if (s.indexOf("720") !== -1) return "720p";
  if (s.indexOf("480") !== -1) return "480p";
  if (s.indexOf("360") !== -1) return "360p";
  return "Unknown";
}

function normalize(s) {
  return String(s || "").toLowerCase().replace(/&amp;/g, "&").replace(/[^a-z0-9]+/g, " ").trim();
}

function searchSite(title) {
  return getText(BASE_URL + "/search?keyword=" + encodeURIComponent(title) + "&page_id=1").then(function (html) {
    var $ = cheerio.load(html || "");
    var out = [];
    $("div.video-thumb").each(function (i, el) {
      var href = $("a", el).attr("href");
      var t = $("p.hptag", el).text().trim() || $("img", el).attr("alt") || "";
      if (href) out.push({ title: t.replace(/^[\s⁣​]+/, ""), url: absUrl(href) });
    });
    return out;
  });
}

// Title must start with the TMDB title followed by "(year)" (movies) or "(...)" (series).
function matchesTitle(itemTitle, wanted, year, isTv) {
  var t = normalize(itemTitle);
  var w = normalize(wanted);
  if (t.indexOf(w + " ") !== 0) return false;
  var ym = itemTitle.match(/\((\d{4})\)/);
  if (!isTv && year && ym && Math.abs(parseInt(ym[1], 10) - year) > 1) return false;
  return true;
}

function getVideoId(html) {
  var $ = cheerio.load(html || "");
  return $("input#video-id").attr("value") || null;
}

function getSourceUrl(html) {
  var $ = cheerio.load(html || "");
  var src = $("video source").attr("src") || $("source").attr("src");
  if (!src) {
    var m = (html || "").match(/https?:\/\/[^\s"'`<>]+?\.b-cdn\.net\/[^\s"'`<>]+\.(?:mkv|mp4|m3u8)/i);
    src = m ? m[0] : null;
  }
  return src ? encodeURI(decodeURI(src)) : null;
}

// From one watch page, collect every quality variant via the resolution switcher.
function collectVariants(pageUrl, html) {
  var vid = getVideoId(html);
  var own = getSourceUrl(html);
  var base = own ? [{ url: own, page: pageUrl }] : [];
  if (!vid) return Promise.resolve(base);
  return getJson(BASE_URL + "/ajax/resolution_switcher.php?video_id=" + vid, pageUrl).then(function (j) {
    var entries = [].concat((j && j.popup) || [], (j && j.current) || []).filter(function (e) { return e && e.url; });
    var seenPages = {};
    entries = entries.filter(function (e) {
      var u = absUrl(e.url);
      if (seenPages[u] || e.selected) return false;
      seenPages[u] = true;
      return true;
    });
    return Promise.all(entries.map(function (e) {
      var u = absUrl(e.url);
      return getText(u, pageUrl).then(function (h) {
        var s = getSourceUrl(h);
        return s ? { url: s, page: u, res: e.res } : null;
      });
    })).then(function (rest) { return base.concat(rest.filter(Boolean)); });
  });
}

function buildStream(item, meta, isTv, season, episode) {
  var lower = decodeURIComponent(item.url).toLowerCase();
  var quality = extractQuality(lower);
  if (quality === "Unknown") quality = extractQuality(item.res);
  var audio = "Single-Audio", lang = "Hindi";
  if (lower.indexOf("dual") !== -1 || (lower.indexOf("hindi") !== -1 && lower.indexOf("english") !== -1)) {
    audio = "Dual-Audio"; lang = "English • Hindi";
  } else if (lower.indexOf("multi") !== -1) {
    audio = "Multi-Audio"; lang = "Multilingual";
  } else if (lower.indexOf("bangla") !== -1 || lower.indexOf("bengali") !== -1 || /\bben\b/.test(lower)) {
    lang = "Bangla";
  } else if (lower.indexOf("tamil") !== -1) {
    lang = "Tamil";
  } else if (lower.indexOf("telugu") !== -1) {
    lang = "Telugu";
  } else if (lower.indexOf("english") !== -1) {
    lang = "English";
  }
  var fmt = lower.indexOf(".mp4") !== -1 ? "MP4" : lower.indexOf(".m3u8") !== -1 ? "M3U8 / HLS" : "MKV";
  var name = meta.title || meta.name || "Unknown Title";
  var date = meta.release_date || meta.first_air_date || "";
  var year = date ? date.split("-")[0] : "N/A";
  var runtime = isTv
    ? (meta.episode_run_time && meta.episode_run_time[0] ? meta.episode_run_time[0] + " min" : "45 min")
    : (meta.runtime ? meta.runtime + " min" : "N/A");
  var header = isTv
    ? "🎬 " + name + " - S" + String(season).padStart(2, "0") + "E" + String(episode).padStart(2, "0") + " (" + year + ")"
    : "🎬 " + name + " - " + year;
  var icon = quality === "4K" ? "🌟" : "💎";
  return {
    name: "⚫ FibWatch | " + quality + " | " + audio,
    title: header + "\n" + icon + " " + quality + " | 🌍 " + lang + "\n🎞️ " + fmt + " | ⏱️ " + runtime + " | 📌 WEB-DL",
    url: item.url,
    quality: quality,
    behaviorHints: { notWebReady: false },
    headers: PLAYBACK_HEADERS
  };
}

function episodeMatches(display, season, episode) {
  var m = String(display || "").match(/S(\d{1,2})\s*E(\d{1,3})(?:\s*-\s*E?(\d{1,3}))?/i);
  if (!m) return false;
  var s = parseInt(m[1], 10), a = parseInt(m[2], 10), b = m[3] ? parseInt(m[3], 10) : a;
  if (/english/i.test(display)) return false;
  return s === season && episode >= a && episode <= b;
}

function getStreams(tmdbId, mediaType, season, episode) {
  var isTv = mediaType === "tv";
  season = season != null ? parseInt(season, 10) : null;
  episode = episode != null ? parseInt(episode, 10) : null;
  var tmdbUrl = "https://api.themoviedb.org/3/" + (isTv ? "tv" : "movie") + "/" + tmdbId + "?api_key=" + TMDB_API_KEY;

  return withTimeout(fetch(tmdbUrl)).then(function (r) { return r.json(); }).then(function (meta) {
    var title = meta.title || meta.name;
    if (!title) return [];
    var year = parseInt((meta.release_date || meta.first_air_date || "").split("-")[0], 10) || null;

    return searchSite(title).then(function (results) {
      var matches = results.filter(function (r) { return matchesTitle(r.title, title, year, isTv); });
      if (!matches.length) {
        console.log("[FibWatch] no title match among " + results.length + " results for " + title);
        return [];
      }

      var pagesP;
      if (!isTv) {
        // Each search hit is one quality of the same release; the resolution switcher of
        // the best hit enumerates the rest, so one page is enough.
        // Different releases (e.g. Hindi vs Bengali dub) are separate groups; take up to 3.
        var exactYear = matches.filter(function (r) { var m = r.title.match(/\((\d{4})\)/); return !year || (m && parseInt(m[1], 10) === year); });
        var releases = {};
        (exactYear.length ? exactYear : matches).forEach(function (r) {
          var key = normalize(r.title.replace(/\b(2160|1080|720|480|360)p\b/ig, ""));
          if (!releases[key]) releases[key] = r.url;
        });
        var firsts = Object.keys(releases).slice(0, 3).map(function (k) { return releases[k]; });
        pagesP = Promise.all(firsts.map(function (u) {
          return getText(u).then(function (html) { return collectVariants(u, html); });
        })).then(function (groups) { return [].concat.apply([], groups); });
      } else {
        var seed = matches[0].url;
        pagesP = getText(seed).then(function (html) {
          var vid = getVideoId(html);
          if (!vid) return [];
          return getJson(BASE_URL + "/ajax/episodes.php?video_id=" + vid, seed).then(function (j) {
            var eps = (j && j.episodes) || [];
            var hit = eps.find(function (e) { return episodeMatches(e.display, season, episode); });
            if (!hit) {
              console.log("[FibWatch] S" + season + "E" + episode + " not in episode list (" + eps.length + " entries)");
              return [];
            }
            var epUrl = absUrl(hit.url);
            return getText(epUrl).then(function (h) { return collectVariants(epUrl, h); });
          });
        });
      }

      return pagesP.then(function (items) {
        var seen = {};
        var streams = [];
        items.forEach(function (it) {
          if (!it || seen[it.url]) return;
          seen[it.url] = true;
          streams.push(buildStream(it, meta, isTv, season, episode));
        });
        streams.sort(function (a, b) { return (QUALITY_RANK[b.quality] || 0) - (QUALITY_RANK[a.quality] || 0); });
        return streams;
      });
    });
  }).catch(function (e) {
    console.error("[FibWatch]", e && e.message);
    return [];
  });
}

if (typeof module !== "undefined" && module.exports) {
  module.exports = { getStreams: getStreams };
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
