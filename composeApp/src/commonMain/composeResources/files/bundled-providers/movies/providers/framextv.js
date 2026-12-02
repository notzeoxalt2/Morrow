// FrameXTV 1.0.0 (2026-12) — framextv.cc's public stream API (api.framextv.cc).
// One request per title returns its "Balloon" mirrors (direct HLS on s.fli.cx, up to 4K)
// plus OpenSubtitles tracks. Movies and TV by TMDB id; no tokens or crypto.
// Endpoint reference: VyseTV (gitlab.com/ayman707-ux/vysetv), GPL-3.0. Written from scratch;
// only the endpoint and request shape were taken from it.
var FRAMEX_SITE = 'https://framextv.cc';
var FRAMEX_API = 'https://api.framextv.cc/api/stream';
var FRAMEX_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36';
var FRAMEX_PLAY_HEADERS = { 'User-Agent': FRAMEX_UA, Referer: FRAMEX_SITE + '/', Origin: FRAMEX_SITE };
var FRAMEX_QUALITY_RANK = { '4K': 2160, '2160p': 2160, '1440p': 1440, '1080p': 1080, '720p': 720, '480p': 480, '360p': 360 };

function framexRank(quality) {
    var q = String(quality || '');
    if (FRAMEX_QUALITY_RANK[q]) return FRAMEX_QUALITY_RANK[q];
    var m = q.match(/(\d{3,4})/);
    return m ? Number(m[1]) : 0;
}

function framexQualityLabel(quality) {
    var q = String(quality || '').trim();
    if (/^(4k|2160p?)$/i.test(q)) return '2160p';
    if (/^\d{3,4}$/.test(q)) return q + 'p';
    return q || 'Auto';
}

// Relays (workers.dev, the site's own /api/proxy) carry the same mirror again; keep them
// only when no direct link came back.
function framexIsRelay(source) {
    var url = String(source.url || '');
    var server = String(source.server || '');
    return /workers\.dev|\/api\/proxy/i.test(url) || /\b(worker|relay|vps)\b/i.test(server);
}

function framexHeightLabel(height) {
    if (height >= 1600) return '2160p';
    if (height >= 1000) return '1080p';
    if (height >= 700) return '720p';
    return height + 'p';
}

// Top RESOLUTION height of a playlist; 0 = valid media playlist without a master, -1 = dead.
async function framexPlaylistHeight(url) {
    try {
        // Healthy mirrors answer in well under a second; dead ones 503 or hang.
        var response = await fetch(url, { headers: FRAMEX_PLAY_HEADERS, timeoutMs: 4000 });
        if (!response.ok) return -1;
        var text = await response.text();
        if (text.replace(/^\uFEFF/, '').trimStart().indexOf('#EXTM3U') !== 0) return -1;
        var best = 0;
        var re = /RESOLUTION=(\d+)x(\d+)/gi, m;
        // Grade by width so scope films (1920x800) read as 1080p.
        while ((m = re.exec(text))) {
            var w = Number(m[1]);
            best = Math.max(best, w >= 3800 ? 2160 : w >= 1900 ? 1080 : w >= 1260 ? 720 : Number(m[2]));
        }
        return best;
    } catch (_) { return -1; }
}

function framexSubtitles(list) {
    if (!Array.isArray(list)) return [];
    var seen = {};
    var out = [];
    list.forEach(function (track) {
        var url = track && track.url;
        if (typeof url !== 'string' || !/^https?:\/\//i.test(url) || seen[url]) return;
        seen[url] = true;
        out.push({
            url: url,
            language: String(track.lang || track.language || 'und'),
            name: String(track.label || track.lang || 'Subtitle').replace(/^Subtitles\s*•\s*/i, ''),
            format: track.format || 'vtt'
        });
    });
    // English first, then the rest in the API's order.
    out.sort(function (a, b) { return (b.language === 'en') - (a.language === 'en'); });
    return out.slice(0, 40);
}

async function framexFetchJson(url, timeoutMs) {
    var response = await fetch(url, {
        headers: { 'User-Agent': FRAMEX_UA, Accept: 'application/json, text/plain, */*', 'Accept-Language': 'en-US,en;q=0.9', Referer: FRAMEX_SITE + '/', Origin: FRAMEX_SITE },
        timeoutMs: timeoutMs
    });
    if (!response.ok) throw new Error('FrameX HTTP ' + response.status);
    return response.json();
}

async function getStreams(tmdbId, mediaType, season, episode) {
    var id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!/^\d+$/.test(id)) return [];
    var isTv = mediaType === 'tv' || mediaType === 'series';
    if (!isTv && mediaType !== 'movie') return [];
    season = Number(season); episode = Number(episode);
    if (isTv && (!(season >= 1) || !(episode >= 1))) return [];

    var query = isTv
        ? 'type=tv&id=' + id + '&season=' + season + '&episode=' + episode
        : 'type=movie&id=' + id;
    var data;
    try {
        data = await framexFetchJson(FRAMEX_API + '?' + query + '&codecs=hevc', 15000);
    } catch (_) { return []; }
    if (!data || data.success !== true || !Array.isArray(data.sources)) return [];

    var seen = {};
    var sources = data.sources.filter(function (s) {
        if (!s || typeof s.url !== 'string' || !/^https?:\/\//i.test(s.url) || seen[s.url]) return false;
        seen[s.url] = true;
        return true;
    });
    // Many named mirrors answer 503 when their upstream is down, so check every playlist
    // (in parallel) and keep the ones that answer; read the real top resolution while at it.
    var checked = await Promise.all(sources.map(async function (s) {
        var height = await framexPlaylistHeight(s.url);
        return height < 0 ? null : { source: s, height: height };
    }));
    checked = checked.filter(Boolean);
    var direct = checked.filter(function (c) { return !framexIsRelay(c.source); });
    var relays = checked.filter(function (c) { return framexIsRelay(c.source); });
    // Direct links first; one relay as a backup route (all of them carry the same file).
    var chosen = direct.concat(relays.slice(0, direct.length ? 1 : 3));
    var subtitles = framexSubtitles(data.subtitles);
    var label = isTv ? ' · S' + season + ' E' + episode : '';
    var out = [];
    chosen.forEach(function (c) {
        var s = c.source;
        var quality = c.height > 0 ? framexHeightLabel(c.height) : framexQualityLabel(s.quality);
        var server = String(s.server || data.provider || 'Direct');
        if (framexIsRelay(s) && !/\b(worker|relay|vps)\b/i.test(server)) server += ' · Relay';
        var isHls = s.type === 'hls' || /\.m3u8(\?|$)/i.test(s.url);
        out.push({
            name: 'FrameXTV · ' + server + (quality === '2160p' ? ' · 4K' : ''),
            title: quality + label + (data.imdbId ? ' · ' + data.imdbId : ''),
            url: s.url,
            quality: quality,
            type: isHls ? 'hls' : 'mp4',
            headers: FRAMEX_PLAY_HEADERS,
            subtitles: subtitles,
            language: 'en',
            provider: 'FrameXTV'
        });
    });
    out.sort(function (a, b) { return framexRank(b.quality) - framexRank(a.quality); });
    return out;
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
