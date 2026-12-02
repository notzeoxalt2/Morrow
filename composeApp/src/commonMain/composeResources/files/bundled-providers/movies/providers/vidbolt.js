// VidBolt 1.0.0 (2026-12) — vidbolt.pro TMDB embed player.
// The embed page lists its servers; /api/resolve?only=<server> returns that server's
// sources (HLS or MP4, per-language) and subtitle tracks as plain JSON.
const VB_SITE = 'https://vidbolt.pro';
const VB_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const VB_FALLBACK_SERVERS = [
    { id: 'orion', name: 'Orion' }, { id: 'callisto', name: 'Callisto' }, { id: 'luna', name: 'Luna' },
    { id: 'quantum', name: 'Quantum' }, { id: 'vega', name: 'Vega' }, { id: 'dracula', name: 'Dracula' }
];

async function vbFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, Object.assign({ timeoutMs: timeoutMs || 10000 }, options || {})),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('VidBolt request timed out')), timeoutMs || 10000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function vbEmbedPath(type, id, season, episode) {
    return type === 'movie' ? '/embed/movie/' + id : '/embed/tv/' + id + '/' + season + '/' + episode;
}

// Read the title and server list the embed page bakes into window.__VB__.
async function vbPageInfo(embedUrl) {
    try {
        const response = await vbFetch(embedUrl, { headers: { 'User-Agent': VB_UA } }, 9000);
        if (!response.ok) return null;
        const html = await response.text();
        const match = html.match(/window\.__VB__\s*=\s*(\{[\s\S]*?\});\s*var q=/);
        if (!match) return null;
        const info = JSON.parse(match[1]);
        const servers = (Array.isArray(info.servers) ? info.servers : []).filter(s => s && /^[a-z0-9_-]{2,24}$/i.test(String(s.id || '')));
        return { name: String(info.name || ''), sub: String(info.sub || ''), servers };
    } catch (_) { return null; }
}

// HLS liveness: master -> first variant -> first segment. A segment that answers with an
// HTML/JSON error page or an image (disguised media a native player can't read) counts as dead.
async function vbHlsAlive(url, headers) {
    let response = await vbFetch(url, { headers }, 7000);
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
        response = await vbFetch(variantUrl, { headers }, 7000);
        if (!response.ok) return false;
        base = response.url || variantUrl;
        text = (await response.text()).replace(/^﻿/, '').trimStart();
        if (!text.startsWith('#EXTM3U')) return false;
        next = firstUri(text);
    }
    if (!next) return false;
    let segment;
    try {
        segment = await vbFetch(new URL(next.uri, base).href, { headers: Object.assign({ Range: 'bytes=0-1023' }, headers) }, 6000);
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
async function vbAlive(source, headers) {
    try {
        if (source.kind === 'mp4') {
            const response = await vbFetch(source.url, { headers: Object.assign({ Range: 'bytes=0-1' }, headers) }, 8000);
            const type = String(response.headers.get('content-type') || '').toLowerCase();
            return (response.status === 206 || response.status === 200) && !/text\/html|json/.test(type);
        }
        return await vbHlsAlive(source.url, headers);
    } catch (_) { return false; }
}

// The resolve API rate-limits bursts (HTTP 429 + Retry-After): retry once after the pause.
async function vbResolve(url, headers) {
    for (let attempt = 0; attempt < 2; attempt++) {
        const response = await vbFetch(url, { headers }, 12000);
        if (response.status === 429 && attempt === 0) {
            const wait = Math.min(Math.max(Number(response.headers.get('retry-after')) || 2, 1), 5);
            await new Promise(resolve => setTimeout(resolve, wait * 1000));
            continue;
        }
        if (!response.ok) return null;
        return response.json();
    }
    return null;
}

// Run tasks with a small concurrency cap so one title doesn't trip the limiter.
async function vbPool(items, limit, worker) {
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

function vbQualityRank(quality) {
    const n = parseInt(String(quality || ''), 10);
    return Number.isFinite(n) ? n : 0;
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(id)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && (!Number.isInteger(season) || season < 1 || !Number.isInteger(episode) || episode < 1)) return [];

    const embedUrl = VB_SITE + vbEmbedPath(type, id, season, episode);
    // The resolve API is behind a Cloudflare rule that wants the embed page as Referer.
    const apiHeaders = { 'User-Agent': VB_UA, Referer: embedUrl, Accept: 'application/json' };
    const mediaHeaders = { 'User-Agent': VB_UA, Referer: VB_SITE + '/', Origin: VB_SITE };
    const query = 'type=' + type + '&id=' + id + (type === 'tv' ? '&season=' + season + '&episode=' + episode : '');

    const page = await vbPageInfo(embedUrl);
    const servers = page && page.servers.length ? page.servers : VB_FALLBACK_SERVERS;
    const label = page && page.name ? page.name + (type === 'tv' ? ' S' + season + 'E' + episode : (page.sub ? ' (' + page.sub + ')' : '')) : '';

    const perServer = await vbPool(servers, 3, async server => {
        try {
            const body = await vbResolve(VB_SITE + '/api/resolve?' + query + '&only=' + encodeURIComponent(server.id), apiHeaders);
            const stream = body && body.stream;
            if (!stream || String(stream.server || '').toLowerCase() !== String(server.id).toLowerCase()) return [];
            const subtitles = (Array.isArray(stream.subtitles) ? stream.subtitles : [])
                .filter(t => t && /^https?:\/\//i.test(String(t.url || '')))
                .map(t => ({ url: t.url, language: t.lang || t.label || 'und', name: t.label || t.lang || 'Subtitle' }));
            const sources = (Array.isArray(stream.sources) ? stream.sources : [])
                .filter(s => s && /^https?:\/\//i.test(String(s.url || '')));
            const checked = await Promise.all(sources.map(async source => (await vbAlive(source, mediaHeaders)) ? source : null));
            return checked.filter(Boolean).map(source => {
                const quality = /^\d{3,4}p$/i.test(String(source.quality || '')) ? source.quality : 'Auto';
                const language = source.language ? String(source.language) : '';
                const tags = [quality, language, source.hevc ? 'HEVC' : '', source.kind === 'mp4' ? 'MP4' : 'HLS'].filter(Boolean).join(' · ');
                return {
                    name: 'VidBolt · ' + (server.name || server.id),
                    title: (label ? label + ' · ' : '') + tags,
                    url: source.url,
                    quality,
                    type: source.kind === 'mp4' ? 'mp4' : 'm3u8',
                    language: language || undefined,
                    headers: mediaHeaders,
                    subtitles,
                    provider: 'VidBolt'
                };
            });
        } catch (_) { return []; }
    });

    // Keep server order, best quality first inside each server.
    return perServer.map(list => list.sort((a, b) => vbQualityRank(b.quality) - vbQualityRank(a.quality)))
        .reduce((all, list) => all.concat(list), []);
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
