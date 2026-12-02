'use strict';

// OnlyKDrama (onlykdrama.shop; onlykdrama.top redirects there)
// 2026-12 rewrite. What broke:
//  - TMDB lookup scraped www.themoviedb.org HTML, which now answers 403 -> use the TMDB API.
//  - Every HTML page on onlykdrama.shop (search, posts) is behind a Cloudflare challenge for
//    browser-like UAs. The WordPress REST API (/wp-json/wp/v2/...) is not, so search and post
//    content are read from there with a plain UA.
//  - FilePress moved from new5.filepress.wiki (TLS dead) to new4.filepress.lat; the host is
//    taken from the link itself. Only the "indexDownlaod" method still exists.
//  - The dooplay "Fast Stream" player ajax now returns an empty embed_url, so movies also use
//    the FilePress links from the post body.

var PROVIDER_NAME = "OnlyKDrama";
var SITE_URL = "https://onlykdrama.shop";
var TMDB_API_KEY = (typeof globalThis !== "undefined" && typeof globalThis.TMDB_API_KEY === "string" && globalThis.TMDB_API_KEY.trim())
  || "439c478a771f35c05022f9feabcca01c";
var REQUEST_TIMEOUT_MS = 10000;
var MAX_POSTS = 4;
var MAX_FILES = 4;
// Browser UAs get the Cloudflare challenge; the REST API and FilePress accept a plain one.
var PLAIN_HEADERS = { "User-Agent": "Mozilla/5.0", Accept: "application/json, text/plain, */*" };

function withTimeout(promise, ms) {
  return new Promise(function (resolve, reject) {
    var t = setTimeout(function () { reject(new Error("timeout")); }, ms || REQUEST_TIMEOUT_MS);
    promise.then(function (v) { clearTimeout(t); resolve(v); }, function (e) { clearTimeout(t); reject(e); });
  });
}

function fetchJson(url, options) {
  var opts = options || {};
  opts.headers = Object.assign({}, PLAIN_HEADERS, opts.headers || {});
  return withTimeout(fetch(url, opts)).then(function (res) {
    if (!res.ok) throw new Error("HTTP " + res.status + " for " + url);
    return res.json();
  });
}

function decodeHtml(s) {
  if (!s) return "";
  return String(s)
    .replace(/&#(\d+);/g, function (m, n) { return String.fromCharCode(parseInt(n, 10)); })
    .replace(/&amp;/g, "&").replace(/&quot;/g, "\"").replace(/&#39;/g, "'").replace(/&apos;/g, "'")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">");
}

function stripTags(s) {
  return decodeHtml(String(s || "").replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim());
}

function normalizeText(s) {
  return decodeHtml(s || "").toLowerCase().replace(/[’'`]/g, "").replace(/[^a-z0-9]+/g, " ").trim();
}

function extractQuality(s) {
  var m = String(s || "").match(/\b(2160p|1440p|1080p|720p|540p|480p|360p)\b/i);
  return m ? m[1].toLowerCase() : "HD";
}

function extractSize(s) {
  var m = String(s || "").match(/\[\s*([\d.]+\s*(?:GB|MB))\s*\]/i);
  return m ? m[1] : null;
}

function getTmdbInfo(tmdbId, type) {
  var url = "https://api.themoviedb.org/3/" + type + "/" + encodeURIComponent(String(tmdbId)) + "?api_key=" + TMDB_API_KEY;
  return fetchJson(url).then(function (d) {
    var date = d.release_date || d.first_air_date || "";
    return {
      title: d.title || d.name || "",
      originalTitle: d.original_title || d.original_name || "",
      year: date.slice(0, 4)
    };
  });
}

function searchPosts(query) {
  return fetchJson(SITE_URL + "/wp-json/wp/v2/search?per_page=20&search=" + encodeURIComponent(query))
    .then(function (rows) { return Array.isArray(rows) ? rows : []; })
    .catch(function () { return []; });
}

// Post titles look like "Parasite (2019) Korean Movie", "Lovely Runner Season 1 Complete ...",
// "Queen of Tears (2024) S01 720p ...".
function postMatches(row, info, type, season) {
  var subtype = row.subtype;
  if (type === "movie" && subtype !== "movies") return false;
  if (type === "tv" && subtype !== "episodes") return false;
  var title = decodeHtml(row.title || "");
  var norm = normalizeText(title);
  var wanted = [info.title, info.originalTitle].map(normalizeText).filter(Boolean);
  var ok = wanted.some(function (w) { return norm === w || norm.indexOf(w + " ") === 0; });
  if (!ok) return false;
  var ym = title.match(/\((\d{4})\)/);
  if (ym && info.year && Math.abs(parseInt(ym[1], 10) - parseInt(info.year, 10)) > 1) return false;
  if (type === "tv") {
    var sm = title.match(/season\s*(\d+)/i) || title.match(/\bS(\d{1,2})(?!\d)/i);
    if (sm && parseInt(sm[1], 10) !== season) return false;
    if (/soundtrack|\bOST\b/i.test(title)) return false;
  }
  return true;
}

function extractFilePressAnchors(html) {
  var re = /<a[^>]+href=["'](https?:\/\/([a-z0-9.-]*filepress[a-z0-9.-]*)\/file\/([A-Za-z0-9]+))["'][^>]*>([\s\S]*?)<\/a>/gi;
  var out = [];
  var seen = {};
  var m;
  while ((m = re.exec(html))) {
    if (seen[m[3]]) continue;
    seen[m[3]] = true;
    out.push({ origin: "https://" + m[2], fileId: m[3], text: stripTags(m[4]) });
  }
  return out;
}

function episodeMatches(text, season, episode) {
  var re = new RegExp("(?:^|[^A-Z0-9])S0*" + season + "\\s*E0*" + episode + "(?:[^0-9]|$)", "i");
  return re.test(text);
}

function filePressHeaders(origin, fileId) {
  return {
    Accept: "application/json, text/plain, */*",
    "Content-Type": "application/json",
    Origin: origin,
    Referer: origin + "/file/" + fileId
  };
}

function resolveFilePress(anchor) {
  var headers = filePressHeaders(anchor.origin, anchor.fileId);
  var api = anchor.origin + "/api/file/";
  return fetchJson(api + "downlaod/", {
    method: "POST",
    headers: headers,
    body: JSON.stringify({ id: anchor.fileId, method: "indexDownlaod", captchaValue: "" })
  }).then(function (r1) {
    if (!r1 || !r1.status || !r1.data) return "";
    return fetchJson(api + "downlaod2/", {
      method: "POST",
      headers: headers,
      body: JSON.stringify({ id: r1.data, method: "indexDownlaod", captchaValue: "" })
    }).then(function (r2) {
      var list = r2 && r2.status ? r2.data : null;
      return Array.isArray(list) && typeof list[0] === "string" ? list[0] : "";
    });
  }).catch(function () { return ""; });
}

function getPostContent(row) {
  var href = row._links && row._links.self && row._links.self[0] && row._links.self[0].href;
  if (!href) href = SITE_URL + "/wp-json/wp/v2/" + row.subtype + "/" + row.id;
  return fetchJson(href).then(function (p) {
    return (p && p.content && p.content.rendered) || "";
  }).catch(function () { return ""; });
}

function getStreams(tmdbId, mediaType, season, episode) {
  var type = mediaType === "movie" ? "movie" : "tv";
  var s = Number(season) || 1;
  var e = Number(episode) || 1;

  return getTmdbInfo(tmdbId, type).then(function (info) {
    if (!info.title) return [];
    return searchPosts(info.title).then(function (rows) {
      var posts = rows.filter(function (r) { return postMatches(r, info, type, s); }).slice(0, MAX_POSTS);
      if (!posts.length) {
        console.log("[" + PROVIDER_NAME + "] no matching posts for " + info.title);
        return [];
      }
      return Promise.all(posts.map(getPostContent)).then(function (contents) {
        var anchors = [];
        var seen = {};
        contents.forEach(function (html) {
          extractFilePressAnchors(html).forEach(function (a) {
            if (seen[a.fileId]) return;
            if (type === "tv" && !episodeMatches(a.text, s, e)) return;
            seen[a.fileId] = true;
            anchors.push(a);
          });
        });
        anchors = anchors.slice(0, MAX_FILES);
        return Promise.all(anchors.map(function (a) {
          return resolveFilePress(a).then(function (url) {
            if (!url) return null;
            var quality = extractQuality(a.text);
            var size = extractSize(a.text);
            var label = info.title + (type === "tv"
              ? " S" + String(s).padStart(2, "0") + "E" + String(e).padStart(2, "0")
              : (info.year ? " (" + info.year + ")" : ""));
            return {
              name: PROVIDER_NAME + " | " + quality,
              title: label + "\n" + a.text.replace(/\s*\[[\d.]+\s*(?:GB|MB)\]\s*$/i, "") + (size ? "\n💾 " + size : ""),
              url: url,
              quality: quality,
              size: size || undefined,
              headers: { "User-Agent": "Mozilla/5.0" }
            };
          });
        }));
      }).then(function (list) { return list.filter(Boolean); });
    });
  }).catch(function (err) {
    console.log("[" + PROVIDER_NAME + "] " + (err && err.message));
    return [];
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
