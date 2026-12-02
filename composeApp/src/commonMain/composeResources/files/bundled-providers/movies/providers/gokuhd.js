// GokuHD (gokuhd.my) — Hindi-dubbed anime series & movies (WordPress).
// Built 2026-12 for Morrow (QuickJS provider runtime).
//
// The on-site search is WAF-blocked (403), so posts are discovered through the
// post-sitemaps. A post groups downloads under headings like
// "Download <Title> S01 {Hindi-English-Japanese} 1080p ...", each followed by
// nexdrive.beer/<id>/ mirror pages. A nexdrive page lists per-episode
// fastdl.beer/embed.php?download=<id> links; that embed page holds
//   var reurl = "https://fastdl.beer/dl.php?link=<video-downloads.googleusercontent.com ..>"
// i.e. a Google-Direct MP4. We return those files after a liveness check.
const PROVIDER = 'GokuHD';
const SITE = 'https://gokuhd.my';
const SITEMAPS = [SITE + '/post-sitemap1.xml', SITE + '/post-sitemap2.xml', SITE + '/post-sitemap3.xml'];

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

function normTitle(s) {
    return decodeHtml(String(s || '')).toLowerCase()
        .replace(/&/g, ' and ').replace(/['’`]/g, '')
        .replace(/[^a-z0-9]+/g, ' ').replace(/\s+/g, ' ').trim();
}

// Strip the trailing release metadata from a GokuHD post slug to recover the show title.
function slugTitle(slug) {
    let s = String(slug || '').toLowerCase();
    s = s.replace(/-(season|s\d|hindi|dual|multi|movie|web-dl|webdl|web|bluray|blu-ray|blu|hdrip|dubbed|uncut|complete|10bit|x264|x265|hevc|\d{3,4}p|part).*$/, '');
    return normTitle(s.replace(/-/g, ' '));
}

function titleMatches(wanted, candidate) {
    const w = normTitle(wanted).replace(/^the /, '');
    const c = String(candidate || '').replace(/^the /, '');
    if (!w || !c) return false;
    return c === w || c.indexOf(w + ' ') === 0 || w.indexOf(c + ' ') === 0;
}

function parseQuality(s) {
    const t = String(s || '').toLowerCase();
    if (/2160p|\b4k\b|uhd/.test(t)) return '2160p';
    if (/1080p/.test(t)) return '1080p';
    if (/720p/.test(t)) return '720p';
    if (/480p/.test(t)) return '480p';
    return 'Unknown';
}

function qualityRank(q) { return { '2160p': 5, '1080p': 4, '720p': 3, '480p': 2, '360p': 1 }[q] || 0; }

function pad2(n) { return String(n).padStart(2, '0'); }

async function checkLink(url, headers) {
    try {
        const res = await httpFetch(url, { headers: Object.assign({ Range: 'bytes=0-1' }, headers || {}) }, CHECK_TIMEOUT_MS);
        if (!res || !(res.status === 200 || res.status === 206)) return 'dead';
        const ct = String((res.headers && res.headers.get && res.headers.get('content-type')) || '').toLowerCase();
        if (/text\/|json|html/.test(ct)) return 'dead';
        return 'ok';
    } catch (e) { return 'unknown'; }
}

async function tmdbTitle(tmdbId, type) {
    const key = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || TMDB_KEY_FALLBACK;
    const kind = type === 'movie' ? 'movie' : 'tv';
    const data = await getJson('https://api.themoviedb.org/3/' + kind + '/' + encodeURIComponent(tmdbId) + '?api_key=' + key, {}, 8000);
    if (!data) return [];
    const names = [data.title, data.name, data.original_title, data.original_name].filter(Boolean);
    return names;
}

// All post slugs from the three sitemaps -> [{url, title}].
async function allPosts() {
    const pages = await Promise.all(SITEMAPS.map((u) => getText(u, { Referer: SITE + '/' }, REQUEST_TIMEOUT_MS)));
    const out = [];
    const seen = {};
    pages.forEach((xml) => {
        const re = /<loc>(https:\/\/gokuhd\.my\/([a-z0-9-]{3,})\/)<\/loc>/gi;
        let m;
        while ((m = re.exec(xml)) !== null) {
            if (seen[m[1]]) continue;
            seen[m[1]] = true;
            out.push({ url: m[1], slug: m[2], title: slugTitle(m[2]) });
        }
    });
    return out;
}

// fastdl.beer/embed.php?download=ID -> the Google-Direct MP4 from `var reurl=".../dl.php?link=<google>"`.
async function resolveFastdl(url) {
    const html = await getText(url, { Referer: 'https://nexdrive.beer/' }, CHECK_TIMEOUT_MS);
    if (!html) return '';
    const m = html.match(/reurl\s*=\s*"https?:\/\/[^"]*?[?&]link=(https?:\/\/[^"&]+)"/i) ||
        html.match(/(https?:\/\/video-downloads\.googleusercontent\.com\/[^"'\\ ]+)/i);
    if (!m) return '';
    let direct = m[1];
    try { direct = decodeURIComponent(direct); } catch (e) {}
    return /^https?:\/\//.test(direct) ? direct : '';
}

// nexdrive page: for series, "-:Episodes: N:-" markers precede each episode's fastdl link(s);
// for movies there are no markers and the page holds the single G-Direct link.
function nexdriveEntries(html) {
    const tokens = [];
    const re = /(-:\s*Episodes?\s*:?\s*(\d+)\s*:-)|href="(https:\/\/fastdl\.beer\/embed\.php\?download=[^"]+)"/gi;
    let m;
    let current = 0;
    const map = {}; // episode -> [fastdl urls]
    const movie = [];
    while ((m = re.exec(html)) !== null) {
        if (m[2]) { current = Number(m[2]); if (!map[current]) map[current] = []; }
        else if (m[3]) { const u = decodeHtml(m[3]); if (current) map[current].push(u); else movie.push(u); }
    }
    return { map, movie };
}

async function episodeStreams(nexUrl, episode, label, referer) {
    const html = await getText(nexUrl, { Referer: referer }, REQUEST_TIMEOUT_MS);
    if (!html) return [];
    const { map, movie } = nexdriveEntries(html);
    let fastdls = episode ? (map[Number(episode)] || []) : [];
    if (!episode) fastdls = movie.concat([].concat.apply([], Object.values(map)));
    fastdls = fastdls.slice(0, 2); // Source mirrors of the same file
    const links = await Promise.all(fastdls.map(resolveFastdl));
    return links.filter((u) => /^https?:\/\//.test(u)).map((u) => ({ url: u, label }));
}

function headingEntries(html) {
    const out = [];
    const re = /<h[2-5][^>]*>([\s\S]*?)<\/h[2-5]>([\s\S]*?)(?=<h[2-5]|$)/gi;
    let m;
    while ((m = re.exec(html)) !== null) {
        const label = stripTags(m[1]);
        if (!/\d{3,4}p|x26[45]|\bweb|blu|hdrip/i.test(label)) continue;
        const nex = [];
        const nre = /href="(https:\/\/nexdrive\.[a-z]+\/[^"]+)"/gi;
        let n;
        while ((n = nre.exec(m[2])) !== null) nex.push(decodeHtml(n[1]));
        if (nex.length) out.push({ label, nex });
    }
    return out;
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const isAnime = mediaType === 'anime';
    const isTv = isAnime || mediaType === 'tv' || mediaType === 'series';
    if (!isTv && mediaType !== 'movie') return [];
    try {
        // Candidate titles to match against sitemap slugs.
        let names = [];
        if (isAnime) {
            const ctx = (typeof globalThis !== 'undefined' && globalThis.MORROW_MEDIA_CONTEXT) || {};
            names = [ctx.animeTitle].concat(ctx.animeTitleAliases || []).filter(Boolean);
            if (ctx.animeEpisode) episode = ctx.animeEpisode;
            if (ctx.animeSeason) season = ctx.animeSeason;
        }
        if (!names.length) names = await tmdbTitle(tmdbId, isTv ? 'tv' : 'movie');
        names = names.filter(Boolean);
        if (!names.length) return [];
        const posts = await allPosts();
        let post = null;
        for (const n of names) {
            post = posts.find((p) => titleMatches(n, p.title));
            if (post) break;
        }
        if (!post) { log('no match for ' + names.join(' / ')); return []; }
        log('post ' + post.url);
        const html = await getText(post.url, { Referer: SITE + '/' });
        if (!html) return [];
        let headings = headingEntries(html);
        if (isTv) {
            const seasonRe = new RegExp('\\bs0*' + Number(season) + '\\b|season\\s*0*' + Number(season) + '\\b', 'i');
            const seasoned = headings.filter((h) => seasonRe.test(h.label));
            if (seasoned.length) headings = seasoned;
        }
        // Prefer higher quality first, take up to 2 quality tiers.
        headings.sort((a, b) => qualityRank(parseQuality(b.label)) - qualityRank(parseQuality(a.label)));
        headings = headings.slice(0, 2);
        const groups = await Promise.all(headings.map((h) => episodeStreams(h.nex[0], isTv ? Number(episode) : 0, h.label, post.url)));
        const cands = [].concat.apply([], groups);
        const seen = {};
        const uniq = cands.filter((c) => !seen[c.url] && (seen[c.url] = true));
        const checks = await Promise.all(uniq.map((c) => checkLink(c.url, {})));
        const out = [];
        uniq.forEach((c, i) => {
            if (checks[i] === 'dead') return;
            const quality = parseQuality(c.label);
            const epTag = isTv ? ' S' + pad2(season) + 'E' + pad2(episode) : '';
            out.push({
                name: PROVIDER + ' | ' + (quality !== 'Unknown' ? quality : 'Auto') + ' | G-Direct',
                title: [stripTags(c.label).replace(/^Download\s+/i, '') + epTag, [quality !== 'Unknown' ? quality : '', checks[i] === 'ok' ? '✅ checked' : '⚠️ unverified', 'Google Direct'].filter(Boolean).join(' | ')].join('\n'),
                url: c.url,
                type: 'mp4',
                quality: quality !== 'Unknown' ? quality : 'Auto',
                language: /hindi/i.test(c.label) ? 'hi' : undefined,
                provider: PROVIDER,
                headers: { 'User-Agent': UA }
            });
        });
        out.sort((a, b) => qualityRank(b.quality) - qualityRank(a.quality));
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
