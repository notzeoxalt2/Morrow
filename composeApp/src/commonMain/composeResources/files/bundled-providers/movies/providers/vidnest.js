// VidNest 1.0.0 (2026-12) — vidnest.fun TMDB embed player.
// Every server is a JSON endpoint on promox.vidnest.fun. Responses are sealed as
// {v:2, n, d}: AES-GCM, key = SHA-256("<n>|<site key>"), iv = first 12 bytes of d.
// "Gama" is the vidzee.wtf backend (vidzee itself needs a WASM decrypt; this route does not).
// The "Hexa" server is vidlink, which Morrow already has as its own provider, so it is left out.
const VN_API = 'https://promox.vidnest.fun';
const VN_SITE = 'https://vidnest.fun';
const VN_KEY = 'K3p8vQ2mX9rL5wZ0fN7bG1sH4tJ6dC9_y8S3wM1nQ5pL2';
const VN_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
// Server label -> promox path segment (the upstream it wraps).
const VN_SERVERS = [
    { name: 'Catflix', path: 'yflix' },
    { name: 'Filxer', path: 'rogflix' },
    { name: 'Gama', path: 'vidzee' },
    { name: 'Lamda', path: 'ophim' },
    { name: 'Beta', path: 'flixhq' },
    { name: 'Alfa', path: 'onehd' },
    { name: 'Prime', path: 'rpmvid' },
    { name: 'Zeta', path: 'nextgencloudfabric' },
    { name: 'Ophim', path: 'klikxxi' },
    { name: 'Delta', path: 'allmovies' },
    // goodstream.cc (Sigma) sits behind a Cloudflare rule that turns away curl/ffmpeg-style
    // clients; Morrow's fetch passes it, but keep it last in case the player is refused.
    { name: 'Sigma', path: 'hollymoviehd' }
];

async function vnFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, Object.assign({ timeoutMs: timeoutMs || 10000 }, options || {})),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('VidNest request timed out')), timeoutMs || 10000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function vnB64Bytes(text) {
    let s = String(text).replace(/-/g, '+').replace(/_/g, '/');
    while (s.length % 4) s += '=';
    const bin = atob(s);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
}

function vnNonce() {
    const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
    let s = '';
    for (let i = 0; i < 22; i++) s += chars[Math.floor(Math.random() * chars.length)];
    return s;
}

async function vnOpen(body) {
    if (!body || body.v !== 2 || !body.d) return body;
    const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(body.n + '|' + VN_KEY));
    const key = await crypto.subtle.importKey('raw', digest, { name: 'AES-GCM' }, false, ['decrypt']);
    const data = vnB64Bytes(body.d);
    const plain = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: data.slice(0, 12) }, key, data.slice(12));
    const text = new TextDecoder().decode(plain);
    try { return JSON.parse(text); } catch (_) { return null; }
}

function vnAbs(url) {
    if (typeof url !== 'string' || !url.trim()) return '';
    const u = url.trim().replace(/\s+/g, '');
    if (/^https?:\/\//i.test(u)) return u;
    if (u.startsWith('/')) return VN_API + u;
    return '';
}

function vnCleanHeaders(headers) {
    const out = {};
    if (!headers || typeof headers !== 'object') return out;
    for (const name of Object.keys(headers)) {
        const lower = name.trim().toLowerCase();
        if (!lower || lower === 'range' || lower === 'connection' || lower === 'accept' || lower === 'host') continue;
        out[name.trim()] = String(headers[name]).trim();
    }
    return out;
}

function vnQuality(value) {
    const m = String(value || '').match(/(2160|1440|1080|720|480|360|240)p?/i);
    if (m) return m[1] + 'p';
    if (/4k/i.test(String(value || ''))) return '2160p';
    return 'Auto';
}

function vnLanguage(value) {
    const v = String(value || '').trim();
    if (!v || /^(auto|original|multi|original audio)$/i.test(v) || /^\d{3,4}p$/i.test(v) || /^[A-Z]{2}-\d+$/.test(v)) return '';
    return v;
}

// Normalise the handful of response shapes the servers use into [{url, headers, quality, language, kind}].
function vnSources(body) {
    if (!body || typeof body !== 'object') return [];
    const top = vnCleanHeaders(body.headers);
    const list = [];
    const push = (s) => {
        const url = vnAbs(s && (s.url || s.file || s.playlist));
        if (!url) return;
        const kind = s.type === 'mp4' || /\.mp4(\?|$)/i.test(url) ? 'mp4' : 'hls';
        list.push({ url, headers: Object.assign({}, top, vnCleanHeaders(s.headers)), quality: vnQuality(s.quality), language: vnLanguage(s.language), kind });
    };
    for (const key of ['streams', 'sources']) if (Array.isArray(body[key])) body[key].forEach(push);
    if (!list.length && (body.url || body.playlist)) push(body);
    return list;
}

function vnSubtitles(body) {
    const tracks = body && Array.isArray(body.subtitles) ? body.subtitles : [];
    return tracks.map(t => ({ url: vnAbs(t && (t.url || t.file)), language: (t && (t.lang || t.label || t.language)) || 'und', name: (t && (t.label || t.lang || t.language)) || 'Subtitle' }))
        .filter(t => t.url);
}

// Fallback subtitles, same order as the site: wyzie first, then sub.vdrk.site.
async function vnExternalSubtitles(id, type, season, episode) {
    try {
        let url = 'https://sub.wyzie.io/search?id=' + id + (type === 'tv' ? '&season=' + season + '&episode=' + episode : '') + '&key=wyzie-bdc33980f1590134693cda293930eade';
        const response = await vnFetch(url, { headers: { 'User-Agent': VN_UA } }, 6000);
        if (response.ok) {
            const list = await response.json();
            const out = (Array.isArray(list) ? list : []).filter(t => t && /^https?:\/\//.test(String(t.url || '')))
                .map(t => ({ url: t.url, language: t.language || t.display || 'und', name: t.display || t.language || 'Subtitle' }));
            if (out.length) return out;
        }
    } catch (_) { /* fall through */ }
    try {
        const url = type === 'tv' ? 'https://sub.vdrk.site/v2/tv/' + id + '/' + season + '/' + episode : 'https://sub.vdrk.site/v2/movie/' + id;
        const response = await vnFetch(url, { headers: { 'User-Agent': VN_UA } }, 6000);
        if (!response.ok) return [];
        const list = await response.json();
        return (Array.isArray(list) ? list : []).filter(t => t && /^https?:\/\//.test(String(t.file || '')))
            .map(t => ({ url: t.file, language: t.label || 'und', name: t.label || 'Subtitle' }));
    } catch (_) { return []; }
}

// HLS liveness: master -> first variant -> first segment. A segment that answers with an
// HTML/JSON error page or an image (disguised media a native player can't read) counts as dead.
async function vnHlsAlive(url, headers) {
    let response = await vnFetch(url, { headers }, 7000);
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
        response = await vnFetch(variantUrl, { headers }, 7000);
        if (!response.ok) return false;
        base = response.url || variantUrl;
        text = (await response.text()).replace(/^﻿/, '').trimStart();
        if (!text.startsWith('#EXTM3U')) return false;
        next = firstUri(text);
    }
    if (!next) return false;
    let segment;
    try {
        segment = await vnFetch(new URL(next.uri, base).href, { headers: Object.assign({ Range: 'bytes=0-1023' }, headers) }, 6000);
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

// Drop dead links: HLS must answer with a playlist, MP4/MKV with media bytes.
async function vnAlive(source) {
    try {
        const headers = Object.assign({ 'User-Agent': VN_UA }, source.headers);
        if (source.kind === 'mp4' || /\.(mkv|mp4)(\?|$)/i.test(source.url)) {
            const response = await vnFetch(source.url, { headers: Object.assign({ Range: 'bytes=0-1' }, headers) }, 8000);
            const type = String(response.headers.get('content-type') || '').toLowerCase();
            return (response.status === 206 || response.status === 200) && !/text\/html|json/.test(type);
        }
        return await vnHlsAlive(source.url, headers);
    } catch (_) { return false; }
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(id)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && (!Number.isInteger(season) || season < 1 || !Number.isInteger(episode) || episode < 1)) return [];

    const tail = type === 'movie' ? '/movie/' + id : '/tv/' + id + '/' + season + '/' + episode;
    const apiHeaders = { 'User-Agent': VN_UA, Referer: VN_SITE + '/', Origin: VN_SITE, Accept: 'application/json' };
    const label = type === 'tv' ? 'S' + season + 'E' + episode : '';
    let externalSubs = null;
    const external = () => externalSubs || (externalSubs = vnExternalSubtitles(id, type, season, episode));

    const perServer = await Promise.all(VN_SERVERS.map(async server => {
        try {
            const path = '/' + server.path + tail;
            const response = await vnFetch(VN_API + path + '?_n=' + vnNonce(), { headers: apiHeaders }, 9000);
            if (!response.ok) return [];
            const body = await vnOpen(await response.json());
            const sources = vnSources(body);
            if (!sources.length) return [];
            const alive = (await Promise.all(sources.map(async s => (await vnAlive(s)) ? s : null))).filter(Boolean);
            if (!alive.length) return [];
            let subtitles = vnSubtitles(body);
            if (!subtitles.length) subtitles = await external();
            const title = body && body.title ? String(body.title) + (body.year ? ' (' + body.year + ')' : '') : '';
            return alive.map(s => ({
                name: 'VidNest · ' + server.name,
                title: [title || label || null, s.quality, s.language || null, s.kind === 'mp4' ? 'MP4' : 'HLS'].filter(Boolean).join(' · '),
                url: s.url,
                quality: s.quality,
                type: s.kind === 'mp4' ? (/\.mkv(\?|$)/i.test(s.url) ? 'mkv' : 'mp4') : 'm3u8',
                language: s.language || undefined,
                headers: Object.assign({ 'User-Agent': VN_UA }, s.headers),
                subtitles,
                provider: 'VidNest'
            }));
        } catch (_) { return []; }
    }));
    return perServer.reduce((all, list) => all.concat(list), []);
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
