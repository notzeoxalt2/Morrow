// VidRift 1.0.0 (2026-12) — https://embed.vidrift.net (docs: https://vidrift.net/docs).
// The embed page only answers requests that look like an iframe load (Sec-Fetch-Dest: iframe);
// a vidrift.net Referer or none of those headers gets 403. The page bakes in `embedMeta`:
//  - Orion: multi-language dubs (Original/Hindi/Tamil/Telugu/French/Russian/Spanish/...),
//    HLS (HEVC) on embed.vidrift.net + MP4 on o1.saltmeadow.link; need Referer + Sec-Fetch-Dest.
//  - Evion (TV) / Vexon (movies) / BigBang / Selfhost: direct multi-audio HLS (English default) baked into the page.
// Streams carry ISO 639-1 `language` (Orion "Original" = TMDB original_language); English first.
//  - subtitleTracks: /api/subtitles/... WebVTT in many languages.
// Vela/Titan/Atlas/Lyra come from /api/source, which Cloudflare currently blocks for
// non-browser clients (WAF "Attention Required"); they're requested best-effort only.
var VR_ORIGIN = 'https://embed.vidrift.net';
var VR_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
var VR_STREAM_HEADERS = { Referer: VR_ORIGIN + '/', 'Sec-Fetch-Dest': 'empty', 'User-Agent': VR_UA };

var VR_LANGS = {
    'original': 'und', 'english': 'en', 'hindi': 'hi', 'tamil': 'ta', 'telugu': 'te', 'malayalam': 'ml',
    'kannada': 'kn', 'bengali': 'bn', 'bangla': 'bn', 'marathi': 'mr', 'punjabi': 'pa', 'gujarati': 'gu', 'urdu': 'ur', 'french': 'fr', 'russian': 'ru', 'spanish': 'es',
    'latin american spanish': 'es', 'portuguese': 'pt', 'brazilian portuguese': 'pt', 'ukrainian': 'uk',
    'german': 'de', 'italian': 'it', 'japanese': 'ja', 'korean': 'ko', 'arabic': 'ar', 'turkish': 'tr',
    'polish': 'pl', 'indonesian': 'id', 'thai': 'th', 'vietnamese': 'vi', 'chinese': 'zh', 'mandarin': 'zh', 'cantonese': 'zh', 'dutch': 'nl', 'filipino': 'tl', 'tagalog': 'tl', 'persian': 'fa', 'swedish': 'sv', 'greek': 'el', 'hebrew': 'he', 'czech': 'cs', 'hungarian': 'hu', 'romanian': 'ro', 'malay': 'ms'
};

function vrFetch(url, headers, timeoutMs) {
    var ms = timeoutMs || 10000, timer;
    return Promise.race([
        fetch(url, { headers: Object.assign({ 'User-Agent': VR_UA }, headers || {}), timeoutMs: ms }),
        new Promise(function (_, reject) { timer = setTimeout(function () { reject(new Error('timeout')); }, ms + 500); })
    ]).then(function (r) { clearTimeout(timer); return r; }, function (e) { clearTimeout(timer); throw e; });
}

// Balanced-brace JSON literal after `var <name> =`.
function vrJsonVar(html, name) {
    var i = html.indexOf('var ' + name + ' =');
    if (i < 0) i = html.indexOf('var ' + name + '=');
    if (i < 0) return null;
    var start = html.slice(i).search(/[\[{]/);
    if (start < 0) return null;
    start += i;
    var open = html[start], close = open === '{' ? '}' : ']', depth = 0, inStr = false, esc = false;
    for (var j = start; j < html.length; j++) {
        var ch = html[j];
        if (inStr) { if (esc) esc = false; else if (ch === '\\') esc = true; else if (ch === '"') inStr = false; continue; }
        if (ch === '"') inStr = true;
        else if (ch === open) depth++;
        else if (ch === close && --depth === 0) {
            try { return JSON.parse(html.slice(start, j + 1)); } catch (_) { return null; }
        }
    }
    return null;
}

function vrAbs(u) {
    if (!u) return '';
    if (/^https?:\/\//.test(u)) return u;
    if (u.indexOf('//') === 0) return 'https:' + u;
    return VR_ORIGIN + (u.charAt(0) === '/' ? '' : '/') + u;
}

function vrLang(label) {
    var key = String(label || '').toLowerCase().replace(/\s+\d+$/, '').trim();
    return VR_LANGS[key] || 'und';
}

async function vrAlive(url, type) {
    try {
        if (type === 'm3u8') {
            var r = await vrFetch(url, VR_STREAM_HEADERS, 7000);
            return r.ok && (await r.text()).replace(/^﻿/, '').trimStart().indexOf('#EXTM3U') === 0;
        }
        var r2 = await vrFetch(url, Object.assign({ Range: 'bytes=0-1' }, VR_STREAM_HEADERS), 7000);
        return r2.status === 200 || r2.status === 206;
    } catch (_) { return false; }
}

async function getStreams(tmdbId, mediaType, season, episode) {
    var type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    var id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(id)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && !(season >= 1 && episode >= 1)) return [];
    try {
        var route = type === 'movie' ? 'movie/' + id : 'tv/' + id + '/' + season + '/' + episode;
        var pageUrl = VR_ORIGIN + '/embed/' + route;
        // TMDB original_language labels Orion's "Original" track (run in parallel with the page).
        var tmdbKey = (typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || '439c478a771f35c05022f9feabcca01c';
        var origLangP = vrFetch('https://api.themoviedb.org/3/' + type + '/' + id + '?api_key=' + encodeURIComponent(tmdbKey), { Accept: 'application/json' }, 8000)
            .then(function (r) { return r.ok ? r.json() : {}; }).then(function (j) { return (j && j.original_language) || 'und'; }, function () { return 'und'; });
        var page = await vrFetch(pageUrl, { 'Sec-Fetch-Dest': 'iframe', 'Sec-Fetch-Mode': 'navigate', Accept: 'text/html' });
        if (!page.ok) return [];
        var html = await page.text();
        var meta = vrJsonVar(html, 'embedMeta');
        if (!meta || String(meta.tmdbId) !== id || meta.type !== type) return [];
        if (type === 'tv' && (Number(meta.season) !== season || Number(meta.episode) !== episode)) return [];
        // The page <title> is just "Player"; the pause-screen logo carries the show/movie name.
        var title = ((html.match(/class="pause-logo"[^>]*\balt="([^"]+)"/) || [])[1] || '').trim();
        var label = type === 'tv' ? 'S' + season + 'E' + episode : String(meta.year || '');

        var subtitles = (vrJsonVar(html, 'subtitleTracks') || []).map(function (t) {
            return { url: vrAbs(t.url), name: t.label || t.code, language: t.lang || vrLang(t.label), headers: { Referer: VR_ORIGIN + '/', 'User-Agent': VR_UA } };
        }).filter(function (t) { return /^https?:/.test(t.url); });

        var origLang = await origLangP;
        var candidates = [];
        (Array.isArray(meta.orionStreams) ? meta.orionStreams : []).forEach(function (s) {
            var url = vrAbs(s.url || s.proxyUrl);
            if (!url) return;
            var dub = String(s.name || '').split(' · ')[1] || 'Original';
            var t = s.type === 'mp4' ? 'mp4' : 'm3u8';
            var h = Array.isArray(s.rungs) && s.rungs[0] ? s.rungs[0].height : 0;
            candidates.push({ server: 'Orion', detail: dub + (t === 'm3u8' ? ' (HEVC)' : ''), url: url, type: t, language: /^original$/i.test(dub) ? origLang : vrLang(dub), quality: h ? h + 'p' : 'Auto' });
        });
        [['Evion', meta.evionUrl], ['Vexon', meta.vexonUrl], ['BigBang', meta.bigbangUrl], ['Selfhost', meta.selfhostUrl]].forEach(function (p) {
            if (!p[1]) return;
            var url = vrAbs(p[1]);
            var t = p[0] === 'Selfhost' && meta.selfhostKind === 'mp4' ? 'mp4' : (/\.m3u8/.test(url) || p[0] !== 'Selfhost' ? 'm3u8' : 'mp4');
            candidates.push({ server: p[0], detail: 'Multi-audio', url: url, type: t, language: 'en', quality: 'Auto' });
        });

        // Best-effort: servers that are only reachable through /api/source.
        var token = meta.playbackToken;
        if (token) {
            var extra = await Promise.all(['vela', 'titan', 'atlas', 'lyra'].map(async function (p) {
                try {
                    var r = await vrFetch(VR_ORIGIN + '/api/source/' + route + '?token=' + encodeURIComponent(token) + '&provider=' + p + '&parent=&nofallback=1',
                        { Referer: pageUrl, 'Sec-Fetch-Dest': 'empty', 'Sec-Fetch-Mode': 'cors', 'Sec-Fetch-Site': 'same-origin' }, 6000);
                    if (!r.ok) return [];
                    var j = await r.json();
                    (Array.isArray(j.subtitles) ? j.subtitles : []).forEach(function (t) {
                        var u = vrAbs(t.url || t.file);
                        if (/^https?:/.test(u)) subtitles.push({ url: u, name: t.label || t.lang || 'Subtitle', language: t.lang || vrLang(t.label) });
                    });
                    return (Array.isArray(j.streams) ? j.streams : []).map(function (s, i) {
                        var u = vrAbs(s.url || s.proxyUrl);
                        return { server: p.charAt(0).toUpperCase() + p.slice(1), detail: s.name || String(i + 1), url: u, type: s.type === 'mp4' ? 'mp4' : 'm3u8', language: 'und', quality: 'Auto' };
                    });
                } catch (_) { return []; }
            }));
            extra.forEach(function (l) { candidates = candidates.concat(l); });
        }

        var checked = await Promise.all(candidates.map(async function (c) { return (await vrAlive(c.url, c.type)) ? c : null; }));
        // English (and original-English) first, then Hindi, then everything else.
        var rank = function (c) { return c.language === 'en' ? 0 : c.language === 'hi' ? 1 : 2; };
        var live = checked.filter(Boolean).sort(function (a, b) { return rank(a) - rank(b); });
        return live.map(function (c) {
            var langTag = '[' + c.language.toUpperCase() + ']';
            return {
                name: 'VidRift · ' + c.server + ' · ' + c.detail + ' ' + langTag,
                title: [title, label].filter(Boolean).join(' · ') + ' · ' + c.detail + ' ' + langTag,
                url: c.url,
                type: c.type,
                quality: c.quality,
                language: c.language,
                provider: 'VidRift',
                headers: VR_STREAM_HEADERS,
                subtitles: subtitles
            };
        });
    } catch (_) { return []; }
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
