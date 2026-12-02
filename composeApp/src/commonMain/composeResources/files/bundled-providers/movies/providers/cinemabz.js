// CinemaBZ 1.0.0 — cinema.army's current public player API.
// Server request/signing and URL transport match the site's published client.
const CINEMA_SITE = 'https://cinema.army';
const CINEMA_API = CINEMA_SITE + '/api';
const CINEMA_URL_TRANSPORT = 'f16a6b92fcd6eed3e9476297f893f2505c32f79bc6efef9b6c95496aa5914548';
const CINEMA_PUBLIC_REQUEST_KEY = 'a2cfc9eaa2a3690b5d4f6b5f958dbdeae52a097283d375bd253ee7c7062524f5';

async function cinemaFetch(url, options, timeoutMs = 5000) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, options),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('Cinema request timed out')), timeoutMs); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

async function cinemaJson(url, options) {
    const response = await cinemaFetch(url, options);
    if (!response.ok) throw new Error('Cinema API HTTP ' + response.status);
    return response.json();
}

async function cinemaRequestToken(id) {
    const encoder = new TextEncoder();
    const key = await crypto.subtle.importKey('raw', encoder.encode(CINEMA_PUBLIC_REQUEST_KEY), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
    const signature = await crypto.subtle.sign('HMAC', key, encoder.encode(id + ':' + Math.floor(Date.now() / 60000)));
    return Array.from(new Uint8Array(signature)).map(byte => byte.toString(16).padStart(2, '0')).join('');
}

function cinemaMediaUrl(value) {
    if (typeof value !== 'string') return '';
    if (/^https?:\/\//i.test(value)) return value;
    try {
        const bytes = atob(value);
        let url = '';
        for (let i = 0; i < bytes.length; i++) url += String.fromCharCode(bytes.charCodeAt(i) ^ CINEMA_URL_TRANSPORT.charCodeAt(i % CINEMA_URL_TRANSPORT.length));
        return /^https?:\/\//i.test(url) ? url : '';
    } catch (_) { return ''; }
}

async function getStreams(id, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : mediaType === 'tv' || mediaType === 'series' ? 'tv' : null;
    const numericId = String(id || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(numericId) || Number(numericId) < 1) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && (!Number.isInteger(season) || season < 1 || !Number.isInteger(episode) || episode < 1)) return [];
    const configuredKey = typeof globalThis.TMDB_API_KEY === 'string' ? globalThis.TMDB_API_KEY.trim() : '';
    if (!configuredKey) return [];
    try {
        const base = 'https://api.themoviedb.org/3/' + type + '/' + numericId;
        // Title and episode checks are independent: run them together.
        const [detail, requested] = await Promise.all([
            cinemaJson(base + '?api_key=' + encodeURIComponent(configuredKey)),
            type === 'tv' ? cinemaJson(base + '/season/' + season + '/episode/' + episode + '?api_key=' + encodeURIComponent(configuredKey)) : null
        ]);
        if (Number(detail.id) !== Number(numericId) || !(detail.title || detail.name)) return [];
        if (type === 'tv' && (Number(requested.season_number) !== season || Number(requested.episode_number) !== episode)) return [];
        const token = await cinemaRequestToken(numericId);
        const route = '/' + type + '/' + numericId + (type === 'tv' ? '/' + season + '/' + episode : '');
        const title = String(detail.title || detail.name) + (type === 'tv' ? ' · S' + season + ' E' + episode : '');
        const servers = [{ key:'cookiebakers', name:'Server 1 / CookieBakers', method:'POST' }, { key:'tcloud', name:'Server 2 / TCloud', method:'GET' }, { key:'ipcloud', name:'Server 3 / IPCloud', method:'GET' }, { key:'dcloud', name:'Server 4 / DCloud', method:'GET' }];
        return (await Promise.all(servers.map(async server => {
            try {
                const body = await cinemaJson(CINEMA_API + '/' + server.key + route, { method:server.method, headers:{ Accept:'application/json', 'X-Stream-Token':token } });
                const url = cinemaMediaUrl(body.stream && body.stream.url);
                if (!url) return null;
                const headers = Object.assign({}, body.stream.headers || {});
                for (const name of Object.keys(headers)) if (name.toLowerCase() === 'range') delete headers[name];
                // ngcloud.app (TCloud/DCloud) answers 403 to browser User-Agents unless the
                // request carries the player's Referer/Origin, which the API does not return.
                const headerNames = Object.keys(headers).map(name => name.toLowerCase());
                if (!headerNames.includes('referer')) headers.Referer = CINEMA_SITE + '/';
                if (!headerNames.includes('origin')) headers.Origin = CINEMA_SITE;
                // A healthy stream host answers well under a second; don't hold every result for a stalled one.
                const media = await cinemaFetch(url, { headers }, 3500);
                if (!media.ok) return null;
                const manifest = (await media.text()).replace(/^\uFEFF/, '').trimStart();
                if (!manifest.startsWith('#EXTM3U')) return null;
                const subtitles = (Array.isArray(body.stream.subtitles) ? body.stream.subtitles : []).map(track => ({ url:track.url || track.file, language:track.language || track.lang || 'und', name:track.label || track.name || 'Subtitle', headers:Object.assign({}, headers, track.headers || {}) })).filter(track => /^https?:\/\//i.test(String(track.url || '')));
                // Keep multi-audio selection in the manifest. The UI's English
                // placeholder does not establish the available audio language.
                return { name:'CinemaBZ · ' + server.name, title, url, type:'m3u8', quality:'Auto', language:'und', provider:'CinemaBZ', headers, subtitles };
            } catch (_) { return null; }
        }))).filter(Boolean);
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
