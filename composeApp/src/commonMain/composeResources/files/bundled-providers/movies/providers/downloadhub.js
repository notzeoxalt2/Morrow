// DownloadHub (d6.downloadhub.tw) — Hindi + Hollywood dual-audio movies & web series.
// Built 2026-12 for Morrow (QuickJS provider runtime).
//
// Flow: /search/<q>/ -> post page. Download buttons carry a `data-linkid` that the site
// POSTs to /wp-admin/admin-ajax.php (action=dh_open_link); the 302 reply's `u=` query is
// the base64 of the real destination. The "DiRECT/FAST" buttons point at links.linkshub.fun
// (an ad-shortener) and are dropped; the "watch" button points at the site's own
// earnvids-style stream host dhubstream.lol/file/<code>, whose packed JWPlayer carries a
// master.m3u8 on acek-cdn plus Hindi/English subtitle tracks. Only live playlists are kept.
const PROVIDER = 'DownloadHub';
const SITE = 'https://d6.downloadhub.tw';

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
        let t = String(s || '').replace(/-/g, '+').replace(/_/g, '/').replace(/\s+/g, '');
        while (t.length % 4) t += '=';
        return atob(t);
    } catch (e) { return ''; }
}

function normTitle(s) {
    return decodeHtml(String(s || '')).toLowerCase()
        .replace(/&/g, ' and ').replace(/['’`]/g, '')
        .replace(/[^a-z0-9]+/g, ' ').replace(/\s+/g, ' ').trim();
}

function titleMatches(wanted, candidate) {
    const w = normTitle(wanted).replace(/^the /, '');
    const c = normTitle(candidate).replace(/^(download|watch) /, '').replace(/^the /, '');
    if (!w || !c) return false;
    if (c === w) return true;
    if (c.indexOf(w + ' ') !== 0) return false;
    const rest = c.slice(w.length + 1);
    return /^(19|20)\d{2}\b|^(season|s\d|series|hindi|dual|multi|full|web|movie|tv|complete|all|part|hq|hdrip|webrip|\d{3,4}p)/.test(rest);
}

function parseQuality(s) {
    const t = String(s || '').toLowerCase();
    if (/2160p|\b4k\b|uhd/.test(t)) return '2160p';
    if (/1080p/.test(t)) return '1080p';
    if (/720p/.test(t)) return '720p';
    if (/480p/.test(t)) return '480p';
    if (/360p/.test(t)) return '360p';
    return 'Unknown';
}

function qualityRank(q) { return { '2160p': 5, '1080p': 4, '720p': 3, '480p': 2, '360p': 1 }[q] || 0; }

function pad2(n) { return String(n).padStart(2, '0'); }

function languageCode(label) {
    const s = String(label || '').toLowerCase();
    if (/\bhindi\b|_hin\b|\bhin\b/.test(s)) return 'hi';
    if (/english|_eng\b|\beng\b/.test(s)) return 'en';
    if (/tamil|_tam\b/.test(s)) return 'ta';
    if (/telugu|_tel\b/.test(s)) return 'te';
    if (/malayalam|_mal\b/.test(s)) return 'ml';
    return 'und';
}

async function getTmdb(tmdbId, type) {
    const key = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || TMDB_KEY_FALLBACK;
    const kind = type === 'movie' ? 'movie' : 'tv';
    const data = await getJson('https://api.themoviedb.org/3/' + kind + '/' + encodeURIComponent(tmdbId) +
        '?api_key=' + key + '&append_to_response=external_ids', {}, 8000);
    if (!data || !(data.title || data.name)) return null;
    const date = kind === 'movie' ? data.release_date : data.first_air_date;
    return {
        title: kind === 'movie' ? data.title : data.name,
        originalTitle: data.original_title || data.original_name || '',
        year: date ? Number(String(date).slice(0, 4)) : 0
    };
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

// Dean Edwards p,a,c,k,e,d unpacker (pure string substitution).
function unpackPacked(html) {
    const m = String(html).match(/\}\('([\s\S]*?)',\s*(\d+),\s*(\d+),\s*'([\s\S]*?)'\.split\('\|'\)/);
    if (!m) return '';
    const payload = m[1].replace(/\\'/g, "'").replace(/\\\\/g, '\\');
    const radix = Number(m[2]);
    const words = m[4].split('|');
    const toBase = (n) => { let r = ''; while (n > 0) { const d = n % radix; r = (d > 35 ? String.fromCharCode(d + 29) : d.toString(36)) + r; n = Math.floor(n / radix); } return r || '0'; };
    const dict = {};
    const count = Number(m[3]);
    for (let i = 0; i < count; i++) { const k = toBase(i); dict[k] = words[i] || k; }
    return payload.replace(/\b\w+\b/g, (w) => Object.prototype.hasOwnProperty.call(dict, w) ? dict[w] : w);
}

// ---------------------------------------------------------------------------
// Resolve the admin-ajax token into the real destination URL (no shortener hop).
async function resolveLinkId(linkid) {
    try {
        const body = 'action=dh_open_link&linkid=' + encodeURIComponent(linkid);
        const res = await httpFetch(SITE + '/wp-admin/admin-ajax.php', {
            method: 'POST', redirect: 'manual',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded', Referer: SITE + '/' },
            body
        }, CHECK_TIMEOUT_MS);
        const loc = res && res.headers && res.headers.get && res.headers.get('location');
        if (!loc) return '';
        const u = loc.match(/[?&]u=([^&]+)/);
        if (!u) return '';
        let raw = u[1];
        try { raw = decodeURIComponent(raw); } catch (e) {}
        const url = b64decode(raw);
        return /^https?:\/\//.test(url) ? url : '';
    } catch (e) { return ''; }
}

// dhubstream.lol/file/<code> (earnvids clone): packed JWPlayer -> links.hls2 (m3u8) + vtt tracks.
async function resolveDhubStream(url) {
    const html = await getText(url, { Referer: SITE + '/' }, REQUEST_TIMEOUT_MS);
    if (!html) return null;
    const code = unpackPacked(html);
    const combined = html + '\n' + code;
    let m3u8 = '';
    const links = combined.match(/links\s*=\s*(\{[^}]*\})/);
    if (links) {
        try {
            const obj = JSON.parse(links[1]);
            m3u8 = obj.hls4 || obj.hls3 || obj.hls2 || '';
        } catch (e) {}
    }
    if (!m3u8) {
        const f = combined.match(/file\s*:\s*["']([^"']+\.m3u8[^"']*)["']/);
        if (f) m3u8 = f[1];
    }
    if (!m3u8 || !/\.m3u8/.test(m3u8)) return null;
    let origin = 'https://dhubstream.lol';
    try { origin = new URL(url).origin; } catch (e) {}
    const headers = { Referer: origin + '/', Origin: origin, 'User-Agent': UA };
    const subtitles = [];
    const tr = /file\s*:\s*["']([^"']+\.(?:vtt|srt)[^"']*)["']\s*,\s*label\s*:\s*["']([^"']*)["']/gi;
    let s;
    while ((s = tr.exec(combined)) !== null) {
        if (/get_slides|thumbnail/i.test(s[1])) continue;
        const u = absUrl(s[1], origin);
        if (!/^https?:/.test(u)) continue;
        subtitles.push({ url: u, language: languageCode(s[2] + ' ' + s[1]), name: s[2] || 'Subtitle', headers });
    }
    const title = stripTags((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '');
    return { url: absUrl(m3u8, origin), headers, subtitles, title };
}

async function postStreams(postUrl, meta, isTv, season, episode) {
    const html = await getText(postUrl, { Referer: SITE + '/' });
    if (!html) return [];
    const ids = [];
    const re = /data-linkid="([^"]+)"/g;
    let m;
    while ((m = re.exec(html)) !== null) if (ids.indexOf(m[1]) < 0) ids.push(m[1]);
    if (!ids.length) return [];
    // Resolve every button, keep only the site's own stream host (skip linkshub.fun shortener).
    const dests = await Promise.all(ids.slice(0, 20).map(resolveLinkId));
    const streamPages = dests.filter((u) => /dhubstream\.[a-z]+\/(file|embed)/i.test(u));
    const uniqPages = streamPages.filter((u, i) => streamPages.indexOf(u) === i);
    const resolved = await Promise.all(uniqPages.map(resolveDhubStream));
    const cands = resolved.filter(Boolean);
    // For a series, keep only files that name the requested episode.
    const want = isTv ? new RegExp('s0*' + season + '\\s*e0*' + episode + '(?!\\d)|\\be0*' + episode + '(?!\\d)|episode\\s*0*' + episode + '(?!\\d)', 'i') : null;
    const out = [];
    const checks = await Promise.all(cands.map((c) => checkPlaylist(c.url, c.headers)));
    cands.forEach((c, i) => {
        if (checks[i] === 'dead') return;
        if (want && c.title && !want.test(c.title)) return;
        const quality = parseQuality(c.title + ' ' + c.url);
        const stream = {
            name: PROVIDER + ' | ' + (quality !== 'Unknown' ? quality : 'Auto') + ' | dhubstream',
            title: [c.title || meta.title, [quality !== 'Unknown' ? quality : '', 'HLS', checks[i] === 'ok' ? '✅ checked' : '⚠️ unverified'].filter(Boolean).join(' | ')].join('\n'),
            url: c.url,
            type: 'm3u8',
            quality: quality !== 'Unknown' ? quality : 'Auto',
            provider: PROVIDER,
            headers: c.headers,
            subtitles: c.subtitles && c.subtitles.length ? c.subtitles : undefined
        };
        if (/hindi|_hin|dual/i.test(c.title)) stream.language = 'hi';
        stream._rank = (checks[i] === 'ok' ? 100 : 0) + qualityRank(quality) * 10;
        out.push(stream);
    });
    out.sort((a, b) => b._rank - a._rank);
    out.forEach((s) => { delete s._rank; });
    return out;
}

async function searchSite(query) {
    const html = await getText(SITE + '/search/' + encodeURIComponent(query).replace(/%20/g, '+') + '/', { Referer: SITE + '/' });
    const out = [];
    const seen = {};
    const re = /<a[^>]+href="(https:\/\/d6\.downloadhub\.tw\/[a-z0-9][a-z0-9-]{7,}\/)"[^>]*>([\s\S]*?)<\/a>/gi;
    let m;
    while ((m = re.exec(html)) !== null) {
        const url = m[1];
        const text = stripTags(m[2]);
        if (text.length < 6 || /^(download|read more|home|contact|disclaimer)/i.test(text) || seen[url]) continue;
        if (/\/(category|tag|contact-us|disclaimer|privacy|bollywood-movies-list)\//.test(url)) continue;
        seen[url] = true;
        out.push({ url, title: text });
    }
    return out;
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const isTv = mediaType === 'tv' || mediaType === 'series';
    if (!isTv && mediaType !== 'movie') return [];
    try {
        const meta = await getTmdb(tmdbId, isTv ? 'tv' : 'movie');
        if (!meta) return [];
        let results = await searchSite(meta.title);
        if (!results.length && meta.originalTitle && meta.originalTitle !== meta.title) results = await searchSite(meta.originalTitle);
        let matches = results.filter((r) => titleMatches(meta.title, r.title) || (meta.originalTitle && titleMatches(meta.originalTitle, r.title)));
        if (isTv) {
            matches = matches.filter((r) => /season|episode|s\d|all episodes|web series/i.test(r.title));
        } else if (meta.year) {
            matches = matches.filter((r) => { const y = (r.title.match(/(19|20)\d{2}/) || [])[0]; return !y || Math.abs(Number(y) - meta.year) <= 1; });
        }
        if (!matches.length) { log('no match for ' + meta.title); return []; }
        const chosen = matches.slice(0, 3);
        log('posts: ' + chosen.map((p) => p.title).join(' / '));
        const lists = await Promise.all(chosen.map((p) => postStreams(p.url, meta, isTv, season, episode)));
        const all = [].concat.apply([], lists);
        const seen = {};
        return all.filter((s) => !seen[s.url] && (seen[s.url] = true));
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
