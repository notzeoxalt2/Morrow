// Punkflix 1.0.0 (2026-12) — punkflix.net, the "Jennifer 4K" source of the Cinezo/VidQueen/VidGold
// player family (player.cinezo.live; used by cinezo.st, arrowtv.net, 111flix.net, sweetfox.st).
// One JSON per title: /movie/<tmdb>.json or /tv/<tmdb>/<s>/<e>.json with an HLS master
// (multi-audio, often Hindi + English), the original file as a remux URL, and VTT subtitles.
// The API and CDN only answer requests carrying the player's Origin/Referer.
const PUNK_API = 'https://punkflix.net';
const PUNK_PLAYER = 'https://player.cinezo.live';
const PUNK_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const PUNK_LANGS = { hin: 'Hindi', hi: 'Hindi', eng: 'English', en: 'English', tam: 'Tamil', tel: 'Telugu', mal: 'Malayalam', kan: 'Kannada', ben: 'Bengali', jpn: 'Japanese', kor: 'Korean', spa: 'Spanish', fre: 'French', fra: 'French', ger: 'German', deu: 'German', ita: 'Italian', rus: 'Russian', chi: 'Chinese', zho: 'Chinese' };

async function punkFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, options),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('Punkflix request timed out')), timeoutMs || 10000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function punkQuality(resolution) {
    const m = String(resolution || '').match(/(\d+)\s*x\s*(\d+)/);
    if (!m) return 'Auto';
    const w = Number(m[1]), h = Number(m[2]);
    if (w >= 3200 || h >= 1500) return '2160p';
    if (w >= 1800 || h >= 1000) return '1080p';
    if (w >= 1200 || h >= 700) return '720p';
    if (w >= 800 || h >= 470) return '480p';
    return h + 'p';
}

function punkLangName(code) {
    const c = String(code || '').toLowerCase();
    return PUNK_LANGS[c] || (c && c !== 'und' ? c.toUpperCase() : '');
}

async function getStreams(id, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const tmdb = String(id || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(tmdb)) return [];
    const s = Number(season), e = Number(episode);
    if (type === 'tv' && (!(s >= 0) || !(e >= 1))) return [];
    const headers = { 'User-Agent': PUNK_UA, Origin: PUNK_PLAYER, Referer: PUNK_PLAYER + '/' };
    try {
        const apiUrl = PUNK_API + (type === 'tv' ? '/tv/' + tmdb + '/' + s + '/' + e + '.json' : '/movie/' + tmdb + '.json');
        const res = await punkFetch(apiUrl, { headers: Object.assign({ Accept: 'application/json' }, headers) }, 10000);
        if (!res.ok) return [];
        const data = await res.json();
        if (!data || !data.stream) return [];
        // TV answers carry their own season/episode: never return a different episode.
        if (type === 'tv' && (data.season != null && Number(data.season) !== s || data.episode != null && Number(data.episode) !== e)) return [];
        const quality = punkQuality(data.quality && data.quality.resolution);
        const audio = Array.isArray(data.audio) ? Array.from(new Set(data.audio.map(a => punkLangName(a.language)).filter(Boolean))) : [];
        const defaultAudio = (Array.isArray(data.audio) ? data.audio.find(a => a.default) || data.audio[0] : null) || {};
        const language = { hin: 'hi', eng: 'en' }[String(defaultAudio.language || '').toLowerCase()] || 'und';
        const subtitles = (Array.isArray(data.subtitles) ? data.subtitles : []).filter(t => /^https?:\/\//i.test(String(t.url || ''))).map(t => ({
            url: t.url, language: String(t.language || 'und'), name: (punkLangName(t.language) || 'Subtitle') + (t.title && t.title !== punkLangName(t.language) ? ' (' + t.title + ')' : ''), headers
        }));
        const label = (type === 'tv' ? (data.series ? data.series + ' ' : '') + 'S' + s + ' E' + e + (data.title ? ' · ' + data.title : '') : (data.title || '') + (data.year ? ' (' + data.year + ')' : ''));
        const minutes = data.duration_ms ? Math.round(data.duration_ms / 60000) + ' min' : '';
        const details = [quality + (quality === '2160p' ? ' (4K)' : ''), data.quality && data.quality.video_codec ? String(data.quality.video_codec).toUpperCase() : '', minutes, audio.length ? 'Audio: ' + audio.join(', ') : ''].filter(Boolean).join(' · ');
        const out = [];
        const hls = data.stream.hls || data.stream.original;
        if (hls) {
            // Drop dead links: the master playlist must answer with #EXTM3U.
            try {
                const pl = await punkFetch(hls, { headers }, 7000);
                const text = pl.ok ? (await pl.text()).replace(/^﻿/, '').trimStart() : '';
                if (text.startsWith('#EXTM3U')) {
                    out.push({ name: 'Punkflix · HLS · ' + quality, title: label + '\n' + details, url: hls, quality, type: 'm3u8', headers, subtitles, language, provider: 'Punkflix' });
                }
            } catch (_) { }
        }
        if (data.stream.remux && data.remux_playable !== false) {
            try {
                const probe = await punkFetch(data.stream.remux, { headers: Object.assign({ Range: 'bytes=0-1' }, headers) }, 7000);
                if (probe.status === 206 || probe.status === 200) {
                    const range = probe.headers.get('content-range') || '';
                    const size = Number((range.match(/\/(\d+)$/) || [])[1]) || 0;
                    const sizeLabel = size ? ' · ' + (size / 1073741824).toFixed(1) + ' GB' : '';
                    const container = String(data.container || 'mkv').toUpperCase();
                    out.push({ name: 'Punkflix · Original ' + container + ' · ' + quality, title: label + '\n' + details + sizeLabel, url: data.stream.remux, quality, type: container === 'MP4' || container === 'MOV' ? 'mp4' : 'mkv', headers, subtitles, language, provider: 'Punkflix' });
                }
            } catch (_) { }
        }
        return out;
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
