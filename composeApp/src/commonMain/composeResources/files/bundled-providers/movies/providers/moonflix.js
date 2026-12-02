// Moonflix 1.0.0 (2026-12) — the primary ("Orion") source of player.moonflix.website (moonflix.website).
// The player asks vidb-02at.onrender.com/api/stream?tmdb=<id>&type=movie (or &s=&e= for TV) and
// plays the returned HLS from *.rousav.tech (filmu.in streams: multi-audio, embedded subtitles).
const MOON_API = 'https://vidb-02at.onrender.com/api/stream';
const MOON_REFERER = 'https://embed.filmu.in/';
const MOON_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

async function moonFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, options),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('Moonflix request timed out')), timeoutMs || 10000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function moonQuality(width, height) {
    const w = Number(width) || 0, h = Number(height) || 0;
    if (w >= 3200 || h >= 1500) return '2160p';
    if (w >= 1800 || h >= 1000) return '1080p';
    if (w >= 1200 || h >= 700) return '720p';
    if (w >= 800 || h >= 470) return '480p';
    return h ? h + 'p' : '';
}

function moonInspect(text) {
    const out = { width: 0, height: 0, audio: [], subs: 0, duration: 0, master: /#EXT-X-STREAM-INF/i.test(text) };
    for (const m of text.matchAll(/RESOLUTION=(\d+)x(\d+)/gi)) {
        if (Number(m[2]) > out.height) { out.width = Number(m[1]); out.height = Number(m[2]); }
    }
    for (const m of text.matchAll(/#EXT-X-MEDIA:[^\n]*/gi)) {
        if (/TYPE=AUDIO/i.test(m[0])) {
            const name = ((m[0].match(/NAME="([^"]*)"/i) || [])[1] || (m[0].match(/LANGUAGE="([^"]*)"/i) || [])[1] || '').replace(/^\d+\.\s*/, '').trim();
            if (name) out.audio.push(name);
        } else if (/TYPE=SUBTITLES/i.test(m[0])) out.subs++;
    }
    for (const m of text.matchAll(/#EXTINF:([\d.]+)/g)) out.duration += Number(m[1]);
    return out;
}

async function getStreams(id, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const tmdb = String(id || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(tmdb)) return [];
    const s = Number(season), e = Number(episode);
    if (type === 'tv' && (!(s >= 1) || !(e >= 1))) return [];
    try {
        const q = 'tmdb=' + tmdb + (type === 'tv' ? '&s=' + s + '&e=' + e : '&type=movie');
        // onrender.com instances can be slow to wake; give the API a little longer than the CDN.
        const res = await moonFetch(MOON_API + '?' + q, { headers: { 'User-Agent': MOON_UA, Accept: 'application/json', Origin: 'https://player.moonflix.website', Referer: 'https://player.moonflix.website/' } }, 15000);
        if (!res.ok) return [];
        const data = await res.json();
        if (!data || data.available === false || (data.type && data.type !== type)) return [];
        const sources = (Array.isArray(data.sources) ? data.sources : []).filter(x => x && /^https?:\/\//i.test(String(x.url || '')));
        const headers = { 'User-Agent': MOON_UA, Referer: MOON_REFERER, Origin: MOON_REFERER.replace(/\/$/, '') };
        const streams = await Promise.all(sources.map(async src => {
            try {
                const pl = await moonFetch(src.url, { headers }, 8000);
                if (!pl.ok) return null;
                const text = (await pl.text()).replace(/^﻿/, '').trimStart();
                if (!text.startsWith('#EXTM3U')) return null;
                const info = moonInspect(text);
                if (!info.master && info.duration > 0 && info.duration < (type === 'tv' ? 600 : 2400)) return null;
                const quality = moonQuality(info.width, info.height) || (/^\d{3,4}p$/i.test(src.quality || '') ? src.quality : 'Auto');
                const audio = Array.from(new Set(info.audio));
                const details = [quality + (quality === '2160p' ? ' (4K)' : ''), audio.length ? 'Audio: ' + audio.join(', ') : '', info.subs ? info.subs + ' subtitle tracks (in stream)' : ''].filter(Boolean).join(' · ');
                return {
                    name: 'Moonflix · Orion · ' + quality,
                    title: (type === 'tv' ? 'S' + s + ' E' + e + ' · ' : '') + details,
                    url: src.url, quality, type: 'm3u8', headers, language: 'und', provider: 'Moonflix'
                };
            } catch (_) { return null; }
        }));
        return streams.filter(Boolean);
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
