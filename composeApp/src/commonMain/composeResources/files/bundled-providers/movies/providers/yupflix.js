// Yupflix 1.0.0 — yupflix.com / yupflix.org (app API "vapi"), 2026-12.
// Yupflix indexes VegaMovies ("v") and a Bollywood sister library ("r") and
// resolves their V-Cloud / G-Direct hosts server-side into direct files
// (FSL v2 R2 bucket, 10Gbps -> googleusercontent, G-Direct -> googleusercontent).
// Chain: TMDB -> IMDb id -> /vapi/search -> /vapi/t (groups per quality/season)
//   -> /vapi/g (episodes + hosts) -> /vapi/dl (options; needs the yf_pass entry
//   cookie from POST /enter) -> /vapi/go?m=d (302 to the file) -> link check.
// Every returned link is checked with HEAD / 2-byte range, dead ones are dropped.

const YF_BASE = 'https://yupflix.org';
const YF_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36';
const YF_TIMEOUT = 10000;
const YF_SOURCES = { v: 'VegaMovies', r: 'Bollywood' };
const YF_HOSTS = ['vcloud', 'gdirect'];
const YF_MAX_GROUPS = 4;

async function yfFetch(url, options, timeoutMs) {
    let timer;
    const ms = timeoutMs || YF_TIMEOUT;
    const opts = Object.assign({ timeoutMs: ms }, options || {});
    opts.headers = Object.assign({ 'User-Agent': YF_UA, Referer: YF_BASE + '/' }, opts.headers || {});
    try {
        return await Promise.race([
            fetch(url, opts),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout')), ms); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

async function yfJson(path, headers, timeoutMs) {
    const res = await yfFetch(YF_BASE + path, { headers: Object.assign({ Accept: 'application/json' }, headers || {}) }, timeoutMs);
    if (!res.ok) throw new Error('HTTP ' + res.status + ' ' + path);
    return res.json();
}

// The site's "Enter" button POSTs /enter and gets a day-long yf_pass cookie.
// /vapi/dl refuses requests without it.
async function yfPassCookie() {
    try {
        const res = await yfFetch(YF_BASE + '/enter', {
            method: 'POST',
            redirect: 'manual',
            headers: { Origin: 'https://yupflix.com', Referer: 'https://yupflix.com/', 'Content-Type': 'application/x-www-form-urlencoded' },
            body: ''
        }, 8000);
        const raw = (res.headers && res.headers.get && res.headers.get('set-cookie')) || '';
        const m = /yf_pass=([^;,\s]+)/.exec(raw);
        return m ? 'yf_pass=' + m[1] : '';
    } catch (_) { return ''; }
}

function yfNorm(s) {
    return String(s || '').toLowerCase().replace(/\[[^\]]*\]/g, ' ').replace(/&/g, 'and').replace(/[^a-z0-9]+/g, ' ').trim();
}

async function yfTmdb(tmdbId, type) {
    const key = (typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || '439c478a771f35c05022f9feabcca01c';
    const res = await yfFetch('https://api.themoviedb.org/3/' + type + '/' + tmdbId + '?append_to_response=external_ids&api_key=' + encodeURIComponent(key), { headers: { Referer: '' } }, 8000);
    if (!res.ok) return null;
    const d = await res.json();
    const imdb = d.imdb_id || (d.external_ids && d.external_ids.imdb_id) || '';
    const title = d.title || d.name || '';
    const original = d.original_title || d.original_name || '';
    const year = Number(String(d.release_date || d.first_air_date || '').slice(0, 4)) || 0;
    return { imdb, title, original, year };
}

// Find Yupflix titles for this IMDb id (falls back to exact title + year when the
// listing carries no IMDb id), then confirm each with /vapi/t.
async function yfFindTitles(meta, type) {
    const kind = type === 'tv' ? 'series' : 'movie';
    const queries = [meta.title];
    if (meta.original && yfNorm(meta.original) !== yfNorm(meta.title) && /^[\x00-\x7f]+$/.test(meta.original)) queries.push(meta.original);
    const results = await Promise.all(queries.map(q => yfJson('/vapi/search?q=' + encodeURIComponent(q) + '&page=1', null, 9000).catch(() => null)));
    const wanted = yfNorm(meta.title);
    const seen = {};
    const picks = [];
    for (const r of results) {
        for (const it of (r && r.items) || []) {
            if (!it || it.kind !== kind || seen[it.id]) continue;
            const imdbOk = meta.imdb && it.imdb === meta.imdb;
            const nameOk = !it.imdb && yfNorm(it.title) === wanted && (kind === 'series' || !meta.year || !it.year || Math.abs(it.year - meta.year) <= 1);
            if (!imdbOk && !nameOk) continue;
            seen[it.id] = true;
            picks.push(it);
        }
    }
    const titles = await Promise.all(picks.slice(0, 4).map(async it => {
        try {
            const t = await yfJson('/vapi/t?c=' + encodeURIComponent(it.id), null, 10000);
            if (meta.imdb && t.imdb && t.imdb !== meta.imdb) return null;
            if (kind === 'movie' && meta.year && t.year && Math.abs(Number(t.year) - meta.year) > 1) return null;
            t.__id = it.id;
            return t;
        } catch (_) { return null; }
    }));
    return titles.filter(Boolean);
}

function yfLooksLikeVideo(res) {
    if (!res || !(res.status === 200 || res.status === 206)) return false;
    const ct = String((res.headers && res.headers.get && res.headers.get('content-type')) || '').toLowerCase();
    return !/text\/|json|html/.test(ct);
}

// HEAD first, then a 2-byte ranged GET when HEAD is inconclusive.
// (R2 presigned FSL links are signed for GET only, so HEAD 403 is not final.)
async function yfCheckLink(url) {
    try {
        const head = await yfFetch(url, { method: 'HEAD', headers: { Referer: '' } }, 7000);
        if (yfLooksLikeVideo(head)) return true;
        if (head && (head.status === 404 || head.status === 410)) return false;
    } catch (_) { /* fall through */ }
    try {
        const get = await yfFetch(url, { headers: { Referer: '', Range: 'bytes=0-1' } }, 7000);
        return yfLooksLikeVideo(get);
    } catch (_) { return false; }
}

// /vapi/go?m=d answers 302 to the real file.
async function yfResolveGo(optionKey) {
    const res = await yfFetch(YF_BASE + '/vapi/go?k=' + encodeURIComponent(optionKey) + '&m=d', { redirect: 'manual' }, 15000);
    const loc = res.headers && res.headers.get && res.headers.get('location');
    if (loc && /^https?:\/\//i.test(loc)) return loc;
    if (res.url && res.url.indexOf(YF_BASE) !== 0 && /^https?:\/\//i.test(res.url)) return res.url;
    return '';
}

// One host entry -> /vapi/dl options -> resolved, checked file links.
async function yfHostLinks(host, t, g, dlHeaders) {
    const dl = await yfJson('/vapi/dl?k=' + encodeURIComponent(host.k), dlHeaders, 20000);
    // "direct" options redirect to the file; the Pixeldrain "page" option
    // redirects to pixeldrain.dev/u/<id>, whose file API is directly playable.
    const opts = ((dl && dl.options) || []).filter(o => o && o.k && (o.kind === 'direct' || o.id === 'pixel'));
    return (await Promise.all(opts.map(async o => {
        try {
            let url = await yfResolveGo(o.k);
            const pd = /pixeldrain\.[a-z]+\/u\/([A-Za-z0-9]+)/i.exec(url || '');
            if (pd) url = 'https://pixeldrain.dev/api/file/' + pd[1] + '?download';
            else if (o.kind !== 'direct') return null;
            if (!url || !(await yfCheckLink(url))) return null;
            return { t, g, file: dl.file || '', size: dl.size || g.size || '', server: o.name || o.id, url };
        } catch (_) { return null; }
    }))).filter(Boolean);
}

function yfQuality(text) {
    const s = String(text || '');
    if (/2160p|\b4k\b/i.test(s)) return '2160p';
    const m = /(1080|720|576|480|360)p/i.exec(s);
    return m ? m[1] + 'p' : 'Unknown';
}

async function getStreams(id, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const tmdbId = String(id || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(tmdbId)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && (!(season >= 1) || !(episode >= 1))) return [];

    try {
        const [meta, cookie] = await Promise.all([yfTmdb(tmdbId, type).catch(() => null), yfPassCookie()]);
        if (!meta || !meta.title) return [];
        const titles = await yfFindTitles(meta, type);
        if (!titles.length) return [];

        // One job per quality group (and per season for series).
        const jobs = [];
        for (const t of titles) {
            for (const g of t.groups || []) {
                if (!g || !g.k) continue;
                if (type === 'tv' && Number(g.season) !== season) continue;
                if (type === 'movie' && g.season != null && g.season !== '') continue;
                jobs.push({ t, g });
            }
        }
        // /vapi/dl is rate-limited ("429 slow down"): keep to a handful of groups,
        // highest quality first, and one host per group.
        const qRank = g => { const q = yfQuality(g.quality || g.head); return q === '2160p' ? 2160 : parseInt(q, 10) || 0; };
        jobs.sort((a, b) => qRank(b.g) - qRank(a.g));
        jobs.splice(YF_MAX_GROUPS);

        const dlHeaders = cookie ? { Cookie: cookie } : {};
        let throttled = false;
        const found = await Promise.all(jobs.map(async ({ t, g }) => {
            try {
                const eps = await yfJson('/vapi/g?k=' + encodeURIComponent(g.k), null, 12000);
                const items = (eps && eps.items) || [];
                const item = type === 'tv'
                    ? items.find(i => Number(i.ep) === episode)
                    : (items.find(i => i.ep === null) || items[0]);
                if (!item) return [];
                // V-Cloud (FSL v2 / 10Gbps / Pixeldrain) first; G-Direct only if that yields nothing.
                const hosts = (item.hosts || []).filter(h => YF_HOSTS.indexOf(h.id) !== -1)
                    .sort((a, b) => YF_HOSTS.indexOf(a.id) - YF_HOSTS.indexOf(b.id));
                for (const h of hosts) {
                    if (throttled) break;
                    const links = await yfHostLinks(h, t, g, dlHeaders).catch(err => {
                        if (/HTTP 429/.test(String(err && err.message))) throttled = true;
                        return [];
                    });
                    if (links.length) return links;
                }
                return [];
            } catch (_) { return []; }
        }));

        const seenUrl = {};
        const streams = [];
        for (const r of [].concat.apply([], found)) {
            if (seenUrl[r.url]) continue;
            seenUrl[r.url] = true;
            const source = YF_SOURCES[r.t.src] || 'Yupflix';
            const quality = yfQuality(r.g.quality || r.g.head);
            const head = r.g.head || r.t.full || r.t.title;
            const epTag = type === 'tv' ? ' · S' + season + 'E' + episode : '';
            streams.push({
                name: 'Yupflix · ' + source + ' · ' + quality,
                title: (r.file || head) + epTag + '\n' + r.server + (r.size ? ' · ' + r.size : '') + '\n' + head,
                url: r.url,
                quality,
                type: /\.mp4(\?|$)/i.test(r.url) ? 'mp4' : 'mkv',
                provider: 'Yupflix',
                headers: { 'User-Agent': YF_UA },
                subtitles: []
            });
        }
        const rank = q => q === '2160p' ? 2160 : parseInt(q, 10) || 0;
        streams.sort((a, b) => rank(b.quality) - rank(a.quality));
        return streams;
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
