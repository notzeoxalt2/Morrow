// Frembed 1.0.0 (2026-12) — French embed API, now at https://frembed.rest (docs: /api-docs;
// frembed.bar/.uno/.bond redirect here). Flow: /api/films?id={tmdb}&idType=tmdb or
// /api/series?id={tmdb}&sa={s}&epi={e}&idType=tmdb (needs a same-site Referer) -> every
// server link (/api/stream?...&server=...) 302-redirects to a file host (VOE, DoodStream,
// Uqload, ...) -> direct HLS/MP4 via the host extractors below. VF = French dub (language fr),
// VO = original audio, VOSTFR = original audio + French subs (language = TMDB original_language).
// Original-audio (English) streams are returned before the French dub.
var FREMBED_BASE = 'https://frembed.rest';

async function frembedResolve(path, referer) {
    var r = await hostFetch(FREMBED_BASE + path, { redirect: 'manual', headers: { Referer: referer } }, 8000);
    var loc = r.headers && r.headers.get && r.headers.get('location');
    if (loc) return absUrl(loc, FREMBED_BASE);
    // Runtimes that follow redirects anyway land on the host page itself.
    if (r.url && r.url.indexOf(FREMBED_BASE) !== 0) return r.url;
    return null;
}

function frembedLinks(data) {
    var out = [], seen = {};
    function add(path, lang, label) {
        if (!path || typeof path !== 'string' || seen[path]) return;
        seen[path] = 1;
        out.push({ path: path, lang: lang, label: label || '' });
    }
    (Array.isArray(data.links) ? data.links : []).forEach(function (l) {
        add(l.url, String(l.lang || 'vf').toLowerCase(), (l.host && (l.host.name || l.host.slug)) || l.label);
    });
    // Legacy numbered slots (link1..link7, link1vostfr.., link1vo..; series also "link").
    for (var i = 1; i <= 7; i++) {
        add(data['link' + i], 'vf');
        add(data['link' + i + 'vostfr'], 'vostfr');
        add(data['link' + i + 'vo'], 'vo');
    }
    add(data.link, 'vf');
    add(data.link_vostfr, 'vostfr');
    return out;
}

var FREMBED_LANG = { vf: { tag: 'VF (French dub)', language: 'fr' }, vostfr: { tag: 'VOSTFR (original audio, FR subs)', language: null }, vo: { tag: 'VO (original audio)', language: null } };

async function getStreams(tmdbId, mediaType, season, episode) {
    var type = mediaType === 'movie' ? 'movie' : (mediaType === 'tv' || mediaType === 'series') ? 'tv' : null;
    var id = String(tmdbId || '').replace(/^tmdb:/, '');
    if (!type || !/^\d+$/.test(id)) return [];
    season = Number(season); episode = Number(episode);
    if (type === 'tv' && !(season >= 1 && episode >= 1)) return [];
    try {
        var playerPage = type === 'movie'
            ? FREMBED_BASE + '/films?id=' + id
            : FREMBED_BASE + '/series?id=' + id + '&sa=' + season + '&epi=' + episode;
        var api = type === 'movie'
            ? '/api/films?id=' + id + '&idType=tmdb'
            : '/api/series?id=' + id + '&sa=' + season + '&epi=' + episode + '&idType=tmdb';
        var r = await hostFetch(FREMBED_BASE + api, { headers: { Referer: playerPage, Accept: 'application/json' } }, 10000);
        if (!r.ok) return [];
        var data = await r.json();
        if (!data || data.error || String(data.tmdb) !== id) return [];
        if (type === 'tv' && (Number(data.sa) !== season || Number(data.epi) !== episode)) return [];
        var title = String(data.title || data.title_fr || '') + (type === 'tv' ? ' S' + season + 'E' + episode : '');

        // Resolve every server slot to its host URL, then drop duplicates (slots often repeat).
        var rankLang = { vo: 0, vostfr: 1, vf: 2 };
        var links = frembedLinks(data).slice().sort(function (a, b) { return (rankLang[a.lang] == null ? 3 : rankLang[a.lang]) - (rankLang[b.lang] == null ? 3 : rankLang[b.lang]); });
        if (!links.length) return [];
        var origLang = 'und';
        if (links.some(function (l) { return l.lang !== 'vf'; })) {
            try {
                var key = (typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || '439c478a771f35c05022f9feabcca01c';
                var tr = await hostFetch('https://api.themoviedb.org/3/' + type + '/' + id + '?api_key=' + encodeURIComponent(key), { headers: { Accept: 'application/json' } }, 8000);
                if (tr.ok) origLang = (await tr.json()).original_language || 'und';
            } catch (_) {}
        }
        var resolved = await Promise.all(links.map(async function (l) {
            try { return Object.assign({ host: await frembedResolve(l.path, playerPage) }, l); } catch (_) { return null; }
        }));
        var hosts = [], seenHost = {};
        resolved.forEach(function (l) {
            if (!l || !l.host || seenHost[l.host]) return;
            seenHost[l.host] = 1;
            hosts.push(l);
        });

        var results = await Promise.all(hosts.map(async function (l, index) {
            var list = await extractHost(l.host, FREMBED_BASE + '/', l.label);
            var checked = await Promise.all(list.map(async function (s) { return (await hostAlive(s)) ? s : null; }));
            var lang = FREMBED_LANG[l.lang] || FREMBED_LANG.vf;
            var code = lang.language || origLang;
            var langTag = '[' + code.toUpperCase() + ']';
            return checked.filter(Boolean).map(function (s) {
                return {
                    name: 'Frembed · ' + lang.tag + ' ' + langTag + ' · ' + hostLabel(l.host, l.label) + (s.tag ? ' ' + s.tag : ''),
                    title: [title.trim(), s.fileName].filter(Boolean).join(' · ') + ' · ' + lang.tag + ' ' + langTag,
                    url: s.url,
                    type: s.type,
                    quality: 'Auto',
                    language: code,
                    provider: 'Frembed',
                    headers: s.headers,
                    subtitles: s.subtitles || []
                };
            });
        }));
        var rank = function (st) { return st.language === 'en' ? 0 : st.language === 'hi' ? 1 : 2; };
        return [].concat.apply([], results).sort(function (a, b) { return rank(a) - rank(b); });
    } catch (_) { return []; }
}

module.exports = { getStreams };
// ---------------------------------------------------------------------------
// File-host extractors (VOE, DoodStream, MixDrop, Dropload, SuperVideo, Uqload
// and any other jwplayer/P.A.C.K.E.R. page). Plain HTTP + string decoding only.
// ---------------------------------------------------------------------------
var HOST_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

function hostFetch(url, options, timeoutMs) {
    var ms = timeoutMs || 10000;
    var opts = Object.assign({ timeoutMs: ms }, options || {});
    opts.headers = Object.assign({ 'User-Agent': HOST_UA }, (options && options.headers) || {});
    var timer;
    return Promise.race([
        fetch(url, opts),
        new Promise(function (_, reject) { timer = setTimeout(function () { reject(new Error('timeout ' + url)); }, ms + 500); })
    ]).then(function (r) { clearTimeout(timer); return r; }, function (e) { clearTimeout(timer); throw e; });
}

function hostOrigin(url) {
    try { var u = new URL(url); return u.protocol + '//' + u.host; } catch (_) { return ''; }
}

// Dean Edwards P.A.C.K.E.R. unpacker (eval(function(p,a,c,k,e,d){...})).
function unpackAll(html) {
    var out = [];
    var re = /eval\(function\(p,a,c,k,e,[rd]\)\{[\s\S]*?\}\('([\s\S]*?)',(\d+),(\d+),'([\s\S]*?)'\.split\('\|'\)/g;
    var m;
    while ((m = re.exec(html))) {
        var p = m[1].replace(/\\'/g, "'"), a = parseInt(m[2], 10), c = parseInt(m[3], 10), k = m[4].split('|');
        var enc = function (n) { return (n < a ? '' : enc(Math.floor(n / a))) + ((n = n % a) > 35 ? String.fromCharCode(n + 29) : n.toString(36)); };
        var dict = {};
        while (c--) dict[enc(c)] = k[c] || enc(c);
        out.push(p.replace(/\b\w+\b/g, function (w) { return Object.prototype.hasOwnProperty.call(dict, w) ? dict[w] : w; }));
    }
    return out.join('\n');
}

function absUrl(u, base) {
    if (!u) return '';
    if (u.indexOf('//') === 0) return 'https:' + u;
    try { return new URL(u, base).href; } catch (_) { return u; }
}

// jwplayer-style pages (Dropload, SuperVideo, Uqload, generic).
function extractJwPlayer(html, pageUrl) {
    var code = unpackAll(html) + '\n' + html;
    var files = [];
    var srcBlock = code.match(/sources\s*:\s*\[([\s\S]*?)\]/);
    var scan = srcBlock ? srcBlock[1] : code;
    var fre = /file\s*:\s*["']([^"']+\.(?:m3u8|mp4|mkv)[^"']*)["']/g, fm;
    while ((fm = fre.exec(scan))) files.push(absUrl(fm[1], pageUrl));
    if (!files.length) {
        var any = code.match(/["'](https?:\/\/[^"']+\.m3u8[^"']*)["']/);
        if (any) files.push(any[1]);
    }
    var subs = [];
    var tre = /\{[^{}]*?file\s*:\s*["']([^"']+\.(?:vtt|srt)[^"']*)["'][^{}]*?\}/g, tm;
    while ((tm = tre.exec(code))) {
        var obj = tm[0];
        if (/kind\s*:\s*["']thumbnails/.test(obj) || /_search\.vtt|empty\.srt|\/srt\//.test(tm[1])) continue;
        var lab = (obj.match(/label\s*:\s*["']([^"']+)/) || [])[1] || 'Subtitle';
        subs.push({ url: absUrl(tm[1], pageUrl), name: lab, language: lab.slice(0, 2).toLowerCase() });
    }
    var title = (code.match(/title\s*:\s*["']([^"']{3,200})["']/) || [])[1] || (html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '';
    var duration = parseFloat((code.match(/duration\s*:\s*["']?([\d.]+)/) || [])[1] || '0');
    return files.length ? { url: files[0], subtitles: subs, fileName: title.trim(), duration: duration } : null;
}

// VOE: JSON blob -> rot13 -> strip junk markers -> b64 -> shift(-3) -> reverse -> b64 -> JSON.
function voeDecode(s) {
    s = s.replace(/[a-zA-Z]/g, function (ch) {
        var base = ch <= 'Z' ? 65 : 97;
        return String.fromCharCode((ch.charCodeAt(0) - base + 13) % 26 + base);
    });
    ['@$', '^^', '~@', '%?', '*~', '!!', '#&'].forEach(function (p) { s = s.split(p).join(''); });
    s = atob(s);
    var shifted = '';
    for (var i = 0; i < s.length; i++) shifted += String.fromCharCode(s.charCodeAt(i) - 3);
    s = atob(shifted.split('').reverse().join(''));
    try { s = decodeURIComponent(escape(s)); } catch (_) {}
    return JSON.parse(s);
}

async function extractVoe(url, referer) {
    var res = await hostFetch(url, { headers: { Referer: referer } });
    var html = await res.text();
    var finalUrl = res.url || url;
    if (html.indexOf('application/json') < 0) {
        var redir = html.match(/window\.location\.href\s*=\s*['"]([^'"]+)['"]/);
        if (redir) {
            finalUrl = redir[1];
            res = await hostFetch(finalUrl, { headers: { Referer: referer } });
            html = await res.text();
            finalUrl = res.url || finalUrl;
        }
    }
    var m = html.match(/<script type="application\/json">\s*\[\s*"([^"]+)"\s*\]/);
    if (!m) return null;
    var data = voeDecode(m[1]);
    var origin = hostOrigin(finalUrl);
    var subs = (Array.isArray(data.captions) ? data.captions : []).map(function (c) {
        return { url: absUrl(c.file || c.src, finalUrl), name: c.label || 'Subtitle', language: c.language || c.lang || (c.label || '').slice(0, 2).toLowerCase() };
    }).filter(function (c) { return /^https?:/.test(c.url); });
    var out = [];
    var headers = { Referer: origin + '/', Origin: origin, 'User-Agent': HOST_UA };
    if (data.source) out.push({ url: data.source, type: 'm3u8', headers: headers, subtitles: subs, fileName: data.title || '' });
    if (data.direct_access_url) out.push({ url: data.direct_access_url, type: 'mp4', headers: headers, subtitles: subs, fileName: data.title || '', tag: 'MP4' });
    return out;
}

async function extractDood(url, referer) {
    var res = await hostFetch(url, { headers: { Referer: referer } });
    var html = await res.text();
    var finalUrl = res.url || url;
    var origin = hostOrigin(finalUrl);
    var pass = html.match(/\/pass_md5\/[^'"\s]+/);
    if (!pass) return null;
    var token = pass[0].split('/').pop();
    var r2 = await hostFetch(origin + pass[0], { headers: { Referer: finalUrl } });
    var base = (await r2.text()).trim();
    if (!/^https?:\/\//.test(base)) return null;
    var chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789', rnd = '';
    for (var i = 0; i < 10; i++) rnd += chars.charAt(Math.floor(Math.random() * chars.length));
    var title = ((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '').replace(/\s*-\s*DoodStream\s*$/i, '').trim();
    if (/^[a-z0-9]{12,}$/i.test(title)) title = ''; // upload id, not a name
    return [{ url: base + rnd + '?token=' + token + '&expiry=' + Date.now(), type: 'mp4', headers: { Referer: origin + '/', 'User-Agent': HOST_UA }, subtitles: [], fileName: title }];
}

async function extractMixdrop(url, referer) {
    var res = await hostFetch(url, { headers: { Referer: referer } });
    var html = await res.text();
    var finalUrl = res.url || url;
    var code = unpackAll(html);
    var w = code.match(/MDCore\.wurl\s*=\s*"([^"]+)"/);
    if (!w) return null;
    var origin = hostOrigin(finalUrl);
    var subs = [];
    var rs = code.match(/MDCore\.remotesub\s*=\s*"([^"]+)"/);
    if (rs && rs[1].trim()) subs.push({ url: absUrl(decodeURIComponent(rs[1]), finalUrl), name: 'Subtitle', language: 'und' });
    var title = ((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '').replace(/^\s*MixDrop\s*-\s*Watch\s*/i, '').trim();
    return [{ url: absUrl(w[1], finalUrl), type: 'mp4', headers: { Referer: origin + '/', 'User-Agent': HOST_UA }, subtitles: subs, fileName: title }];
}

async function extractJwHost(url, referer) {
    var res = await hostFetch(url, { headers: { Referer: referer } });
    var html = await res.text();
    var finalUrl = res.url || url;
    var r = extractJwPlayer(html, finalUrl);
    if (!r) return null;
    var origin = hostOrigin(finalUrl);
    r.type = /\.m3u8/.test(r.url) ? 'm3u8' : 'mp4';
    r.headers = { Referer: origin + '/', Origin: origin, 'User-Agent': HOST_UA };
    return [r];
}

function hostKind(url, hint) {
    var s = (String(hint || '') + ' ' + String(url || '')).toLowerCase();
    if (/voe|walterprettytheir|caseyseemavoid|goofy-banana/.test(s)) return 'voe';
    if (/dood|playmogo|d0o0d|ds2play|dooood|vide0|myvidplay/.test(s)) return 'dood';
    if (/mixdrop|mxdrop|mixdrp|m1xdrop/.test(s)) return 'mixdrop';
    if (/netu|hqq|waaw/.test(s)) return 'netu';
    return 'jw';
}

function hostLabel(url, hint) {
    var k = hostKind(url, hint);
    if (k === 'voe') return 'VOE';
    if (k === 'dood') return 'DoodStream';
    if (k === 'mixdrop') return 'MixDrop';
    var s = (String(hint || '') + ' ' + String(url || '')).toLowerCase();
    if (/dropload|dr0pstream|dropcdn/.test(s)) return 'Dropload';
    if (/supervideo|superplayer|supercdn/.test(s)) return 'SuperVideo';
    if (/uqload/.test(s)) return 'Uqload';
    try { return new URL(url).hostname.replace(/^www\./, ''); } catch (_) { return 'Server'; }
}

// Returns [{url,type,headers,subtitles,fileName,tag?}] or [] for one embed URL.
async function extractHost(url, referer, hint) {
    try {
        var kind = hostKind(url, hint);
        var r = null;
        if (kind === 'netu') return []; // hqq/netu needs reCAPTCHA: not supported
        if (kind === 'voe') r = await extractVoe(url, referer);
        else if (kind === 'dood') r = await extractDood(url, referer);
        else if (kind === 'mixdrop') r = await extractMixdrop(url, referer);
        else r = await extractJwHost(url, referer);
        return Array.isArray(r) ? r : [];
    } catch (_) { return []; }
}

// Cheap liveness check: HLS must start with #EXTM3U, files must answer 200/206.
async function hostAlive(stream) {
    try {
        if (stream.type === 'm3u8') {
            var r = await hostFetch(stream.url, { headers: stream.headers }, 7000);
            if (!r.ok) return false;
            return (await r.text()).replace(/^﻿/, '').trimStart().indexOf('#EXTM3U') === 0;
        }
        var h = Object.assign({}, stream.headers, { Range: 'bytes=0-1' });
        var r2 = await hostFetch(stream.url, { headers: h }, 7000);
        return r2.status === 200 || r2.status === 206;
    } catch (_) { return false; }
}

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
