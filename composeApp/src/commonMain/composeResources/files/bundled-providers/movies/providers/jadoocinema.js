// JadooCinema (jadoocinema.net / StarMusicHD) — Bengali & Hindi dubbed movies with
// 1-click Google-Direct downloads. Built 2026-12 for Morrow (QuickJS provider runtime).
//
// Flow: OVOO-CMS search (/search?q=) -> /watch/<slug>.html post -> the post lists
// xdl.my.id "download.php?code=" buttons (instant./new.) that 302 straight to a
// video-downloads.googleusercontent.com MP4. We follow that one hop and keep the
// files that answer with real video bytes. No shortener / captcha in this path.
const PROVIDER = 'JadooCinema';
const SITE = 'https://jadoocinema.net';

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const TMDB_KEY_FALLBACK = '439c478a771f35c05022f9feabcca01c';
const REQUEST_TIMEOUT_MS = 10000;
const CHECK_TIMEOUT_MS = 7000;
const REDIRECT_TIMEOUT_MS = 12000;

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

// One redirect hop without following it: returns the absolute Location or ''.
async function redirectTarget(url, headers, timeoutMs) {
    try {
        const res = await httpFetch(url, { redirect: 'manual', headers: headers || {} }, timeoutMs || CHECK_TIMEOUT_MS);
        const loc = res && res.headers && res.headers.get && res.headers.get('location');
        return loc ? new URL(loc, url).toString() : '';
    } catch (e) { return ''; }
}

function decodeHtml(s) {
    return String(s || '')
        .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
        .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCharCode(parseInt(n, 16)))
        .replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#039;|&apos;/g, "'")
        .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ');
}

function stripTags(s) { return decodeHtml(String(s || '').replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').trim(); }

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
    return /^(19|20)\d{2}\b|^(season|s\d|series|hindi|bengali|bangla|dual|multi|full|web|movie|tv|dubbed|uncut|part|\d{3,4}p)/.test(rest);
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

function parseSize(s) {
    const m = String(s || '').match(/(\d+(?:\.\d+)?)\s*(GB|MB)/i);
    return m ? m[1] + ' ' + m[2].toUpperCase() : '';
}

function sizeMb(size) {
    const m = String(size || '').match(/([\d.]+)\s*(GB|MB)/i);
    if (!m) return 0;
    return parseFloat(m[1]) * (/GB/i.test(m[2]) ? 1024 : 1);
}

function qualityRank(q) { return { '2160p': 5, '1080p': 4, '720p': 3, '480p': 2, '360p': 1 }[q] || 0; }

function pad2(n) { return String(n).padStart(2, '0'); }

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

// A Google-Direct file is alive when a ranged GET returns video bytes (not HTML).
async function checkLink(url, headers) {
    try {
        const res = await httpFetch(url, { headers: Object.assign({ Range: 'bytes=0-1' }, headers || {}) }, CHECK_TIMEOUT_MS);
        if (!res || !(res.status === 200 || res.status === 206)) return 'dead';
        const ct = String((res.headers && res.headers.get && res.headers.get('content-type')) || '').toLowerCase();
        if (/text\/|json|html/.test(ct)) return 'dead';
        return 'ok';
    } catch (e) { return 'unknown'; }
}

// ---------------------------------------------------------------------------

async function searchPosts(query) {
    const html = await getText(SITE + '/search?q=' + encodeURIComponent(query), { Referer: SITE + '/' });
    const out = [];
    const seen = {};
    const re = /<a[^>]+href="(https:\/\/jadoocinema\.net\/watch\/[^"]+\.html)"[^>]*>([\s\S]*?)<\/a>/gi;
    let m;
    while ((m = re.exec(html)) !== null) {
        const url = m[1];
        const text = stripTags(m[2]);
        if (text.length < 4 || seen[url]) continue;
        seen[url] = true;
        out.push({ url, title: text });
    }
    return out;
}

// The post lists the 1-click buttons. Each <a href="...xdl.my.id/download.php?code=CODE">
// is a per-quality download. A code "redirects" (302) straight to a
// video-downloads.googleusercontent.com MP4 once that file is ready; the `instant.`
// subdomain answers 302 most reliably, so we try it first. Codes whose Google-Photos
// job is still processing answer 200 (an ad interstitial) and are skipped.
function postDownloads(html) {
    const out = [];
    const seen = {};
    const re = /<a[^>]+href="https?:\/\/[a-z0-9.]*xdl\.my\.id\/download\.php\?code=([A-Za-z0-9]+)"[^>]*>([\s\S]*?)<\/a>/gi;
    let m;
    while ((m = re.exec(html)) !== null) {
        const code = m[1];
        if (seen[code]) continue;
        seen[code] = true;
        // Look back ~400 chars for a quality/size context line.
        const ctxStart = Math.max(0, m.index - 400);
        const ctx = stripTags(html.slice(ctxStart, m.index)) + ' ' + stripTags(m[2]);
        out.push({ code, label: ctx.slice(-160) });
    }
    return out;
}

// Try the readiest download hosts for a code; return the Google-Direct MP4 or ''.
const XDL_HOSTS = ['https://instant.xdl.my.id', 'https://new.xdl.my.id', 'https://xspeed.my.id'];
async function resolveCode(code) {
    for (const host of XDL_HOSTS) {
        const direct = await redirectTarget(host + '/download.php?code=' + code, { Referer: SITE + '/' }, REDIRECT_TIMEOUT_MS);
        if (/googleusercontent\.com/i.test(direct) || /\.(mp4|mkv)(\?|$)/i.test(direct)) return direct;
    }
    return '';
}

function langFor(text) {
    const t = String(text || '').toLowerCase();
    if (/\bhindi\b/.test(t)) return 'hi';
    if (/bangla|bengali/.test(t)) return 'bn';
    return 'hi';
}

async function buildStreams(entries, meta, postTitle) {
    const resolved = await Promise.all(entries.map(async (e) => {
        const direct = await resolveCode(e.code);
        if (!/^https?:\/\//.test(direct)) return null;
        return { url: direct, label: e.label };
    }));
    const cands = resolved.filter(Boolean);
    const seen = {};
    const uniq = cands.filter((c) => !seen[c.url] && (seen[c.url] = true));
    const checks = await Promise.all(uniq.map((c) => checkLink(c.url, {})));
    const out = [];
    uniq.forEach((c, i) => {
        if (checks[i] === 'dead') return;
        const quality = parseQuality(c.label + ' ' + postTitle);
        const size = parseSize(c.label);
        const lang = langFor(c.label + ' ' + postTitle);
        const stream = {
            name: PROVIDER + ' | ' + (quality !== 'Unknown' ? quality : 'Auto') + ' | G-Direct',
            title: [postTitle || meta.title, [quality !== 'Unknown' ? quality : '', size ? '💾 ' + size : '', checks[i] === 'ok' ? '✅ checked' : '⚠️ unverified', 'Google Direct'].filter(Boolean).join(' | ')].join('\n'),
            url: c.url,
            quality: quality !== 'Unknown' ? quality : 'Auto',
            type: 'mp4',
            language: lang,
            provider: PROVIDER,
            headers: { 'User-Agent': UA }
        };
        if (size) stream.size = size;
        stream._rank = (checks[i] === 'ok' ? 100 : 0) + qualityRank(quality) * 10 + Math.min(9, sizeMb(size) / 1024);
        out.push(stream);
    });
    out.sort((a, b) => b._rank - a._rank);
    out.forEach((s) => { delete s._rank; });
    log('links: ' + out.length + ' of ' + uniq.length);
    return out;
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const isTv = mediaType === 'tv' || mediaType === 'series';
    if (!isTv && mediaType !== 'movie') return [];
    try {
        const meta = await getTmdb(tmdbId, isTv ? 'tv' : 'movie');
        if (!meta) return [];
        let results = await searchPosts(meta.title);
        if (!results.length && meta.originalTitle && meta.originalTitle !== meta.title) results = await searchPosts(meta.originalTitle);
        const matches = results.filter((r) => titleMatches(meta.title, r.title) || (meta.originalTitle && titleMatches(meta.originalTitle, r.title)));
        if (!matches.length) { log('no match for ' + meta.title); return []; }
        // Prefer posts whose title carries the right year (movies).
        const want = matches.filter((r) => {
            if (isTv) return /season|episode|s\d|part/i.test(r.title);
            if (!meta.year) return true;
            const y = (r.title.match(/(19|20)\d{2}/) || [])[0];
            return !y || Math.abs(Number(y) - meta.year) <= 1;
        });
        const chosen = (want.length ? want : matches).slice(0, 2);
        const all = [];
        for (const post of chosen) {
            const html = await getText(post.url, { Referer: SITE + '/' });
            if (!html) continue;
            let dls = postDownloads(html);
            if (isTv) {
                const re = new RegExp('(e|ep|episode)\\s*0*' + Number(episode) + '(?!\\d)', 'i');
                dls = dls.filter((d) => re.test(d.label));
            }
            const streams = await buildStreams(dls, meta, post.title);
            all.push.apply(all, streams);
        }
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
