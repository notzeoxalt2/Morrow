// Rivo 1.0.0 (2026-12) — rivo.st. The site's "direct" player lives on f.rivo.st and exposes a
// plain JSON API: /api/servers lists the servers, /api/source/{movie|tv}/{tmdbId}?server=N returns
// HLS sources (proxied through *.rivo.st) plus OpenSubtitles tracks. No TMDB lookups needed.
const RIVO_PLAYER = 'https://f.rivo.st';
const RIVO_HEADERS = { Referer: RIVO_PLAYER + '/', Origin: RIVO_PLAYER };
const RIVO_FALLBACK_SERVERS = [
    { id: '1', label: 'Oracle' }, { id: '2', label: 'Phoenix' }, { id: '3', label: 'Kraken' }, { id: '4', label: 'Titan' }
];

async function rivoFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, Object.assign({ timeoutMs: timeoutMs }, options || {})),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('Rivo request timed out')), timeoutMs); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

async function rivoJson(url, timeoutMs) {
    const response = await rivoFetch(url, { headers: Object.assign({ Accept: 'application/json' }, RIVO_HEADERS) }, timeoutMs);
    if (!response.ok) throw new Error('Rivo HTTP ' + response.status);
    return response.json();
}

// A source is only listed when its playlist actually answers with an HLS manifest.
async function rivoPlaylistAlive(url) {
    try {
        const response = await rivoFetch(url, { headers: RIVO_HEADERS }, 8000);
        if (!response.ok) return false;
        const text = (await response.text()).replace(/^﻿/, '').trimStart();
        return text.startsWith('#EXTM3U');
    } catch (_) { return false; }
}

async function rivoFileAlive(url) {
    try {
        const response = await rivoFetch(url, { headers: Object.assign({ Range: 'bytes=0-1' }, RIVO_HEADERS) }, 8000);
        return response.status === 200 || response.status === 206;
    } catch (_) { return false; }
}

// b.rivo.st/proxy?u=<base64url upstream> — the upstream playlist name carries the resolution.
function rivoUpstreamHint(url) {
    const match = String(url || '').match(/[?&]u=([A-Za-z0-9_-]+)/);
    if (!match) return '';
    try { return atob(match[1].replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((match[1].length + 3) % 4)); } catch (_) { return ''; }
}

function rivoQuality(value, url) {
    const hint = rivoUpstreamHint(url).match(/\/(2160|1440|1080|720|480|360)p\.m3u8/);
    if (hint) return hint[1] + 'p';
    const text = String(value || '');
    const match = text.match(/(2160|1440|1080|720|480|360)p?/i);
    if (match) return match[1] + 'p';
    if (/4k/i.test(text)) return '2160p';
    return 'Auto';
}

async function getStreams(id, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const tmdbId = String(id || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(tmdbId)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && (!(season >= 1) || !(episode >= 1))) return [];

    try {
        const query = type === 'tv' ? '?s=' + season + '&e=' + episode + '&' : '?';
        const [serverList, meta] = await Promise.all([
            rivoJson(RIVO_PLAYER + '/api/servers?v=7', 8000).then(body => body && Array.isArray(body.servers) && body.servers.length ? body.servers : RIVO_FALLBACK_SERVERS).catch(() => RIVO_FALLBACK_SERVERS),
            rivoJson(RIVO_PLAYER + '/api/meta/' + type + '/' + tmdbId, 8000).catch(() => null)
        ]);
        const baseTitle = (meta && meta.title ? meta.title + (meta.year ? ' (' + meta.year + ')' : '') : 'TMDB ' + tmdbId)
            + (type === 'tv' ? ' · S' + String(season).padStart(2, '0') + 'E' + String(episode).padStart(2, '0') : '');

        const subtitleMap = new Map();
        const perServer = await Promise.all(serverList.map(async server => {
            try {
                const body = await rivoJson(RIVO_PLAYER + '/api/source/' + type + '/' + tmdbId + query + 'server=' + encodeURIComponent(server.id), 15000);
                for (const track of Array.isArray(body.subtitles) ? body.subtitles : []) {
                    const url = String(track && track.url || '');
                    if (!/^https?:\/\//i.test(url) || subtitleMap.has(url)) continue;
                    subtitleMap.set(url, { url: url, language: track.lang || 'und', name: (track.label || track.lang || 'Subtitle') + (track.sdh ? ' (SDH)' : '') });
                }
                const sources = (Array.isArray(body.sources) ? body.sources : []).filter(src => src && /^https?:\/\//i.test(String(src.url || '')));
                const checked = await Promise.all(sources.map(async src => {
                    const isHls = src.kind === 'hls' || /\.m3u8|m3u8-proxy|\/proxy\?/i.test(src.url);
                    const alive = isHls ? await rivoPlaylistAlive(src.url) : await rivoFileAlive(src.url);
                    if (!alive) return null;
                    return {
                        name: 'Rivo · ' + (server.label || body.server || 'Server ' + server.id),
                        title: baseTitle,
                        url: src.url,
                        quality: rivoQuality(src.quality, src.url),
                        type: isHls ? 'm3u8' : 'mp4',
                        headers: Object.assign({}, RIVO_HEADERS),
                        provider: 'Rivo'
                    };
                }));
                return checked.filter(Boolean);
            } catch (_) { return []; }
        }));

        const subtitles = Array.from(subtitleMap.values());
        const streams = [].concat.apply([], perServer);
        for (const stream of streams) stream.subtitles = subtitles;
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
