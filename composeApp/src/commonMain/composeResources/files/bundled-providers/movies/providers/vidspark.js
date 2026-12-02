// VidSpark 1.0.0 (2026-12) — vidspark.to's "Vidora" stream API.
// GET /api/vidora/v1/movie/{tmdb} or /tv/{tmdb}/{s}/{e} with the player's public key header;
// answers with HLS masters. The API echoes the title/season/episode, which we check.
// Coverage is partial (it answers "not yet encoded" for many titles).
// Endpoint reference: VyseTV (gitlab.com/ayman707-ux/vysetv), GPL-3.0. Written from scratch;
// only the endpoint and request shape were taken from it.
var VSPARK_BASE = 'https://vidspark.to';
var VSPARK_PLAYER_KEY = '3a67e8866ae1d2bb9e81fe7f73315a56eb3bdf5e3e755c7554c8be6910aa6b13';
var VSPARK_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36';
var VSPARK_ORIGIN_CDN = 'https://paretocdn.site';
var VSPARK_PLAY_HEADERS = { 'User-Agent': VSPARK_UA, Referer: VSPARK_BASE + '/', Origin: VSPARK_BASE };

// Best RESOLUTION height in a master playlist (0 when it is not a master or cannot be read).
async function vsparkBestHeight(url) {
    try {
        var response = await fetch(url, { headers: VSPARK_PLAY_HEADERS, timeoutMs: 6000 });
        if (!response.ok) return -1;
        var text = await response.text();
        if (text.indexOf('#EXTM3U') === -1) return -1;
        var best = 0;
        // Scope films are 1920x800 etc.: grade by width so they are labelled 1080p, not 720p.
        text.replace(/RESOLUTION=(\d+)x(\d+)/gi, function (_, w, h) {
            w = Number(w); h = Number(h);
            best = Math.max(best, w >= 3800 ? 2160 : w >= 1900 ? 1080 : w >= 1260 ? 720 : h);
            return _;
        });
        return best;
    } catch (_) { return -1; }
}

function vsparkQuality(height) {
    if (height >= 2000) return '2160p';
    if (height >= 1000) return '1080p';
    if (height >= 700) return '720p';
    if (height > 0) return height + 'p';
    return 'Auto';
}

async function getStreams(tmdbId, mediaType, season, episode) {
    var id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!/^\d+$/.test(id)) return [];
    var isTv = mediaType === 'tv' || mediaType === 'series';
    if (!isTv && mediaType !== 'movie') return [];
    season = Number(season); episode = Number(episode);
    if (isTv && (!(season >= 1) || !(episode >= 1))) return [];

    var path = isTv ? '/tv/' + id + '/' + season + '/' + episode : '/movie/' + id;
    var data;
    try {
        var response = await fetch(VSPARK_BASE + '/api/vidora/v1' + path, {
            headers: {
                'User-Agent': VSPARK_UA,
                Accept: 'application/json, text/plain, */*',
                'Accept-Language': 'en-US,en;q=0.9',
                Referer: VSPARK_BASE + path,
                Origin: VSPARK_BASE,
                'x-player-key': VSPARK_PLAYER_KEY
            },
            timeoutMs: 15000
        });
        if (!response.ok) return [];
        data = await response.json();
    } catch (_) { return []; }
    if (!data || data.result !== true || !Array.isArray(data.sources)) return [];
    if (String(data.tmdb_id || id) !== id) return [];
    if (isTv && (Number(data.season) !== season || Number(data.episode) !== episode)) return [];

    var label = String(data.title || '') + (isTv ? ' · S' + season + ' E' + episode : (data.year ? ' (' + data.year + ')' : ''));
    var seen = {};
    var candidates = data.sources.filter(function (s) {
        if (!s || typeof s.url !== 'string' || !/^https?:\/\//i.test(s.url) || seen[s.url]) return false;
        seen[s.url] = true;
        return true;
    });
    var results = await Promise.all(candidates.map(async function (s) {
        // Some answers point at a rotating workers.dev mirror that 403s non-browser clients;
        // the same /hls2/ path and token are served by the origin CDN, so prefer that.
        var urls = [s.url];
        var m = s.url.match(/^https:\/\/[^\/]+\.workers\.dev(\/hls2\/.*)$/i);
        if (m) urls.unshift(VSPARK_ORIGIN_CDN + m[1]);
        var url = null, height = -1;
        for (var i = 0; i < urls.length && height < 0; i++) {
            height = await vsparkBestHeight(urls[i]);
            if (height >= 0) url = urls[i];
        }
        if (!url) return null; // dead or not a playlist
        var source = String(s.source || 'Direct');
        var subtitles = (Array.isArray(s.tracks) ? s.tracks : []).map(function (t) {
            return { url: t.file || t.url, language: String(t.language || t.lang || t.label || 'und'), name: String(t.label || t.language || 'Subtitle') };
        }).filter(function (t) { return typeof t.url === 'string' && /^https?:\/\//i.test(t.url); });
        return {
            name: 'VidSpark · ' + source.charAt(0).toUpperCase() + source.slice(1),
            title: label,
            url: url,
            quality: vsparkQuality(height),
            type: 'hls',
            headers: VSPARK_PLAY_HEADERS,
            subtitles: subtitles,
            language: 'en',
            provider: 'VidSpark'
        };
    }));
    return results.filter(Boolean);
}

module.exports = { getStreams };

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
