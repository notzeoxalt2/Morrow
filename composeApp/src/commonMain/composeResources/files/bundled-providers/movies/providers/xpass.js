// XPass 1.0.0 (2026-12) — play.xpass.top TMDB embed player (JW Player front end).
// The embed page carries a signed dataUrl; its response is AES-GCM sealed with
// key = SHA-256("spv3-data-response|<build>|<path>|<token>"). The plain result lists
// servers, each with a playlist.json holding the real HLS/MP4 file. Subtitles come
// from sub.1x2.space. The "VRK" server is vidrock (already its own Morrow provider).
const XP_SITE = 'https://play.xpass.top';
const XP_SUBS = 'https://sub.1x2.space';
const XP_CHECK_BUDGET_MS = 9000;
const XP_BUILD = 'spv3-build-1787821613-50e5fc97c9dce367';
const XP_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const XP_SKIP = /^VRK\b/i;
// The site plays these with no Referer at all.
const XP_NO_REFERER_HOSTS = /(^|\.)hakunaymatata\.com$/i;
// These hosts serve segments as redirects to image CDNs (PNG-wrapped TS) that the site's
// service worker unwraps; a native player can't, and the signed redirects often 403.
const XP_SW_HOSTS = /^(gle|tik|tok)\d*\.1x2\.space$/i;

async function xpFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, Object.assign({ timeoutMs: timeoutMs || 10000 }, options || {})),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('XPass request timed out')), timeoutMs || 10000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function xpB64Bytes(text) {
    let s = String(text).trim().replace(/-/g, '+').replace(/_/g, '/');
    while (s.length % 4) s += '=';
    const bin = atob(s);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
}

async function xpOpen(dataUrl, sealed) {
    const parsed = new URL(dataUrl, XP_SITE);
    const token = parsed.searchParams.get('token') || '';
    const parts = token.split('.');
    if (parts.length !== 2 || !/^[0-9a-f]{64}$/.test(parts[1])) return null;
    const material = 'spv3-data-response|' + XP_BUILD + '|' + parsed.pathname + '|' + token;
    const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(material));
    const key = await crypto.subtle.importKey('raw', digest, { name: 'AES-GCM' }, false, ['decrypt']);
    const data = xpB64Bytes(sealed);
    if (data.length < 28) return null;
    const plain = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: data.slice(0, 12) }, key, data.slice(12));
    return JSON.parse(new TextDecoder().decode(plain));
}

// The site answers bursts with HTTP 429: wait (max 4 s) and retry once.
async function xpGet(url, headers, timeoutMs) {
    for (let attempt = 0; attempt < 2; attempt++) {
        const response = await xpFetch(url, { headers }, timeoutMs);
        if (response.status !== 429 || attempt === 1) return response;
        const wait = Math.min(Math.max(Number(response.headers.get('retry-after')) || 2, 1), 4);
        await new Promise(resolve => setTimeout(resolve, wait * 1000));
    }
    return null;
}

async function xpPool(items, limit, worker) {
    const results = new Array(items.length);
    let next = 0;
    async function lane() {
        while (next < items.length) {
            const index = next++;
            results[index] = await worker(items[index]);
        }
    }
    await Promise.all(Array.from({ length: Math.min(limit, items.length) }, lane));
    return results;
}

function xpHost(url) {
    try { return new URL(url).hostname; } catch (_) { return ''; }
}

function xpMediaHeaders(url) {
    if (XP_NO_REFERER_HOSTS.test(xpHost(url))) return { 'User-Agent': XP_UA };
    return { 'User-Agent': XP_UA, Referer: XP_SITE + '/', Origin: XP_SITE };
}

// HLS liveness: master -> first variant -> first segment. A segment that answers with an
// HTML/JSON error page or an image (disguised media a native player can't read) counts as dead.
async function xpHlsAlive(url, headers) {
    let response = await xpFetch(url, { headers }, 7000);
    if (!response.ok) return false;
    let base = response.url || url;
    let text = (await response.text()).replace(/^﻿/, '').trimStart();
    if (!text.startsWith('#EXTM3U')) return false;
    const firstUri = (body) => {
        const lines = body.split(/\r?\n/).map(l => l.trim());
        for (let i = 0; i < lines.length; i++) {
            if (lines[i].startsWith('#EXT-X-STREAM-INF')) {
                for (let j = i + 1; j < lines.length; j++) if (lines[j] && !lines[j].startsWith('#')) return { variant: true, uri: lines[j] };
            }
        }
        const seg = lines.find(l => l && !l.startsWith('#'));
        return seg ? { variant: false, uri: seg } : null;
    };
    let next = firstUri(text);
    if (next && next.variant) {
        const variantUrl = new URL(next.uri, base).href;
        response = await xpFetch(variantUrl, { headers }, 7000);
        if (!response.ok) return false;
        base = response.url || variantUrl;
        text = (await response.text()).replace(/^﻿/, '').trimStart();
        if (!text.startsWith('#EXTM3U')) return false;
        next = firstUri(text);
    }
    if (!next) return false;
    let segment;
    try {
        segment = await xpFetch(new URL(next.uri, base).href, { headers: Object.assign({ Range: 'bytes=0-1023' }, headers) }, 6000);
    } catch (_) {
        return false;
    }
    if (segment.status !== 200 && segment.status !== 206) return false;
    const type = String(segment.headers.get('content-type') || '').toLowerCase();
    if (!/text|json|^image\//.test(type)) return true;
    // Some CDNs label TS segments text/html; judge by the first bytes instead of the label.
    const head = (await segment.text()).slice(0, 16);
    return !/^\s*[<{\[]/.test(head) && !/^�PNG|^PNG|^GIF8|JFIF/.test(head);
}

// Drop dead links: HLS must answer with a playlist, MP4 with media bytes.
async function xpAlive(file, kind, headers) {
    try {
        if (kind === 'mp4') {
            const response = await xpFetch(file, { headers: Object.assign({ Range: 'bytes=0-1' }, headers) }, 8000);
            const type = String(response.headers.get('content-type') || '').toLowerCase();
            return (response.status === 206 || response.status === 200) && !/text\/html|json/.test(type);
        }
        return await xpHlsAlive(file, headers);
    } catch (_) { return false; }
}

async function xpSubtitles(suburl) {
    if (!suburl) return [];
    try {
        const response = await xpFetch(suburl, { headers: { 'User-Agent': XP_UA, Referer: XP_SITE + '/' } }, 6000);
        if (!response.ok) return [];
        const list = await response.json();
        return (Array.isArray(list) ? list : []).filter(t => t && typeof t.url === 'string' && t.url)
            .map(t => ({ url: /^https?:\/\//.test(t.url) ? t.url : XP_SUBS + t.url, language: t.language || 'und', name: t.display || t.label || t.language || 'Subtitle' }));
    } catch (_) { return []; }
}

function xpQuality(label) {
    const m = String(label || '').match(/(2160|1440|1080|720|480|360)p/i);
    return m ? m[1] + 'p' : 'Auto';
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(id)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && (!Number.isInteger(season) || season < 1 || !Number.isInteger(episode) || episode < 1)) return [];

    const embedUrl = XP_SITE + '/e/' + (type === 'movie' ? 'movie/' + id : 'tv/' + id + '/' + season + '/' + episode);
    const pageHeaders = { 'User-Agent': XP_UA, Referer: embedUrl };
    try {
        const pageResponse = await xpGet(embedUrl, { 'User-Agent': XP_UA }, 10000);
        if (!pageResponse || !pageResponse.ok) return [];
        const html = await pageResponse.text();
        const dataUrl = (html.match(/var\s+dataUrl\s*=\s*"([^"]+)"/) || [])[1];
        if (!dataUrl) return [];
        const suburl = (html.match(/var\s+suburl\s*=\s*"([^"]+)"/) || [])[1] || '';
        const pageTitle = ((html.match(/<title>([^<]*)<\/title>/) || [])[1] || '').trim();

        const [sealedResponse, subtitles] = await Promise.all([
            xpGet(XP_SITE + dataUrl, pageHeaders, 10000),
            xpSubtitles(suburl)
        ]);
        if (!sealedResponse || !sealedResponse.ok) return [];
        const servers = await xpOpen(dataUrl, await sealedResponse.text());
        if (!Array.isArray(servers)) return [];

        const wanted = servers.filter(s => s && typeof s.url === 'string' && !XP_SKIP.test(String(s.name || '')));
        // Each source's liveness check starts as soon as its playlist arrives and must finish
        // within the overall budget; xpass itself only sees the (pooled) playlist requests.
        const started = Date.now();
        const pending = [];
        const check = (s) => {
            const budget = Math.max(1500, XP_CHECK_BUDGET_MS - (Date.now() - started));
            let timer;
            return Promise.race([
                xpAlive(s.file, s.kind, xpMediaHeaders(s.file)),
                new Promise(resolve => { timer = setTimeout(() => resolve(false), budget); })
            ]).then(ok => { clearTimeout(timer); return ok ? s : null; });
        };
        await xpPool(wanted, 6, async server => {
            try {
                const response = await xpGet(new URL(server.url, XP_SITE).href, pageHeaders, 5000);
                if (!response || !response.ok) return [];
                const text = await response.text();
                if (!/^\s*[\[{]/.test(text)) return [];
                const body = JSON.parse(text);
                const playlist = Array.isArray(body) ? body : body.playlist;
                const items = Array.isArray(playlist) ? playlist : [];
                for (const item of items) {
                    const sources = Array.isArray(item && item.sources) ? item.sources : [item];
                    const tracks = (Array.isArray(item && item.tracks) ? item.tracks : [])
                        .filter(t => t && /^https?:\/\//.test(String(t.file || '')) && (!t.kind || t.kind === 'captions' || t.kind === 'subtitles'))
                        .map(t => ({ url: t.file, language: t.language || t.label || 'und', name: t.label || t.language || 'Subtitle' }));
                    for (const source of sources) {
                        const file = source && typeof source.file === 'string' ? source.file : '';
                        if (!/^https?:\/\//i.test(file) || XP_SW_HOSTS.test(xpHost(file))) continue;
                        // cf-master playlists need per-segment key rewriting done by the site's JS; a native player can't do that.
                        if (/cf-master[^?]*\.txt\?/.test(file) && /[?&]kx=/.test(file)) continue;
                        const kind = source.type === 'mp4' || /\.mp4(\?|$)/i.test(file) ? 'mp4' : 'hls';
                        pending.push(check({ server: String(server.name || source.label || 'Server'), file, kind, label: source.label || server.name, tracks }));
                    }
                }
            } catch (_) { /* skip this server */ }
        });
        const checked = await Promise.all(pending);
        return checked.filter(Boolean).map(s => ({
            name: 'XPass · ' + s.server,
            title: [pageTitle || null, xpQuality(s.label), s.kind === 'mp4' ? 'MP4' : 'HLS'].filter(Boolean).join(' · '),
            url: s.file,
            quality: xpQuality(s.label),
            type: s.kind === 'mp4' ? 'mp4' : 'm3u8',
            headers: xpMediaHeaders(s.file),
            subtitles: s.tracks.length ? s.tracks.concat(subtitles) : subtitles,
            provider: 'XPass'
        }));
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
