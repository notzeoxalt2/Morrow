// LookMovie 1.0.0 (2026-12) — LookMovie's catalogue API at lmscript.xyz.
// Movies: search by title with expand=streams, pick the row whose tmdb_prefix is the TMDB id.
// Subtitles: OpenSubtitles via the Stremio OpenSubtitles v3 addon, by IMDb id (fetched in parallel).
// TV: search shows with expand=episodes, pick the row whose tmdb_id matches, then fetch the
// exact season/episode's streams (480p/720p/1080p HLS, no special headers).
// Endpoint reference: VyseTV (gitlab.com/ayman707-ux/vysetv), GPL-3.0. Written from scratch;
// only the endpoint and request shape were taken from it (the TV route is our own).
var LM_API = 'https://lmscript.xyz/v1';
var LM_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36';
var LM_HEADERS = { 'User-Agent': LM_UA, Accept: 'application/json' };
var LM_PLAY_HEADERS = { 'User-Agent': LM_UA, Referer: 'https://lookmovie2.to/' };

async function lmJson(url, timeoutMs) {
    var response = await fetch(url, { headers: LM_HEADERS, timeoutMs: timeoutMs || 12000 });
    if (!response.ok) throw new Error('LookMovie HTTP ' + response.status);
    return response.json();
}

async function lmTmdb(type, id) {
    var key = (typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || '439c478a771f35c05022f9feabcca01c';
    var response = await fetch('https://api.themoviedb.org/3/' + type + '/' + id + '?append_to_response=external_ids&api_key=' + encodeURIComponent(key), { timeoutMs: 8000 });
    if (!response.ok) return null;
    return response.json();
}

function lmTitles(detail) {
    var titles = [];
    [detail && (detail.title || detail.name), detail && (detail.original_title || detail.original_name)].forEach(function (t) {
        if (typeof t === 'string' && t.trim() && titles.indexOf(t.trim()) === -1) titles.push(t.trim());
    });
    return titles;
}

async function lmSearch(kind, titles, expand, matches) {
    for (var i = 0; i < titles.length; i++) {
        var url = LM_API + '/' + kind + '?filters%5Bq%5D=' + encodeURIComponent(titles[i]) + '&expand=' + expand + '&per-page=20';
        var data;
        // The search endpoint is slow (2-8 s) and now and then answers with an error; retry once.
        try { data = await lmJson(url, 15000); } catch (_) {
            try { data = await lmJson(url, 15000); } catch (_) { continue; }
        }
        var items = data && Array.isArray(data.items) ? data.items : [];
        for (var j = 0; j < items.length; j++) if (matches(items[j])) return items[j];
    }
    return null;
}

// Stremio's OpenSubtitles v3 addon: plain JSON, UTF-8 converted files. English first.
async function lmSubtitles(imdbId, season, episode) {
    if (!/^tt\d+$/.test(String(imdbId || ''))) return [];
    var path = season ? 'series/' + imdbId + ':' + season + ':' + episode : 'movie/' + imdbId;
    try {
        var response = await fetch('https://opensubtitles-v3.strem.io/subtitles/' + path + '.json', { timeoutMs: 6000 });
        if (!response.ok) return [];
        var data = await response.json();
        var list = data && Array.isArray(data.subtitles) ? data.subtitles : [];
        var seen = {};
        var out = list.filter(function (t) {
            if (!t || typeof t.url !== 'string' || !/^https?:\/\//i.test(t.url) || seen[t.url]) return false;
            seen[t.url] = true;
            return true;
        }).map(function (t) {
            return { url: t.url, language: String(t.lang || 'und'), name: 'OpenSubtitles ' + String(t.lang || '') };
        });
        out.sort(function (a, b) { return (b.language === 'eng') - (a.language === 'eng'); });
        return out.slice(0, 30);
    } catch (_) { return []; }
}

function lmQualityRank(q) {
    var m = String(q).match(/(\d{3,4})/);
    return m ? Number(m[1]) : 0;
}

function lmStreams(streams, label, subtitles) {
    if (!streams || typeof streams !== 'object') return [];
    return Object.keys(streams)
        .filter(function (q) { return typeof streams[q] === 'string' && /^https?:\/\//i.test(streams[q]); })
        .sort(function (a, b) { return lmQualityRank(b) - lmQualityRank(a); })
        .map(function (q) {
            var url = streams[q];
            return {
                name: 'LookMovie · ' + q,
                title: label,
                url: url,
                quality: /^\d+$/.test(q) ? q + 'p' : q,
                type: /\.m3u8(\?|$)/i.test(url) ? 'hls' : 'mp4',
                headers: LM_PLAY_HEADERS,
                subtitles: subtitles || [],
                language: 'en',
                provider: 'LookMovie'
            };
        });
}

async function getStreams(tmdbId, mediaType, season, episode) {
    var id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!/^\d+$/.test(id)) return [];
    var isTv = mediaType === 'tv' || mediaType === 'series';
    if (!isTv && mediaType !== 'movie') return [];
    season = Number(season); episode = Number(episode);
    if (isTv && (!(season >= 1) || !(episode >= 1))) return [];
    try {
        var detail = await lmTmdb(isTv ? 'tv' : 'movie', id);
        var titles = lmTitles(detail);
        if (!titles.length) return [];
        var imdbId = detail.imdb_id || (detail.external_ids && detail.external_ids.imdb_id);
        var subtitlesPromise = lmSubtitles(imdbId, isTv ? season : 0, isTv ? episode : 0);
        if (!isTv) {
            var movie = await lmSearch('movies', titles, 'streams', function (item) {
                return String(item.tmdb_prefix) === id || String(item.tmdb_id) === id;
            });
            if (!movie) return [];
            return lmStreams(movie.streams, movie.title + (movie.year ? ' (' + movie.year + ')' : ''), await subtitlesPromise);
        }
        var show = await lmSearch('shows', titles, 'episodes', function (item) {
            return String(item.tmdb_id) === id || String(item.tmdb_prefix) === id;
        });
        if (!show || !Array.isArray(show.episodes)) return [];
        var ep = show.episodes.filter(function (e) { return Number(e.season) === season && Number(e.episode) === episode; })[0];
        if (!ep || !ep.id) return [];
        var row = await lmJson(LM_API + '/episodes?id=' + encodeURIComponent(ep.id) + '&expand=streams', 12000);
        if (!row || Number(row.id) !== Number(ep.id) || Number(row.season) !== season || Number(row.episode) !== episode) return [];
        var label = show.title + ' · S' + season + ' E' + episode + (row.title ? ' · ' + row.title : '');
        return lmStreams(row.streams, label, await subtitlesPromise);
    } catch (_) {
        return [];
    }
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
