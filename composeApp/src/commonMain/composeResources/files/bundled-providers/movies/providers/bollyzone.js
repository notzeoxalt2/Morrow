// BollyZone (bollyzone.to) — Indian TV serials & daily dramas (ToroFlix theme).
// Built 2026-12 for Morrow (QuickJS provider runtime). Fills the daily-serial gap that
// movie-oriented desi providers miss.
//
// Episodes are date-based posts: /series/<serial>-<2nd-december-2026>-watch-online-episode/.
// We map a TMDB season/episode to its air_date, build that slug (deriving the serial slug
// from the show's /category/ listing), then read the post's player options: each is a
// groundbanks.net/item.php?id= page that embeds flow.tvlogy.to/player/<id>. The tvlogy page
// hides a base64-wrapped, p,a,c,k,e,d-packed JWPlayer config whose decoded form holds a
// token-signed master.m3u8 on einsteinium.tvlogy.to. Only live playlists are returned.
const PROVIDER = 'BollyZone';
const SITE = 'https://www.bollyzone.to';

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const TMDB_KEY_FALLBACK = '439c478a771f35c05022f9feabcca01c';
const REQUEST_TIMEOUT_MS = 10000;
const CHECK_TIMEOUT_MS = 7000;

function log(msg) { try { console.log('[' + PROVIDER + '] ' + msg); } catch (e) {} }

function httpFetch(url, options, timeoutMs) {
    const ms = timeoutMs || REQUEST_TIMEOUT_MS;
    let timer;
    const opts = Object.assign({ timeoutMs: ms }, options || {});
    opts.headers = Object.assign({ 'User-Agent': UA }, (options && options.headers) || {});
    return Promise.race([
        fetch(url, opts),
        new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout ' + url)), ms + 500); })
    ]).finally(() => clearTimeout(timer));
}

async function getText(url, headers, timeoutMs) {
    try {
        const res = await httpFetch(url, { headers: headers || {} }, timeoutMs);
        if (!res || !res.ok) return '';
        return await res.text();
    } catch (e) { return ''; }
}

async function getJson(url, headers, timeoutMs) {
    try {
        const res = await httpFetch(url, { headers: Object.assign({ Accept: 'application/json' }, headers || {}) }, timeoutMs);
        if (!res || !res.ok) return null;
        return await res.json();
    } catch (e) { return null; }
}

async function headOk(url, headers, timeoutMs) {
    try {
        const res = await httpFetch(url, { method: 'GET', headers: Object.assign({ Range: 'bytes=0-1' }, headers || {}) }, timeoutMs || CHECK_TIMEOUT_MS);
        return !!(res && res.ok);
    } catch (e) { return false; }
}

function decodeHtml(s) {
    return String(s || '')
        .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
        .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCharCode(parseInt(n, 16)))
        .replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#039;|&apos;/g, "'")
        .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ');
}

function stripTags(s) { return decodeHtml(String(s || '').replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').trim(); }

function absUrl(href, base) {
    try { return new URL(decodeHtml(href), base).toString(); } catch (e) { return ''; }
}

function b64decode(s) {
    try {
        let t = String(s || '').replace(/\s+/g, '');
        while (t.length % 4) t += '=';
        return atob(t);
    } catch (e) { return ''; }
}

function normSlug(s) {
    return decodeHtml(String(s || '')).toLowerCase()
        .replace(/&/g, ' and ').replace(/['’`]/g, '')
        .replace(/[^a-z0-9]+/g, ' ').replace(/\s+/g, ' ').trim();
}

function parseQuality(s) {
    const t = String(s || '').toLowerCase();
    if (/2160p|\b4k\b|uhd/.test(t)) return '2160p';
    if (/1080p/.test(t)) return '1080p';
    if (/720p/.test(t)) return '720p';
    if (/480p/.test(t)) return '480p';
    return 'Unknown';
}

function pad2(n) { return String(n).padStart(2, '0'); }

const MONTHS = ['january', 'february', 'march', 'april', 'may', 'june', 'july', 'august', 'september', 'october', 'november', 'december'];
function ordinal(d) {
    const n = Number(d);
    if (n % 100 >= 11 && n % 100 <= 13) return n + 'th';
    return n + ({ 1: 'st', 2: 'nd', 3: 'rd' }[n % 10] || 'th');
}
// 2026-05-18 -> "18th-may-2026"
function dateSlug(airDate) {
    const m = String(airDate || '').match(/^(\d{4})-(\d{2})-(\d{2})/);
    if (!m) return '';
    const year = m[1], mon = Number(m[2]), day = Number(m[3]);
    if (mon < 1 || mon > 12 || day < 1 || day > 31) return '';
    return ordinal(day) + '-' + MONTHS[mon - 1] + '-' + year;
}

async function getTmdbName(tmdbId) {
    const key = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || TMDB_KEY_FALLBACK;
    const data = await getJson('https://api.themoviedb.org/3/tv/' + encodeURIComponent(tmdbId) + '?api_key=' + key, {}, 8000);
    if (!data || !data.name) return null;
    return { name: data.name, originalName: data.original_name || '', year: data.first_air_date ? Number(String(data.first_air_date).slice(0, 4)) : 0 };
}

async function getEpisodeAirDate(tmdbId, season, episode) {
    const key = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || TMDB_KEY_FALLBACK;
    const data = await getJson('https://api.themoviedb.org/3/tv/' + encodeURIComponent(tmdbId) + '/season/' + season + '/episode/' + episode + '?api_key=' + key, {}, 8000);
    return data && data.air_date ? data.air_date : '';
}

async function checkPlaylist(url, headers) {
    try {
        const res = await httpFetch(url, { headers: headers || {} }, CHECK_TIMEOUT_MS);
        if (!res || !res.status) return 'unknown';
        if (!res.ok) return 'dead';
        const body = await res.text();
        return /#EXTM3U/.test(body) ? 'ok' : 'dead';
    } catch (e) { return 'unknown'; }
}

// Dean Edwards p,a,c,k,e,d unpacker.
function unpackPacked(src) {
    const m = String(src).match(/'([\s\S]*?)',\s*(\d+),\s*(\d+),\s*'([\s\S]*?)'\.split\('\|'\)/);
    if (!m) return '';
    const payload = m[1].replace(/\\'/g, "'").replace(/\\\\/g, '\\');
    const radix = Number(m[2]);
    const count = Number(m[3]);
    const words = m[4].split('|');
    const toBase = (n) => { let r = ''; while (n > 0) { const d = n % radix; r = (d > 35 ? String.fromCharCode(d + 29) : d.toString(36)) + r; n = Math.floor(n / radix); } return r || '0'; };
    const dict = {};
    for (let i = 0; i < count; i++) { const k = toBase(i); dict[k] = words[i] || k; }
    return payload.replace(/\b\w+\b/g, (w) => Object.prototype.hasOwnProperty.call(dict, w) ? dict[w] : w);
}

// flow.tvlogy.to/player/<id>: concatenated base64 "..."+"..." -> atob -> packed JWPlayer -> m3u8.
async function resolveTvlogy(embedUrl) {
    const html = await getText(embedUrl, { Referer: 'https://groundbanks.net/' }, REQUEST_TIMEOUT_MS);
    if (!html) return null;
    // Largest run of concatenated quoted base64 chunks.
    const runs = html.match(/("(?:[A-Za-z0-9+/=]{4,})"(?:\s*\+\s*)?)+/g) || [];
    runs.sort((a, b) => b.length - a.length);
    if (!runs.length) return null;
    const b64 = (runs[0].match(/"([^"]*)"/g) || []).map((s) => s.slice(1, -1)).join('');
    const decoded = b64decode(b64);
    const code = unpackPacked(decoded) || decoded;
    let m3u8 = (code.match(/https?:\/\/[^"'\\ ]+\.m3u8[^"'\\ ]*/) || [])[0] ||
        (code.match(/file\s*:\s*["']([^"']+\.m3u8[^"']*)["']/) || [])[1] || '';
    if (!m3u8) return null;
    let origin = 'https://flow.tvlogy.to';
    try { origin = new URL(embedUrl).origin; } catch (e) {}
    const headers = { Referer: origin + '/', 'User-Agent': UA };
    const subtitles = [];
    const tr = /file\s*:\s*["']([^"']+\.(?:vtt|srt)[^"']*)["']\s*,\s*label\s*:\s*["']([^"']*)["']/gi;
    let s;
    while ((s = tr.exec(code)) !== null) {
        const u = absUrl(s[1], origin);
        if (/^https?:/.test(u)) subtitles.push({ url: u, language: (s[2] || 'und').slice(0, 2).toLowerCase(), name: s[2] || 'Subtitle', headers });
    }
    return { url: m3u8, headers, subtitles };
}

// groundbanks.net/item.php?id= -> static <iframe src=flow.tvlogy.to/player/..>.
async function resolveGroundbanks(url) {
    const html = await getText(url, { Referer: SITE + '/' }, CHECK_TIMEOUT_MS);
    if (!html) return null;
    const iframe = (html.match(/<iframe[^>]+src=['"]([^'"]+)['"]/i) || [])[1];
    if (!iframe) return null;
    const embed = absUrl(iframe, url);
    if (/tvlogy\.to\/player\//i.test(embed)) return resolveTvlogy(embed);
    return null;
}

// Find the show's /category/<slug>/ by scanning the serials index, then take the
// /series/<serial>-... slug prefix used for episode posts.
async function findSeriesSlug(name, originalName) {
    const wanted = [normSlug(name), normSlug(originalName)].filter(Boolean);
    const idx = await getText(SITE + '/hindi-tv-serials-index/', { Referer: SITE + '/' });
    const cats = [];
    const re = /href="https:\/\/www\.bollyzone\.to\/category\/([a-z0-9-]+)\/"/gi;
    let m;
    const seen = {};
    while ((m = re.exec(idx)) !== null) { if (!seen[m[1]]) { seen[m[1]] = true; cats.push(m[1]); } }
    // Best category: slug words equal the show name, or one is a prefix of the other.
    let best = null;
    for (const c of cats) {
        const cs = normSlug(c);
        for (const w of wanted) {
            if (!w) continue;
            let score = 0;
            if (cs === w) score = 100;
            else if (cs.indexOf(w) === 0 || w.indexOf(cs) === 0) score = 60 - Math.abs(cs.length - w.length);
            if (score > 0 && (!best || score > best.score)) best = { cat: c, score };
        }
    }
    if (!best) return null;
    // Pull an episode link off the category page to learn the /series/ slug prefix.
    const catHtml = await getText(SITE + '/category/' + best.cat + '/', { Referer: SITE + '/' });
    const ep = (catHtml.match(/https:\/\/www\.bollyzone\.to\/series\/([a-z0-9-]+)-\d{1,2}(?:st|nd|rd|th)-[a-z]+-\d{4}-watch-online-episode/i) || [])[1];
    return ep || null;
}

async function getStreams(tmdbId, mediaType, season, episode) {
    if (mediaType !== 'tv' && mediaType !== 'series') return [];
    try {
        const meta = await getTmdbName(tmdbId);
        if (!meta) return [];
        const airDate = await getEpisodeAirDate(tmdbId, season, episode);
        if (!airDate) { log('no TMDB air_date for S' + season + 'E' + episode); return []; }
        const ds = dateSlug(airDate);
        if (!ds) return [];
        // Candidate /series/ slug prefixes to try without scanning the index first.
        const guesses = [];
        [meta.name, meta.originalName].forEach((n) => {
            const s = normSlug(n).replace(/\s+/g, '-');
            if (s && guesses.indexOf(s) < 0) guesses.push(s);
            const s2 = s.replace(/a$/, 'aa'); // Anupama -> Anupamaa
            if (s2 && guesses.indexOf(s2) < 0) guesses.push(s2);
        });
        let postUrl = '';
        for (const g of guesses) {
            const url = SITE + '/series/' + g + '-' + ds + '-watch-online-episode/';
            if (await headOk(url, { Referer: SITE + '/' })) { postUrl = url; break; }
        }
        if (!postUrl) {
            const slug = await findSeriesSlug(meta.name, meta.originalName);
            if (slug) {
                const url = SITE + '/series/' + slug + '-' + ds + '-watch-online-episode/';
                if (await headOk(url, { Referer: SITE + '/' })) postUrl = url;
            }
        }
        if (!postUrl) { log('no episode post for ' + meta.name + ' ' + ds); return []; }
        log('episode post ' + postUrl);
        const html = await getText(postUrl, { Referer: SITE + '/' });
        const title = stripTags((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '') || (meta.name + ' ' + ds);
        const ids = [];
        const re = /https:\/\/groundbanks\.net\/item\.php\?id=\d+/gi;
        let m;
        while ((m = re.exec(html)) !== null) if (ids.indexOf(m[0]) < 0) ids.push(m[0]);
        if (!ids.length) { log('no player options'); return []; }
        const resolved = await Promise.all(ids.slice(0, 5).map(resolveGroundbanks));
        const cands = resolved.filter((r) => r && r.url);
        const seen = {};
        const uniq = cands.filter((c) => !seen[c.url] && (seen[c.url] = true));
        const checks = await Promise.all(uniq.map((c) => checkPlaylist(c.url, c.headers)));
        const out = [];
        uniq.forEach((c, i) => {
            if (checks[i] === 'dead') return;
            const quality = parseQuality(c.url + ' ' + title);
            out.push({
                name: PROVIDER + ' | ' + (quality !== 'Unknown' ? quality : 'Auto') + ' | tvlogy',
                title: [title, ['S' + season + ' E' + episode, airDate, checks[i] === 'ok' ? '✅ checked' : '⚠️ unverified'].filter(Boolean).join(' | ')].join('\n'),
                url: c.url,
                type: 'm3u8',
                quality: quality !== 'Unknown' ? quality : 'Auto',
                language: 'hi',
                provider: PROVIDER,
                headers: c.headers,
                subtitles: c.subtitles && c.subtitles.length ? c.subtitles : undefined
            });
        });
        log('links: ' + out.length + ' of ' + uniq.length);
        return out;
    } catch (e) {
        log('error ' + e.message);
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
