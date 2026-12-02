// Bingr 1.0.0 (2026-12) — bingr.st. Bingr's player is its own embed site vidly.pro (the "API"
// link in its footer). The embed page server-renders a session token plus a "sealed" payload
// (v1.<base64url nonce|ciphertext>, a small xorshift stream cipher keyed by a constant in the
// player bundle) with the first server's streams; /api/sources?kind=..&provider=..&t=<token>
// returns the same sealed format for every other server (Edge, Prism, Flux, Nimbus, Comet,
// Citadel, Ember). Streams are plain HLS that play without extra headers.
const VIDLY_BASE = 'https://vidly.pro';
const VIDLY_SEAL_KEY = 'vY7#qL2!mZ9@wK4$';
const VIDLY_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

const VIDLY_LANGS = {
    english: 'en', original: 'und', hindi: 'hi', tamil: 'ta', telugu: 'te', french: 'fr', german: 'de', spanish: 'es',
    latino: 'es', italian: 'it', portuguese: 'pt', russian: 'ru', ukr: 'uk', ukrainian: 'uk', arabic: 'ar',
    turkish: 'tr', japanese: 'ja', korean: 'ko', chinese: 'zh', indonesian: 'id', polish: 'pl', bengali: 'bn'
};

async function vidlyFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, Object.assign({ timeoutMs: timeoutMs }, options || {})),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('Vidly request timed out')), timeoutMs); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function vidlyUtf8(bytes) {
    let out = '';
    for (let i = 0; i < bytes.length;) {
        const b = bytes[i++];
        let cp;
        if (b < 0x80) cp = b;
        else if (b < 0xE0) cp = ((b & 0x1F) << 6) | (bytes[i++] & 0x3F);
        else if (b < 0xF0) cp = ((b & 0x0F) << 12) | ((bytes[i++] & 0x3F) << 6) | (bytes[i++] & 0x3F);
        else cp = ((b & 0x07) << 18) | ((bytes[i++] & 0x3F) << 12) | ((bytes[i++] & 0x3F) << 6) | (bytes[i++] & 0x3F);
        if (cp > 0xFFFF) { cp -= 0x10000; out += String.fromCharCode(0xD800 + (cp >> 10), 0xDC00 + (cp & 0x3FF)); }
        else out += String.fromCharCode(cp);
    }
    return out;
}

// Port of the player's unseal(): FNV-seeded 4-word state, keystream XOR, JSON payload.
function vidlyUnseal(payload) {
    const text = String(payload || '').trim();
    if (!text.startsWith('v1.')) throw new Error('Vidly: not a sealed payload');
    const raw = atob(text.slice(3).replace(/-/g, '+').replace(/_/g, '/'));
    const all = new Uint8Array(raw.length);
    for (let i = 0; i < raw.length; i++) all[i] = raw.charCodeAt(i);
    const nonce = all.subarray(0, 12);
    const data = all.slice(12);
    const state = [];
    for (let n = 0; n < 4; n++) {
        let h = (0x811c9dc5 ^ Math.imul(0x9e3779b9, n)) >>> 0;
        for (let i = 0; i < VIDLY_SEAL_KEY.length; i++) h = Math.imul(h ^ VIDLY_SEAL_KEY.charCodeAt(i), 0x1000193) >>> 0;
        for (let i = 0; i < nonce.length; i++) h = Math.imul(h ^ nonce[i], 0x1000193) >>> 0;
        state.push(h);
    }
    let [a, b, c, d] = state;
    let word = 0;
    for (let i = 0; i < data.length; i++) {
        if ((i & 3) === 0) {
            c >>>= 0; d >>>= 0;
            let t = ((a >>>= 0) + (b >>>= 0)) | 0;
            a = b ^ (b >>> 9);
            b = (c + (c << 3)) | 0;
            c = ((c << 21) | (c >>> 11));
            d = (d + 1) | 0;
            t = (t + d) | 0;
            c = (c + t) | 0;
            word = t >>> 0;
        }
        data[i] ^= (word >>> ((i & 3) * 8)) & 255;
    }
    return JSON.parse(vidlyUtf8(data));
}

function vidlyLanguage(label) {
    const key = String(label || '').toLowerCase().replace(/\s*sub$/, '').trim();
    if (!key) return 'und';
    if (/\bsub\b/i.test(String(label))) return 'und'; // "<Lang> sub": original audio with burned/added subs
    return VIDLY_LANGS[key] || 'und';
}

function vidlyQuality(value) {
    const match = String(value || '').match(/(2160|1440|1080|720|480|360)p?/i);
    return match ? match[1] + 'p' : (/4k/i.test(String(value)) ? '2160p' : 'Auto');
}

async function vidlyAlive(stream) {
    try {
        if (stream.type === 'mp4') {
            const response = await vidlyFetch(stream.url, { headers: { 'User-Agent': VIDLY_UA, Range: 'bytes=0-1' } }, 8000);
            return response.status === 200 || response.status === 206;
        }
        const response = await vidlyFetch(stream.url, { headers: { 'User-Agent': VIDLY_UA } }, 8000);
        if (!response.ok) return false;
        return (await response.text()).replace(/^\uFEFF/, '').trimStart().startsWith('#EXTM3U');
    } catch (_) { return false; }
}

async function getStreams(id, mediaType, season, episode) {
    const kind = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const tmdbId = String(id || '').replace(/^tmdb:/, '');
    if (!kind || !/^\d+$/.test(tmdbId)) return [];
    season = Number(season); episode = Number(episode);
    if (kind === 'tv' && (!(season >= 1) || !(episode >= 1))) return [];

    try {
        const path = kind === 'movie' ? '/movie/' + tmdbId : '/tv/' + tmdbId + '/' + season + '/' + episode;
        const pageResponse = await vidlyFetch(VIDLY_BASE + path, { headers: { 'User-Agent': VIDLY_UA, Accept: 'text/html' } }, 12000);
        if (!pageResponse.ok) return [];
        const html = await pageResponse.text();
        const tokenMatch = html.match(/\\"token\\":\\"([^"\\]+)/);
        const sealedMatch = html.match(/\\"sealed\\":\\"(v1\.[A-Za-z0-9_-]+)/);
        if (!tokenMatch || !sealedMatch) return [];
        const token = tokenMatch[1];
        const initial = vidlyUnseal(sealedMatch[1]);
        const titleMatch = html.match(/\\"title\\":\\"([^"\\]+)/);
        const yearMatch = html.match(/\\"year\\":\\?"?(\d{4})/);
        const baseTitle = (titleMatch ? titleMatch[1] + (yearMatch ? ' (' + yearMatch[1] + ')' : '') : 'TMDB ' + tmdbId)
            + (kind === 'tv' ? ' · S' + String(season).padStart(2, '0') + 'E' + String(episode).padStart(2, '0') : '');

        const servers = Array.isArray(initial.servers) ? initial.servers : [];
        const firstId = initial.provider && initial.provider.id;
        const perServer = await Promise.all(servers.map(async server => {
            if (server.id === firstId) return { server, streams: initial.streams || [] };
            const params = 'kind=' + kind + '&provider=' + encodeURIComponent(server.id) + '&t=' + encodeURIComponent(token)
                + '&tmdb=' + tmdbId + (kind === 'tv' ? '&s=' + season + '&e=' + episode : '');
            try {
                const response = await vidlyFetch(VIDLY_BASE + '/api/sources?' + params, { headers: { 'User-Agent': VIDLY_UA, Referer: VIDLY_BASE + path } }, 15000);
                if (!response.ok) return { server, streams: [] };
                const body = vidlyUnseal(await response.text());
                return { server, streams: Array.isArray(body.streams) ? body.streams : [] };
            } catch (_) { return { server, streams: [] }; }
        }));

        const seen = new Set();
        const candidates = [];
        for (const entry of perServer) {
            for (const item of entry.streams) {
                const url = String(item && item.url || '');
                if (!/^https?:\/\//i.test(url) || seen.has(url)) continue;
                seen.add(url);
                const type = item.type === 'mp4' || /\.mp4(\?|$)/i.test(url) ? 'mp4' : 'm3u8';
                const serverLabel = String(entry.server.label || entry.server.id);
                const rawLabel = String(item.label || '');
                const label = item.language ? item.language + ' · ' + vidlyQuality(item.quality) : (rawLabel.indexOf(serverLabel) === 0 ? '' : rawLabel);
                const subtitles = (Array.isArray(item.subtitles) ? item.subtitles : [])
                    .filter(track => track && /^https?:\/\//i.test(String(track.url || '')))
                    .map(track => ({ url: track.url, language: track.lang || 'und', name: track.label || track.lang || 'Subtitle' }));
                candidates.push({
                    name: 'Bingr · ' + serverLabel + (label ? ' · ' + label : ''),
                    title: baseTitle,
                    url,
                    quality: vidlyQuality(item.quality),
                    type,
                    language: vidlyLanguage(item.language),
                    subtitles,
                    provider: 'Bingr'
                });
            }
        }
        const alive = await Promise.all(candidates.map(vidlyAlive));
        return candidates.filter((_, i) => alive[i]);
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
