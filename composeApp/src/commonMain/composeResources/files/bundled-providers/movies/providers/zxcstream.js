// ZXCStream 1.0.0 (2026-12) — 1embed.lol, the ZXC player used by freekz.to.
// Flow (same as the site's own client): POST /api/shield (small hash, no captcha) gives a
// session guard token; POST /api/sources/<sig> per server (EXPO, NEON, AZURE 4K, MUXE, MOB,
// SPIDER) with the site's request signature. Streams are HLS behind the site's /api/v proxy,
// which needs the guard token (?st= plus header) and the player's Origin/Referer.
const ZXC_BASE = 'https://1embed.lol';
const ZXC_SALT = 'nf_src_2026_v4_9xK7mP2q';
const ZXC_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const ZXC_SERVERS = [
    { key: 's6', label: 'EXPO' }, { key: 's2', label: 'NEON' }, { key: 's1', label: 'AZURE 4K' },
    { key: 's4', label: 'MUXE' }, { key: 's5', label: 'MOB' }, { key: 's3', label: 'SPIDER' }
];

async function zxcFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, options),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('ZXC request timed out')), timeoutMs || 10000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function zxcFnv(value) {
    let h = 0x811c9dc5; const s = String(value);
    for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 0x1000193); }
    return h | 0;
}

// JS twin of the site's tiny "nut_hash" (the site ships the same fallback in plain JS).
function zxcNut(a, b, c, d) {
    let i = a ^ b;
    i = Math.imul(i, 0x5bd1e995) ^ (c << 16);
    i = (i + d) | 0;
    i = (i >>> 13) | (i << 19);
    return Math.imul(i, 0x1b873593) | 0;
}

function zxcStamp(seed, slot, nowMs) {
    const ts = Math.floor(nowMs / 1000);
    return { token: (zxcNut(ts, zxcFnv(seed), slot, 0x7a3c9e1f) >>> 0).toString(16).padStart(8, '0'), ts, s: slot };
}

function zxcHash(text) {
    let a = 0x811c9dc5, b = 0x9e3779b9;
    for (let i = 0; i < text.length; i++) {
        const c = text.charCodeAt(i);
        a ^= c; a = Math.imul(a, 0x1000193);
        b ^= c + (255 & i); b = Math.imul(b, 0x85ebca6b);
    }
    return (a >>> 0).toString(16).padStart(8, '0') + (b >>> 0).toString(16).padStart(8, '0');
}

// XOR with the per-request key, then base64url (what the site sends as "p").
function zxcB64Url(text, key) {
    let x = '';
    for (let i = 0; i < text.length; i++) x += String.fromCharCode(text.charCodeAt(i) ^ key.charCodeAt(i % key.length));
    return btoa(x).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function zxcQuality(height, width) {
    const h = Number(height) || 0, w = Number(width) || 0;
    if (h >= 1500 || w >= 3200) return '2160p';
    if (h >= 1000 || w >= 1800) return '1080p';
    if (h >= 700 || w >= 1200) return '720p';
    if (h >= 470 || w >= 800) return '480p';
    return h > 0 ? h + 'p' : '';
}

// Reads a playlist: master -> best RESOLUTION + audio languages; media -> total duration.
function zxcInspect(text) {
    const out = { master: /#EXT-X-STREAM-INF/i.test(text), width: 0, height: 0, audio: [], duration: 0 };
    for (const m of text.matchAll(/RESOLUTION=(\d+)x(\d+)/gi)) {
        if (Number(m[2]) > out.height) { out.width = Number(m[1]); out.height = Number(m[2]); }
    }
    for (const m of text.matchAll(/#EXT-X-MEDIA:[^\n]*TYPE=AUDIO[^\n]*/gi)) {
        const lang = (m[0].match(/LANGUAGE="([^"]*)"/i) || [])[1] || '';
        const name = (m[0].match(/NAME="([^"]*)"/i) || [])[1] || '';
        out.audio.push((name || lang).trim());
    }
    for (const m of text.matchAll(/#EXTINF:([\d.]+)/g)) out.duration += Number(m[1]);
    return out;
}

async function zxcGuard(headers) {
    const st = zxcStamp('zxc-shield', 7, Date.now());
    const res = await zxcFetch(ZXC_BASE + '/api/shield', {
        method: 'POST', headers: Object.assign({}, headers, { 'Content-Type': 'application/json' }),
        body: JSON.stringify({ t: st.token, ts: st.ts, s: st.s })
    }, 8000);
    if (!res.ok) return '';
    const body = await res.json();
    return body && body.ok && typeof body.guardToken === 'string' ? body.guardToken : '';
}

async function zxcServer(server, ctx) {
    const now = Date.now();
    const nonce = Math.random().toString(36).slice(2, 12);
    const stamp = zxcStamp(ctx.id, Number(server.key.slice(1)), now);
    const payload = { m: ctx.id, t: ctx.type, k: server.key };
    if (ctx.type === 'tv') { payload.s = ctx.season; payload.e = ctx.episode; }
    payload.ts = now; payload.n = nonce; payload.wt = stamp.token; payload.wts = stamp.ts;
    const p = zxcB64Url(JSON.stringify(payload), ZXC_SALT + ':' + now);
    const sigId = zxcHash(ctx.id + ':' + server.key + ':' + now + ':' + nonce + ':' + stamp.token + ':' + ZXC_SALT);
    const sig = zxcHash(sigId + '|' + p + '|' + now + '|' + ZXC_SALT);
    const client = zxcHash('hdr|' + sigId + '|' + sig + '|' + ZXC_SALT);
    const res = await zxcFetch(ZXC_BASE + '/api/sources/' + sigId, {
        method: 'POST',
        headers: Object.assign({}, ctx.headers, { 'Content-Type': 'application/json', Accept: 'application/json', 'x-zxc-client': client }),
        body: JSON.stringify({ p, ts: now, sig })
    }, 14000);
    if (!res.ok) return [];
    const text = await res.text();
    const streams = [];
    for (const line of text.split('\n')) {
        if (!line.trim()) continue;
        try {
            const j = JSON.parse(line);
            if (Array.isArray(j.streams)) streams.push(...j.streams);
            else if (j.type === 'stream' && j.stream) streams.push(j.stream);
        } catch (_) { }
    }
    return streams.map(s => Object.assign({ server: server.label }, s));
}

function zxcAbs(url, guard) {
    if (!url) return '';
    let abs = /^https?:\/\//i.test(url) ? url : ZXC_BASE + (url.startsWith('/') ? '' : '/') + url;
    if (abs.startsWith(ZXC_BASE + '/api/v') && !/[?&]st=/.test(abs)) abs += (abs.includes('?') ? '&' : '?') + 'st=' + encodeURIComponent(guard);
    return abs;
}

async function getStreams(id, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const tmdb = String(id || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(tmdb)) return [];
    const s = Number(season) || 1, e = Number(episode) || 1;
    const referer = ZXC_BASE + (type === 'tv' ? '/tv/' + tmdb + '/' + s + '/' + e : '/movie/' + tmdb);
    const baseHeaders = { 'User-Agent': ZXC_UA, Origin: ZXC_BASE, Referer: referer };
    try {
        const guard = await zxcGuard(baseHeaders);
        if (!guard) return [];
        const headers = Object.assign({}, baseHeaders, { 'x-zxc-guard': guard });
        const ctx = { id: tmdb, type, season: s, episode: e, headers };
        const subsUrl = ZXC_BASE + '/api/subtitles?id=' + tmdb + (type === 'tv' ? '&type=tv&season=' + s + '&episode=' + e : '&type=movie');
        const [lists, subsBody] = await Promise.all([
            Promise.all(ZXC_SERVERS.map(server => zxcServer(server, ctx).catch(() => []))),
            zxcFetch(subsUrl, { headers }, 6000).then(r => r.ok ? r.json() : null).catch(() => null)
        ]);
        const seenSub = new Set();
        const subtitles = (subsBody && Array.isArray(subsBody.subtitles) ? subsBody.subtitles : []).filter(t => {
            const k = String(t.label || t.lang || '').toLowerCase();
            if (!t.url || seenSub.has(k)) return false;
            seenSub.add(k); return true;
        }).map(t => ({ url: zxcAbs(t.url, guard), language: t.lang || 'und', name: t.label || t.lang || 'Subtitle', headers }));
        const seenUrl = new Set();
        const candidates = [].concat(...lists).filter(st => {
            const u = st.workerProxyUrl || st.url;
            if (!u || seenUrl.has(u) || String(st.format || 'm3u8').toLowerCase() !== 'm3u8') return false;
            seenUrl.add(u); return true;
        });
        const checked = await Promise.all(candidates.map(async st => {
            const url = zxcAbs(st.workerProxyUrl || st.url, guard);
            try {
                const res = await zxcFetch(url, { headers }, 8000);
                if (!res.ok) return null;
                const text = (await res.text()).replace(/^﻿/, '').trimStart();
                if (!text.startsWith('#EXTM3U')) return null;
                const info = zxcInspect(text);
                // A media playlist (no variants) must be long enough to be the full title.
                if (!info.master && info.duration > 0 && info.duration < (type === 'tv' ? 600 : 2400)) return null;
                const quality = zxcQuality(info.height || st.resolution, info.width) || (st.resolution ? st.resolution + 'p' : 'Auto');
                const langs = Array.from(new Set(info.audio.map(a => a.replace(/^\d+\.\s*/, ''))));
                const audio = langs.length > 1 ? ' · Audio: ' + langs.join(', ') : '';
                const sameServer = candidates.filter(c => c.server === st.server);
                const nth = sameServer.length > 1 ? ' #' + (sameServer.indexOf(st) + 1) : '';
                return {
                    name: 'ZXCStream · ' + st.server + nth + ' · ' + quality,
                    title: (type === 'tv' ? 'S' + s + ' E' + e + ' · ' : '') + quality + (quality === '2160p' ? ' (4K)' : '') + audio,
                    url, quality, type: 'm3u8', headers, subtitles, provider: 'ZXCStream', language: 'und'
                };
            } catch (_) { return null; }
        }));
        const order = { '2160p': 0, '1080p': 1, '720p': 2, '480p': 3 };
        return checked.filter(Boolean).sort((a, b) => (order[a.quality] ?? 9) - (order[b.quality] ?? 9));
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
