// StreamingUnity 1.0.0 — streamingunity.day (StreamingCommunity family), 2026-12.
// Both the site and its public TMDB-keyed twin vixsrc.to play from the same
// VixCloud ("scws") library. Chain: TMDB id -> VixCloud embed page ->
// window.masterPlaylist {token, expires} -> signed HLS master playlist.
// Embed tokens live ~10 s, so each chain runs straight through without waiting.
// The master carries the Italian + original-language audio tracks and the
// subtitle renditions, so the player gets multi-audio/subs from the manifest.

const SU_SITE = 'https://streamingunity.day';
const SU_VIXSRC = 'https://vixsrc.to';
const SU_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36';
const SU_TIMEOUT = 10000;

async function suFetch(url, options, timeoutMs) {
    let timer;
    const opts = Object.assign({ timeoutMs: timeoutMs || SU_TIMEOUT }, options || {});
    opts.headers = Object.assign({ 'User-Agent': SU_UA }, opts.headers || {});
    try {
        return await Promise.race([
            fetch(url, opts),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout')), timeoutMs || SU_TIMEOUT); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

async function suText(url, headers, timeoutMs) {
    const res = await suFetch(url, { headers: headers || {} }, timeoutMs);
    if (!res.ok) throw new Error('HTTP ' + res.status + ' ' + url);
    return res.text();
}

function suDecodeEntities(s) {
    return String(s)
        .replace(/&quot;/g, '"').replace(/&#039;/g, "'").replace(/&#39;/g, "'")
        .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');
}

// Inertia.js page props embedded as <div id="app" data-page="...">.
function suPageProps(html) {
    const m = /data-page="([^"]*)"/.exec(html);
    if (!m) return null;
    try { return JSON.parse(suDecodeEntities(m[1])).props || null; } catch (_) { return null; }
}

// Parse a VixCloud embed page into the signed master playlist URL.
function suMasterFromEmbed(html) {
    const urlM = /masterPlaylist\s*=\s*\{[\s\S]*?url:\s*'([^']+)'/.exec(html);
    const tokenM = /'token'\s*:\s*'([^']*)'/.exec(html);
    const expM = /'expires'\s*:\s*'([^']*)'/.exec(html);
    if (!urlM || !tokenM || !expM || !tokenM[1]) return null;
    const fhd = /window\.canPlayFHD\s*=\s*true/.test(html);
    const base = urlM[1];
    const sep = base.indexOf('?') === -1 ? '?' : '&';
    return base + sep + 'token=' + encodeURIComponent(tokenM[1]) + '&expires=' + encodeURIComponent(expM[1]) + (fhd ? '&h=1' : '') + '&lang=it';
}

function suOrigin(url) {
    const m = /^(https?:\/\/[^/]+)/.exec(url);
    return m ? m[1] : '';
}

// Fetch + sanity-check the master; derive quality and audio languages from it.
async function suInspectMaster(masterUrl, referer) {
    const headers = { Referer: referer, Origin: suOrigin(referer) };
    const text = await suText(masterUrl, headers, 8000);
    if (!/^\s*#EXTM3U/.test(text)) return null;
    let height = 0;
    const resRe = /RESOLUTION=\d+x(\d+)/g;
    let m;
    while ((m = resRe.exec(text))) height = Math.max(height, Number(m[1]));
    if (!/#EXT-X-STREAM-INF/.test(text)) return null;
    const audio = [];
    const audRe = /#EXT-X-MEDIA:TYPE=AUDIO[^\n]*?NAME="([^"]+)"/g;
    while ((m = audRe.exec(text))) if (audio.indexOf(m[1]) === -1) audio.push(m[1]);
    // Each subtitle rendition is a one-entry playlist pointing at a whole .vtt file;
    // resolve them so the app also gets plain subtitle files.
    const subTracks = [];
    const subRe = /#EXT-X-MEDIA:TYPE=SUBTITLES([^\n]*)/g;
    while ((m = subRe.exec(text))) {
        const attrs = m[1];
        const name = (/NAME="([^"]+)"/.exec(attrs) || [])[1] || 'Subtitle';
        const lang = (/LANGUAGE="([^"]+)"/.exec(attrs) || [])[1] || 'und';
        const uri = (/URI="([^"]+)"/.exec(attrs) || [])[1];
        if (uri) subTracks.push({ name, lang, uri: new URL(uri, masterUrl).href });
    }
    const subtitles = (await Promise.all(subTracks.map(async track => {
        try {
            const list = await suText(track.uri, headers, 6000);
            const vtt = list.split(/\r?\n/).map(l => l.trim()).find(l => l && l[0] !== '#');
            return vtt ? { url: new URL(vtt, track.uri).href, language: track.lang, name: track.name } : null;
        } catch (_) { return null; }
    }))).filter(Boolean);
    return { headers, height, audio, subs: subTracks.map(t => t.name), subtitles };
}

// ---- Route A: vixsrc.to (keyed by TMDB id directly) ----
async function suViaVixsrc(tmdbId, type, season, episode) {
    const apiPath = type === 'tv' ? '/api/tv/' + tmdbId + '/' + season + '/' + episode : '/api/movie/' + tmdbId;
    const res = await suFetch(SU_VIXSRC + apiPath, { headers: { Referer: SU_VIXSRC + '/', Accept: 'application/json' } }, 8000);
    if (!res.ok) return null;
    const body = await res.json();
    if (!body || typeof body.src !== 'string' || !/^\/embed\/\d+/.test(body.src)) return null;
    const html = await suText(SU_VIXSRC + body.src, { Referer: SU_VIXSRC + '/' }, 8000);
    const master = suMasterFromEmbed(html);
    if (!master) return null;
    const scws = /\/embed\/(\d+)/.exec(body.src)[1];
    return { master, referer: SU_VIXSRC + '/', scws, route: 'VixSrc' };
}

// ---- Route B: streamingunity.day search -> title (tmdb_id check) -> iframe ----
async function suTmdbNames(tmdbId, type) {
    const key = (typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || '439c478a771f35c05022f9feabcca01c';
    const base = 'https://api.themoviedb.org/3/' + type + '/' + tmdbId + '?api_key=' + encodeURIComponent(key);
    const [it, en] = await Promise.all([
        suFetch(base + '&language=it-IT', {}, 8000).then(r => r.ok ? r.json() : null).catch(() => null),
        suFetch(base + '&language=en-US', {}, 8000).then(r => r.ok ? r.json() : null).catch(() => null)
    ]);
    const names = [];
    for (const d of [it, en]) {
        if (!d) continue;
        for (const n of [d.title, d.name, d.original_title, d.original_name]) {
            if (n && names.indexOf(n) === -1) names.push(n);
        }
    }
    const date = (it && (it.release_date || it.first_air_date)) || (en && (en.release_date || en.first_air_date)) || '';
    return { names, year: Number(String(date).slice(0, 4)) || 0 };
}

async function suFindSiteTitle(tmdbId, type) {
    const info = await suTmdbNames(tmdbId, type);
    if (!info.names.length) return null;
    const siteType = type === 'tv' ? 'tv' : 'movie';
    const searches = await Promise.all(info.names.slice(0, 3).map(q =>
        suText(SU_SITE + '/it/search?q=' + encodeURIComponent(q), {}, 9000).then(suPageProps).catch(() => null)));
    const seen = {};
    const candidates = [];
    for (const props of searches) {
        for (const t of (props && props.titles) || []) {
            if (!t || t.type !== siteType || seen[t.id]) continue;
            seen[t.id] = true;
            const y = Number(String(t.last_air_date || t.release_date || '').slice(0, 4)) || 0;
            const yearScore = info.year && y ? Math.abs(info.year - y) : 5;
            candidates.push({ t, yearScore });
        }
    }
    candidates.sort((a, b) => a.yearScore - b.yearScore);
    // The title page exposes tmdb_id; confirm up to 4 candidates in parallel.
    const checked = await Promise.all(candidates.slice(0, 4).map(async c => {
        try {
            const props = suPageProps(await suText(SU_SITE + '/it/titles/' + c.t.id + '-' + c.t.slug, {}, 9000));
            return props && props.title && Number(props.title.tmdb_id) === Number(tmdbId) ? props.title : null;
        } catch (_) { return null; }
    }));
    return checked.find(Boolean) || null;
}

async function suViaSite(tmdbId, type, season, episode) {
    const title = await suFindSiteTitle(tmdbId, type);
    if (!title) return null;
    let iframePath = '/it/iframe/' + title.id;
    if (type === 'tv') {
        const props = suPageProps(await suText(SU_SITE + '/it/titles/' + title.id + '-' + title.slug + '/season-' + season, {}, 9000));
        const loaded = props && props.loadedSeason;
        if (!loaded || Number(loaded.number) !== Number(season)) return null;
        const ep = (loaded.episodes || []).find(e => Number(e.number) === Number(episode));
        if (!ep) return null;
        iframePath += '?episode_id=' + ep.id + '&next_episode=1';
    }
    const iframeHtml = await suText(SU_SITE + iframePath, { Referer: SU_SITE + '/' }, 9000);
    const em = /<iframe[^>]+src="([^"]+)"/.exec(iframeHtml);
    if (!em) return null;
    const embedUrl = suDecodeEntities(em[1]);
    const html = await suText(embedUrl, { Referer: SU_SITE + '/' }, 8000);
    const master = suMasterFromEmbed(html);
    if (!master) return null;
    const scwsM = /\/embed\/(\d+)/.exec(embedUrl);
    return { master, referer: suOrigin(embedUrl) + '/', scws: scwsM ? scwsM[1] : '', route: 'StreamingUnity' };
}

async function getStreams(id, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const tmdbId = String(id || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(tmdbId)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && (!(season >= 1) || !(episode >= 1))) return [];

    let found = null;
    try { found = await suViaVixsrc(tmdbId, type, season, episode); } catch (_) { found = null; }
    let info = null;
    if (found) {
        try { info = await suInspectMaster(found.master, found.referer); } catch (_) { info = null; }
    }
    if (!info) {
        try { found = await suViaSite(tmdbId, type, season, episode); } catch (_) { found = null; }
        if (!found) return [];
        try { info = await suInspectMaster(found.master, found.referer); } catch (_) { info = null; }
        if (!info) return [];
    }

    const quality = info.height >= 2000 ? '4K' : info.height >= 1000 ? '1080p' : info.height >= 700 ? '720p' : info.height ? info.height + 'p' : 'Auto';
    const audio = info.audio.length ? info.audio.join(' / ') : 'Italian';
    const hasItalian = info.audio.some(a => /ital/i.test(a)) || !info.audio.length;
    const label = type === 'tv' ? ' · S' + season + 'E' + episode : '';
    return [{
        name: 'StreamingUnity · ' + quality,
        title: 'VixCloud #' + found.scws + label + '\nAudio: ' + audio + (info.subs.length ? '\nSubs: ' + info.subs.join(', ') : ''),
        url: found.master,
        quality,
        type: 'm3u8',
        language: hasItalian ? 'it' : 'und',
        provider: 'StreamingUnity',
        headers: Object.assign({ 'User-Agent': SU_UA }, info.headers),
        subtitles: info.subtitles
    }];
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
