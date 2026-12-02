// Q62 1.0.0 (2026-12) — q62flix.ws self-hosted catalogue: multi-audio HLS (often incl. Hindi) with subtitles.
// endpoint reference: https://github.com/Diegiwg/nuvio-repos (no license stated)
// Flow: TMDB title -> api.q62flix.ws/{movie|tvshow}?q= (rows carry tmdbId, matched exactly)
//   -> .../releases -> .../release?releaseId= gives a tokenised master.m3u8 path on proxy.7movie.ws.
const Q62_SITE = 'https://q62flix.ws';
const Q62_API = 'https://api.q62flix.ws';
const Q62_PROXY = 'https://proxy.7movie.ws';
const Q62_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const Q62_HEADERS = { 'User-Agent': Q62_UA, Referer: Q62_SITE + '/', Accept: 'application/json' };
const Q62_TMDB_KEY = '439c478a771f35c05022f9feabcca01c';

async function q62Fetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, options),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout')), timeoutMs || 9000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

async function q62Json(url, headers) {
    const res = await q62Fetch(url, { headers: headers || Q62_HEADERS });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    return res.json();
}

function q62Lang(code) {
    const c = String(code || '').toLowerCase().split('-')[0];
    const names = { en: 'English', hi: 'Hindi', es: 'Spanish', fr: 'French', de: 'German', it: 'Italian', ru: 'Russian', uk: 'Ukrainian', tr: 'Turkish', ja: 'Japanese', ko: 'Korean', pt: 'Portuguese', ta: 'Tamil', te: 'Telugu', zh: 'Chinese', ar: 'Arabic', pl: 'Polish' };
    return names[c] || c.toUpperCase();
}

function q62Quality(release, meta) {
    const heights = (release.video || []).map(v => Number(v.resolution) || 0);
    const max = heights.length ? Math.max.apply(null, heights) : 0;
    const res = String(meta && meta.resolution || '');
    if (max >= 2000 || /UHD|2160|4K/i.test(res)) return '2160p';
    if (max >= 1000 || /1080/.test(res)) return '1080p';
    if (max >= 700 || /720/.test(res)) return '720p';
    if (max >= 470) return '480p';
    return max ? max + 'p' : 'Auto';
}

async function q62Search(kind, titles, tmdbId) {
    for (const title of titles) {
        if (!title) continue;
        let url = Q62_API + '/' + kind + '?q=' + encodeURIComponent(title) + '&page=0&size=20';
        if (kind === 'tvshow') url += '&isAnime=false';
        try {
            const data = await q62Json(url);
            const hit = (data && data.content || []).find(row => Number(row.tmdbId) === Number(tmdbId));
            if (hit) return hit;
        } catch (_) {}
    }
    return null;
}

// Sum of #EXTINF in the first variant playlist, in minutes (0 when unknown).
async function q62Minutes(masterUrl, masterText, headers) {
    try {
        const line = masterText.split(String.fromCharCode(10)).map(l => l.trim()).find(l => l && !l.startsWith('#'));
        if (!line) return 0;
        const res = await q62Fetch(new URL(line.trim(), masterUrl).toString(), { headers }, 6000);
        if (!res.ok) return 0;
        let total = 0;
        (await res.text()).replace(/#EXTINF:([\d.]+)/g, (_, d) => { total += Number(d) || 0; return _; });
        return total / 60;
    } catch (_) { return 0; }
}

async function q62Releases(base, label, expectMinutes, minShare) {
    let list = [];
    try { list = await q62Json(base + '/releases'); } catch (_) { return []; }
    if (!Array.isArray(list)) return [];
    const out = await Promise.all(list.slice(0, 6).map(async meta => {
        try {
            const rel = await q62Json(base + '/release?releaseId=' + encodeURIComponent(meta.id));
            const path = String(rel && rel.m3u8Url || '');
            if (!path) return null;
            const url = /^https?:/i.test(path) ? path : Q62_PROXY + path;
            const headers = { 'User-Agent': Q62_UA, Referer: Q62_SITE + '/', Origin: Q62_SITE };
            // Check the tokenised master playlist before listing it.
            const head = await q62Fetch(url, { headers }, 6000);
            if (!head.ok) return null;
            const text = (await head.text()).trimStart();
            if (!text.startsWith('#EXTM3U')) return null;
            // Some releases are partial encodes: drop those clearly shorter than the title's runtime.
            const minutes = await q62Minutes(url, text, headers);
            if (expectMinutes > 0 && minutes > 0 && minutes < expectMinutes * minShare) return null;
            const audio = [];
            (rel.audios || []).forEach(a => { const n = q62Lang(a.language); if (audio.indexOf(n) < 0) audio.push(n); });
            const subtitles = (rel.subtitles || []).filter(s => s && s.url && String(s.type || '').toUpperCase() !== 'FORCED')
                .map(s => ({ url: /^https?:/i.test(s.url) ? s.url : Q62_PROXY + s.url, language: String(s.language || 'und').split('-')[0], name: s.label || s.name || q62Lang(s.language), headers }));
            const quality = q62Quality(rel, meta);
            const hasHindi = (rel.audios || []).some(a => /^hi/i.test(String(a.language || '')));
            return {
                name: 'Q62 · ' + (meta.ripType || 'Release') + (hasHindi ? ' · Hindi' : ''),
                title: label + ' · ' + quality + (quality === '2160p' ? ' 4K' : '') + (audio.length ? ' · Audio: ' + audio.join(', ') : ''),
                url, quality, type: 'm3u8', headers,
                language: hasHindi ? 'hi' : (audio[0] === 'English' ? 'en' : 'und'),
                provider: 'Q62', subtitles
            };
        } catch (_) { return null; }
    }));
    return out.filter(Boolean);
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(id)) return [];
    const s = Number(season), e = Number(episode);
    if (type === 'tv' && (!(s > 0) || !(e > 0))) return [];
    const key = (typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || Q62_TMDB_KEY;
    try {
        const info = await q62Json('https://api.themoviedb.org/3/' + type + '/' + id + '?api_key=' + key, { Accept: 'application/json' });
        const name = info.title || info.name;
        if (!name) return [];
        const original = info.original_title || info.original_name;
        const titles = [name, original !== name ? original : null, name.replace(/[:\-–].*$/, '').trim() !== name ? name.replace(/[:\-–].*$/, '').trim() : null];
        const row = await q62Search(type === 'movie' ? 'movie' : 'tvshow', titles, id);
        if (!row || !row.id) return [];
        if (type === 'movie') {
            const year = String(info.release_date || '').slice(0, 4);
            return q62Releases(Q62_API + '/movie/' + encodeURIComponent(row.id), name + (year ? ' (' + year + ')' : ''), Number(info.runtime) || 0, 0.9);
        }
        const seasons = await q62Json(Q62_API + '/tvshow/' + encodeURIComponent(row.id) + '/season');
        const sRow = (Array.isArray(seasons) ? seasons : []).find(x => Number(x.seasonNumber) === s);
        if (!sRow) return [];
        const eps = await q62Json(Q62_API + '/season/' + encodeURIComponent(sRow.id) + '/episode');
        const eRow = (Array.isArray(eps) ? eps : []).find(x => Number(x.episodeNumber) === e);
        if (!eRow) return [];
        return q62Releases(Q62_API + '/season/' + encodeURIComponent(sRow.id) + '/episode/' + encodeURIComponent(eRow.id),
            name + ' S' + String(s).padStart(2, '0') + 'E' + String(e).padStart(2, '0'), Number(eRow.runtime) || 0, 0.6);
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
