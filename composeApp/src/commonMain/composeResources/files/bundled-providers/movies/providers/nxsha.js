// Nxsha 1.0.0 (2026-12) — nxsha.space multi-server API (movies + TV, Hindi/English/South Indian audio).
// endpoint reference: https://github.com/Skywave22/Plugins-TJ (no license stated)
// Flow: /api/servers?q=<enc> lists the scrapers that carry the title, /api/sources?q=<enc> per scraper
// returns direct files. Both requests and replies are CryptoJS passphrase-AES ("Salted__") in base64url.
const CryptoJS = require('crypto-js');

const NX_SITE = 'https://nxsha.space';
const NX_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
let nxPass = '38c8cd65d781936f4b9fe1fd985234fd7335699855051abf76ea3493bcfc0120';
let nxPassCheckedAt = 0;

const NX_LABELS = {
    castle: 'CastVid', 'rive-citadel': 'Citadel', awsind: 'AwsPly', nitro: 'Nitro', bdxs: 'MultiBlue',
    'rive-primevids': 'PrimeVids', 'rive-flowcast': 'River', 'rive-quasar': 'Kutti', mhbox: 'MhPly',
    'rive-guru': 'Guru', 'rive-hindicast': 'HindiCast', watchout: 'MultiBill', mbox: 'MbPly', vidking: 'Vip4K', k4khdhub: '4KHDHub', moviesdrive: 'MoviesDrive', streamflix: 'StreamFlix'
};
const NX_LANGS = [
    ['hi', /\bhindi\b|\bhin\b/i], ['ta', /\btamil\b|\btam\b/i], ['te', /\btelugu\b|\btel\b/i],
    ['ml', /\bmalayalam\b|\bmal\b/i], ['bn', /\bbengali\b|\bbangla\b/i], ['ur', /\burdu\b/i], ['en', /\benglish\b|\beng\b/i]
];

async function nxFetch(url, options, timeoutMs) {
    let timer;
    try {
        return await Promise.race([
            fetch(url, options),
            new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout')), timeoutMs || 9000); })
        ]);
    } finally { if (timer !== undefined) clearTimeout(timer); }
}

function toB64Url(b64) { return b64.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, ''); }
function fromB64Url(s) { let b = String(s).replace(/-/g, '+').replace(/_/g, '/'); while (b.length % 4) b += '='; return b; }

function nxEncode(obj) {
    const payload = JSON.stringify(Object.assign({}, obj, { _req_ts: Date.now(), _req_salt: Math.random().toString(36).slice(2, 10) }));
    return toB64Url(CryptoJS.AES.encrypt(payload, nxPass).toString());
}

function nxDecode(hash, pass) {
    try {
        const text = CryptoJS.AES.decrypt(fromB64Url(hash), pass || nxPass).toString(CryptoJS.enc.Utf8);
        return text ? JSON.parse(text) : null;
    } catch (_) { return null; }
}

// The site rotates its passphrase now and then; it lives in the Next.js chunks as a 64-hex string.
async function nxRefreshPass(sample) {
    if (Date.now() - nxPassCheckedAt < 10 * 60 * 1000) return false;
    nxPassCheckedAt = Date.now();
    const headers = { 'User-Agent': NX_UA, Referer: NX_SITE + '/' };
    try {
        const page = await (await nxFetch(NX_SITE + '/embed/movie/27205', { headers }, 8000)).text();
        const chunks = Array.from(new Set((page.match(/\/_next\/static\/chunks\/[A-Za-z0-9_.\-\/]+\.js/g) || []))).slice(0, 24);
        const bodies = await Promise.all(chunks.map(c => nxFetch(NX_SITE + c, { headers }, 7000).then(r => r.text()).catch(() => '')));
        const keys = new Set();
        bodies.forEach(b => (b.match(/"[0-9a-f]{64}"/g) || []).forEach(k => keys.add(k.slice(1, -1))));
        for (const key of keys) {
            if (key !== nxPass && nxDecode(sample, key)) { nxPass = key; return true; }
        }
    } catch (_) {}
    return false;
}

async function nxApi(path, params) {
    const url = NX_SITE + '/api/' + path + '?q=' + encodeURIComponent(nxEncode(params));
    const res = await nxFetch(url, { headers: { 'User-Agent': NX_UA, Referer: NX_SITE + '/', Accept: 'application/json' } }, 9000);
    if (!res.ok) return null;
    const body = await res.json();
    if (!body || !body._hash) return null;
    let out = nxDecode(body._hash);
    if (!out && await nxRefreshPass(body._hash)) out = nxDecode(body._hash);
    return out;
}

function nxLang(label) {
    for (const [code, re] of NX_LANGS) if (re.test(label)) return code;
    return '';
}

function nxQuality(label) {
    const m = String(label || '').match(/\b(2160p|4k|1440p|1080p|720p|480p|360p)\b/i);
    if (!m) return 'Auto';
    return /4k/i.test(m[1]) ? '2160p' : m[1].toLowerCase();
}

function nxExpired(u) {
    const m = /[?&]expire=(\d{10,13})/.exec(u);
    if (!m) return false;
    let t = Number(m[1]); if (t < 1e12) t *= 1000;
    return t < Date.now() + 60000;
}

async function nxCheck(stream) {
    try {
        const h = Object.assign({}, stream.headers, { Range: 'bytes=0-1023' });
        const r = await nxFetch(stream.url, { headers: h }, 6000);
        if (r.status !== 200 && r.status !== 206) return false;
        const text = (await r.text()).replace(/^﻿/, '').trimStart().slice(0, 300);
        if (/^<(!doctype|html|head|body)/i.test(text)) return false;
        return true;
    } catch (_) { return false; }
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    const id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(id)) return [];
    const s = type === 'tv' ? Number(season) : 0;
    const e = type === 'tv' ? Number(episode) : 0;
    if (type === 'tv' && (!(s > 0) || !(e > 0))) return [];
    const base = { tmdbId: id, imdb_id: '', type, season: s, episode: e };
    try {
        const listed = await nxApi('servers', base);
        const servers = (listed && listed.servers || []).filter(x => x && x.scraper && x.status !== 'offline' && x.isDisable !== true);
        if (!servers.length) return [];
        const groups = await Promise.all(servers.map(sv =>
            nxApi('sources', Object.assign({ ex_lang: true, provider: sv.scraper }, base))
                .then(r => (r && r.sources || []).map(src => ({ scraper: sv.scraper, src })))
                .catch(() => [])));
        const seen = new Set();
        const candidates = [];
        for (const group of groups) for (const { scraper, src } of group) {
            // Some file hosts return names with raw spaces/brackets; players need them escaped.
            const url = String(src && (src.url || src.file) || '').replace(/ /g, '%20').replace(/\[/g, '%5B').replace(/\]/g, '%5D');
            if (/vietsub|thuyết minh|lồng tiếng/i.test(String(src.label || ''))) continue; // Vietnamese hard-subbed/dubbed mirrors
            if (!url || !/^https?:\/\//i.test(url) || src.isEmbed === true || /embed/i.test(String(src.type || ''))) continue;
            if (nxExpired(url) || /\/file\/[A-Za-z0-9]+\/?$/.test(url.split('?')[0])) continue;
            const key = url.split('?')[0];
            if (seen.has(key)) continue;
            seen.add(key);
            const label = String(src.label || src.quality || '').replace(/\s+/g, ' ').trim();
            const headers = { 'User-Agent': NX_UA, Referer: NX_SITE + '/' };
            if (src.headers && typeof src.headers === 'object') for (const k in src.headers) if (src.headers[k]) headers[k] = String(src.headers[k]);
            const lang = nxLang(label);
            const quality = nxQuality(src.quality || label);
            const isHls = /\.m3u8(\?|$)/i.test(url) || /hls/i.test(String(src.type || ''));
            const subtitles = (Array.isArray(src.subtitles || src.tracks) ? (src.subtitles || src.tracks) : [])
                .map(t => ({ url: t.url || t.file, language: t.lang || t.language || 'und', name: t.label || t.name || 'Subtitle' }))
                .filter(t => /^https?:\/\//i.test(String(t.url || '')));
            candidates.push({
                name: 'Nxsha · ' + (NX_LABELS[scraper] || scraper) + (lang ? ' · ' + ({ hi: 'Hindi', ta: 'Tamil', te: 'Telugu', ml: 'Malayalam', bn: 'Bengali', ur: 'Urdu', en: 'English' }[lang]) : ''),
                title: (label || scraper) + (quality === '2160p' ? ' · 4K' : ''),
                url, quality, headers, type: isHls ? 'm3u8' : undefined,
                language: lang || 'und', provider: 'Nxsha', subtitles
            });
        }
        const order = { '2160p': 0, '1440p': 1, '1080p': 2, '720p': 3, Auto: 4, '480p': 5, '360p': 6 };
        candidates.sort((a, b) => (order[a.quality] ?? 9) - (order[b.quality] ?? 9));
        const checked = await Promise.all(candidates.slice(0, 30).map(c => nxCheck(c).then(ok => ok ? c : null)));
        return checked.filter(Boolean);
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
