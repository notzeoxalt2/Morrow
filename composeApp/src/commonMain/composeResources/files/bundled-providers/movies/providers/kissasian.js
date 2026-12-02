// KissAsian (kissasian.com.gr) + MyAsianTV (myasiantv.com.bz) — Asian dramas and movies, English subtitles. 2026-12.
// KissAsian posts use the dramavibe player (HLS on cdn.dramav2.xyz / cdn.drama3.click, SRT subtitles from
// storage.dramavibe.cfd); MyAsianTV posts list Vidmoly / StreamWish players via zumivids.com.
// Matching: "Title (Year) Episode N" with the TMDB year (season air year for later seasons).
'use strict';

// ---------------------------------------------------------------------------
// Hoster extractors (2026-12). Each takes an embed page URL and returns playable
// media: [{ url, type: 'm3u8'|'mp4', quality, headers, subtitles, host, label }].
// Dead files and expired links come back as [] and are dropped by the caller.
// ---------------------------------------------------------------------------

var BROWSER_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

function withTimeout(promise, ms) {
  return new Promise(function (resolve, reject) {
    var timer = setTimeout(function () { reject(new Error('timeout')); }, ms);
    promise.then(function (v) { clearTimeout(timer); resolve(v); }, function (e) { clearTimeout(timer); reject(e); });
  });
}

// fetch with a hard timeout and a browser User-Agent unless one is given.
function httpGet(url, options, ms) {
  var opts = Object.assign({}, options || {});
  opts.headers = Object.assign({ 'User-Agent': BROWSER_UA }, opts.headers || {});
  var limit = ms || 10000;
  opts.timeoutMs = limit;
  return withTimeout(fetch(url, opts), limit);
}

function httpText(url, headers, ms) {
  return httpGet(url, { headers: headers || {} }, ms).then(function (res) {
    if (!res.ok) throw new Error('HTTP ' + res.status + ' ' + url);
    return res.text().then(function (text) { return { text: text, url: res.url || url }; });
  });
}

function decodeEntities(s) {
  return String(s || '')
    .replace(/&#(\d+);/g, function (m, n) { return String.fromCharCode(parseInt(n, 10)); })
    .replace(/&#x([0-9a-f]+);/gi, function (m, n) { return String.fromCharCode(parseInt(n, 16)); })
    .replace(/&quot;/g, '"').replace(/&#039;|&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>')
    .replace(/&nbsp;/g, ' ').replace(/&amp;/g, '&');
}

function absoluteUrl(url, base) {
  if (!url) return '';
  url = decodeEntities(String(url).trim());
  if (url.indexOf('//') === 0) return 'https:' + url;
  try { return new URL(url, base).href; } catch (_) { return url; }
}

function originOf(url) {
  try { return new URL(url).origin; } catch (_) { return ''; }
}

function hostOf(url) {
  try { return new URL(url).hostname.replace(/^www\./, '').toLowerCase(); } catch (_) { return ''; }
}

// Every <iframe src> / data-src / data-video URL in a page, deduplicated.
function collectEmbedUrls(html, base) {
  var out = [];
  var re = /<iframe\b[^>]*?\s(?:data-src|src)\s*=\s*["']([^"']+)["']/gi;
  var m;
  while ((m = re.exec(html))) out.push(absoluteUrl(m[1], base));
  var re2 = /data-(?:video|embed|src|url)\s*=\s*["'](https?:\/\/[^"']+|\/\/[^"']+)["']/gi;
  while ((m = re2.exec(html))) out.push(absoluteUrl(m[1], base));
  return out.filter(function (u, i) { return /^https?:\/\//.test(u) && out.indexOf(u) === i; });
}

// Dean Edwards packer: eval(function(p,a,c,k,e,d){...}('payload',radix,count,'w|o|r|d|s'.split('|'),0,{}))
function unpackPacked(source) {
  var m = /\}\s*\(\s*'((?:[^'\\]|\\.)*)'\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*'((?:[^'\\]|\\.)*)'\.split\('\|'\)/.exec(source);
  if (!m) return '';
  var payload = m[1].replace(/\\'/g, "'").replace(/\\\\/g, '\\');
  var radix = parseInt(m[2], 10);
  var count = parseInt(m[3], 10);
  var words = m[4].split('|');
  function toBase(n) {
    var head = n < radix ? '' : toBase(Math.floor(n / radix));
    var d = n % radix;
    return head + (d > 35 ? String.fromCharCode(d + 29) : d.toString(36));
  }
  var dict = {};
  while (count--) { var key = toBase(count); dict[key] = words[count] || key; }
  return payload.replace(/\b\w+\b/g, function (w) { return Object.prototype.hasOwnProperty.call(dict, w) ? dict[w] : w; });
}

// Page HTML plus every unpacked eval(p,a,c,k,e,d) block in it.
function expandPacked(html) {
  var parts = [html];
  var idx = -1;
  while ((idx = html.indexOf('eval(function(p,a,c,k,e,', idx + 1)) >= 0) {
    var code = unpackPacked(html.slice(idx, idx + 400000));
    if (code) parts.push(code);
  }
  return parts.join('\n');
}

function qualityFromText(text) {
  var m = /\b(2160|1440|1080|720|576|480|360|240)p\b/i.exec(String(text || ''));
  if (m) return m[1] + 'p';
  if (/\b4k\b|uhd/i.test(text || '')) return '2160p';
  return '';
}

function languageCode(label) {
  var s = String(label || '').toLowerCase();
  var map = { english: 'en', eng: 'en', en: 'en', hindi: 'hi', hin: 'hi', tamil: 'ta', tam: 'ta', telugu: 'te', malayalam: 'ml', kannada: 'kn',
    korean: 'ko', japanese: 'ja', chinese: 'zh', spanish: 'es', arabic: 'ar', indonesian: 'id', malay: 'ms', thai: 'th', vietnamese: 'vi', french: 'fr', portuguese: 'pt' };
  if (map[s]) return map[s];
  for (var k in map) if (s.indexOf(k) === 0) return map[k];
  return s.length === 2 ? s : 'und';
}

// JWPlayer-style tracks:[{file:"..",label:"English",kind:"captions"}] -> Morrow subtitles.
function jwSubtitles(code, base, headers) {
  var subs = [];
  var re = /\{\s*file\s*:\s*["']([^"']+\.(?:vtt|srt)[^"']*)["']\s*,\s*label\s*:\s*["']([^"']*)["']\s*,\s*kind\s*:\s*["'](?:captions|subtitles)["']/gi;
  var m;
  while ((m = re.exec(code))) {
    var url = absoluteUrl(m[1], base);
    if (subs.some(function (s) { return s.url === url; })) continue;
    subs.push({ url: url, language: languageCode(m[2]), name: m[2] || 'Subtitle', headers: headers });
  }
  return subs;
}

// Is the media URL alive? HLS must answer with a playlist, files with non-HTML bytes.
function probeMedia(stream) {
  var headers = Object.assign({}, stream.headers || {});
  if (stream.type === 'm3u8') {
    return httpGet(stream.url, { headers: headers }, 6000).then(function (res) {
      if (!res.ok) return false;
      return res.text().then(function (t) { return /^\s*#EXTM3U/.test(t.replace(/^\ufeff/, '')); });
    }).catch(function () { return false; });
  }
  headers.Range = 'bytes=0-1';
  return httpGet(stream.url, { headers: headers }, 6000).then(function (res) {
    var type = String(res.headers.get('content-type') || '').toLowerCase();
    return (res.status === 200 || res.status === 206) && type.indexOf('text/html') < 0 && type.indexOf('json') < 0;
  }).catch(function () { return false; });
}

// --- VOE (voe.sx, embedshare.xyz/e/, and its rotating mirror domains) ---
function voeDecode(encoded) {
  var t = encoded.replace(/[a-zA-Z]/g, function (c) {
    var base = c <= 'Z' ? 65 : 97;
    return String.fromCharCode((c.charCodeAt(0) - base + 13) % 26 + base);
  });
  ['@$', '^^', '~@', '%?', '*~', '!!', '#&'].forEach(function (junk) { t = t.split(junk).join(''); });
  t = atob(t);
  var shifted = '';
  for (var i = 0; i < t.length; i++) shifted += String.fromCharCode(t.charCodeAt(i) - 3);
  t = atob(shifted.split('').reverse().join(''));
  try { t = decodeURIComponent(escape(t)); } catch (_) {}
  return JSON.parse(t);
}

async function extractVoe(embedUrl, referer) {
  var page = await httpText(embedUrl, { Referer: referer || '' });
  // voe.sx answers with a JS redirect to the current mirror domain.
  var hop = /window\.location\.href\s*=\s*'(https?:\/\/[^']+\/e\/[^']+)'/.exec(page.text);
  if (hop && !/application\/json/.test(page.text)) page = await httpText(hop[1], { Referer: embedUrl });
  var m = /<script type="application\/json">\s*\[\s*"([^"]+)"/.exec(page.text);
  if (!m) return [];
  var data = voeDecode(m[1]);
  var origin = originOf(page.url);
  var headers = { Referer: origin + '/', Origin: origin, 'User-Agent': BROWSER_UA };
  var subs = (Array.isArray(data.captions) ? data.captions : []).map(function (c) {
    return { url: absoluteUrl(c.file || c.src, origin), language: languageCode(c.label || c.language), name: c.label || 'Subtitle', headers: headers };
  }).filter(function (s) { return /^https?:/.test(s.url); });
  var label = data.title || '';
  var out = [];
  if (data.source) out.push({ url: data.source, type: 'm3u8', quality: qualityFromText(label), headers: headers, subtitles: subs, host: 'VOE', label: label });
  if (data.direct_access_allowed && data.direct_access_url) out.push({ url: data.direct_access_url, type: 'mp4', quality: qualityFromText(label), headers: headers, subtitles: subs, host: 'VOE MP4', label: label });
  return out;
}

// --- StreamWish / VidHide / FileMoon family (packed jwplayer page, "var links={hls2,hls3,hls4}") ---
var HG_REDIRECT_HOSTS = ['hglink.to', 'dhcplay.com', 'hgcloud.to'];
async function extractPackedPlayer(embedUrl, referer) {
  var url = embedUrl;
  // hglink.to & co. only hold a JS hop to a random mirror; go to the mirror directly.
  if (HG_REDIRECT_HOSTS.indexOf(hostOf(url)) >= 0) url = url.replace(/^https?:\/\/[^/]+/, 'https://hanerix.com');
  // FileMoon-style /d/ download pages share the /e/ player (VidHide keeps its /v/ player).
  url = url.replace(/\/(?:d|f|download)\/([a-z0-9]{8,})/i, '/e/$1');
  var page = await httpText(url, { Referer: referer || '' });
  // An unknown host may be a VOE mirror (redirect stub or encoded JSON config).
  if (/<script type="application\/json">\s*\["|VOE \|/.test(page.text) || /window\.location\.href\s*=\s*'https?:\/\/[^']+\/e\/[^']+'/.test(page.text)) {
    return extractVoe(url, referer);
  }
  var origin = originOf(page.url);
  var code = expandPacked(page.text);
  var title = decodeEntities((/<title>([^<]*)<\/title>/i.exec(page.text) || [])[1] || '');
  var headers = { Referer: origin + '/', Origin: origin, 'User-Agent': BROWSER_UA };
  var subs = jwSubtitles(code, origin, headers);
  var urls = [];
  var links = /links\s*=\s*(\{[^}]*\})/.exec(code);
  if (links) {
    try {
      var obj = JSON.parse(links[1]);
      ['hls4', 'hls3', 'hls2'].forEach(function (k) { if (obj[k]) urls.push(absoluteUrl(obj[k], page.url)); });
    } catch (_) {}
  }
  var re = /(?:file|src)\s*:\s*["']([^"']+\.(?:m3u8|txt|mp4)(?:\?[^"']*)?)["']/gi;
  var m;
  while ((m = re.exec(code))) urls.push(absoluteUrl(m[1], page.url));
  urls = urls.filter(function (u, i) { return /^https?:/.test(u) && urls.indexOf(u) === i && !/\.(?:jpg|png|vtt)(\?|$)/i.test(u); });
  return urls.map(function (u) {
    return { url: u, type: /\.mp4(\?|$)/i.test(u) ? 'mp4' : 'm3u8', quality: qualityFromText(title), headers: headers, subtitles: subs, host: hostLabel(origin), label: title };
  });
}

// --- Vidmoly (plain jwplayer sources:[{file:'...m3u8'}]) ---
async function extractVidmoly(embedUrl, referer) {
  var id = (/(?:embed-|\/[wv]\/)([a-z0-9]+)/i.exec(embedUrl) || [])[1];
  if (!id) return [];
  // vidmoly.to/.me/.net/.org all forward to vidmoly.biz; ask it directly.
  var candidates = ['https://vidmoly.biz/embed-' + id + '.html'];
  if (hostOf(embedUrl) !== 'vidmoly.biz') candidates.push(embedUrl.replace(/^\/\//, 'https://'));
  for (var i = 0; i < candidates.length; i++) {
    try {
      var page = await httpText(candidates[i], { Referer: referer || '' }, 9000);
      var file = /sources\s*:\s*\[\s*\{\s*file\s*:\s*["']([^"']+)["']/.exec(page.text);
      if (!file) continue;
      var origin = originOf(page.url);
      var headers = { Referer: origin + '/', Origin: origin, 'User-Agent': BROWSER_UA };
      var title = decodeEntities((/<title>([^<]*)<\/title>/i.exec(page.text) || [])[1] || '');
      return [{ url: absoluteUrl(file[1], page.url), type: /\.mp4(\?|$)/i.test(file[1]) ? 'mp4' : 'm3u8', quality: qualityFromText(title), headers: headers,
        subtitles: jwSubtitles(page.text, origin, headers), host: 'Vidmoly', label: title }];
    } catch (_) {}
  }
  return [];
}

// --- Streamtape: the real link is assembled from string pieces into #robotlink/#ideoolink ---
async function extractStreamtape(embedUrl, referer) {
  var id = (/\/(?:e|v)\/([A-Za-z0-9]+)/.exec(embedUrl) || [])[1];
  if (!id) return [];
  var page = await httpText('https://streamtape.com/e/' + id + '/', { Referer: referer || '' });
  if (/Video not found/i.test(page.text)) return [];
  var re = /innerHTML\s*=\s*(["'])(.*?)\1\s*\+\s*(?:''\s*\+\s*)?\('([^']+)'\)((?:\.substring\(\d+\))+)/g;
  var m, last = '';
  while ((m = re.exec(page.text))) {
    var tail = m[3];
    (m[4].match(/\d+/g) || []).forEach(function (n) { tail = tail.substring(parseInt(n, 10)); });
    last = m[2] + tail;
  }
  if (!last) return [];
  var getUrl = 'https:' + (last.indexOf('//') === 0 ? last : '/' + last) + '&stream=1';
  var headers = { Referer: 'https://streamtape.com/', 'User-Agent': BROWSER_UA };
  var finalUrl = getUrl;
  try {
    var res = await httpGet(getUrl, { headers: headers, redirect: 'manual' }, 8000);
    var loc = res.headers.get('location');
    if (loc) finalUrl = absoluteUrl(loc, getUrl);
  } catch (_) {}
  var title = decodeEntities((/<meta name="og:title" content="([^"]*)"/i.exec(page.text) || /<title>([^<]*)/i.exec(page.text) || [])[1] || '');
  return [{ url: finalUrl, type: 'mp4', quality: qualityFromText(title), headers: headers, subtitles: [], host: 'Streamtape', label: title }];
}

// --- MixDrop: packed MDCore.wurl ---
async function extractMixdrop(embedUrl, referer) {
  var id = (/\/(?:e|f)\/([a-z0-9]+)/i.exec(embedUrl) || [])[1];
  if (!id) return [];
  var page = await httpText(originOf(embedUrl) + '/e/' + id, { Referer: referer || '' });
  var code = expandPacked(page.text);
  var wurl = /MDCore\.wurl\s*=\s*"([^"]+)"/.exec(code);
  if (!wurl) return [];
  var origin = originOf(page.url);
  var headers = { Referer: origin + '/', 'User-Agent': BROWSER_UA };
  var subs = [];
  var remote = /MDCore\.remotesub\s*=\s*"([^"]+)"/.exec(code);
  if (remote && /^https?:|^\/\//.test(remote[1])) subs.push({ url: absoluteUrl(remote[1], origin), language: 'en', name: 'Subtitle', headers: headers });
  var title = decodeEntities((/<title>([^<]*)<\/title>/i.exec(page.text) || [])[1] || '');
  return [{ url: absoluteUrl(wurl[1], origin), type: 'mp4', quality: qualityFromText(title), headers: headers, subtitles: subs, host: 'MixDrop', label: title }];
}

// --- DoodStream (dood.*, doods.pro, playmogo.com, d0000d...): /pass_md5/ + random tail + token ---
async function extractDood(embedUrl, referer) {
  var id = (/\/(?:e|d)\/([a-z0-9]+)/i.exec(embedUrl) || [])[1];
  if (!id) return [];
  var page = await httpText(originOf(embedUrl) + '/e/' + id, { Referer: referer || '' });
  var pass = /\$\.get\('(\/pass_md5\/[^']+)'/.exec(page.text);
  var token = /token=([a-z0-9]+)/i.exec(page.text);
  if (!pass || !token) return [];
  var origin = originOf(page.url);
  var base = (await httpText(origin + pass[1], { Referer: page.url }, 8000)).text.trim();
  if (!/^https?:\/\//.test(base)) return [];
  var chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  var tail = '';
  for (var i = 0; i < 10; i++) tail += chars.charAt(Math.floor(Math.random() * chars.length));
  var title = decodeEntities((/<title>([^<]*)<\/title>/i.exec(page.text) || [])[1] || '').replace(/\s*-\s*DoodStream.*$/i, '');
  var headers = { Referer: origin + '/', 'User-Agent': BROWSER_UA };
  return [{ url: base + tail + '?token=' + token[1] + '&expiry=' + Date.now(), type: 'mp4', quality: qualityFromText(title), headers: headers, subtitles: [], host: 'DoodStream', label: title }];
}

// --- ok.ru: data-options -> flashvars.metadata (HLS manifest + MP4 renditions) ---
async function extractOkru(embedUrl) {
  var id = (/videoembed\/(\d+)/.exec(embedUrl) || /video\/(\d+)/.exec(embedUrl) || [])[1];
  if (!id) return [];
  var page = await httpText('https://ok.ru/videoembed/' + id, {});
  var opt = /data-options="([^"]+)"/.exec(page.text);
  if (!opt) return [];
  var options = JSON.parse(decodeEntities(opt[1]));
  var meta = options.flashvars && options.flashvars.metadata;
  if (typeof meta === 'string') meta = JSON.parse(meta);
  // Deleted/blocked videos carry no movie status "OK" and no URLs.
  if (!meta || !meta.movie || meta.movie.status !== 'OK') return [];
  var title = meta.movie.title || '';
  var headers = { Referer: 'https://ok.ru/', 'User-Agent': BROWSER_UA };
  var out = [];
  // ok.ru signs its CDN URLs for this client; some CDN pools (vkuser.net) are unreachable from
  // some networks, so the signed metadata is trusted instead of probing the CDN (trusted: true).
  if (meta.hlsManifestUrl) out.push({ url: meta.hlsManifestUrl, type: 'm3u8', quality: '', headers: headers, subtitles: [], host: 'OK.ru', label: title, trusted: true });
  var names = { full: '1080p', hd: '720p', sd: '480p', low: '360p', lowest: '240p', mobile: '144p' };
  var videos = (meta.videos || []).filter(function (v) { return v && v.url && names[v.name]; });
  if (videos.length) {
    var best = videos[videos.length - 1];
    out.push({ url: best.url, type: 'mp4', quality: names[best.name], headers: headers, subtitles: [], host: 'OK.ru MP4', label: title, trusted: true });
  }
  return out;
}

// --- Vimeo player: /video/{id}/config -> HLS CDN url + text tracks ---
async function extractVimeo(embedUrl, referer) {
  if (/\.m3u8(\?|$)/.test(embedUrl)) return [{ url: embedUrl, type: 'm3u8', quality: '', headers: { 'User-Agent': BROWSER_UA }, subtitles: [], host: 'Vimeo', label: '' }];
  var id = (/video\/(\d+)/.exec(embedUrl) || [])[1];
  if (!id) return [];
  var res = await httpGet('https://player.vimeo.com/video/' + id + '/config', { headers: { Referer: referer || 'https://player.vimeo.com/' } }, 9000);
  if (!res.ok) return [];
  var cfg = await res.json();
  var hls = cfg && cfg.request && cfg.request.files && cfg.request.files.hls;
  if (!hls || !hls.cdns) return [];
  var cdn = hls.cdns[hls.default_cdn] || hls.cdns[Object.keys(hls.cdns)[0]];
  if (!cdn || !cdn.url) return [];
  var headers = { Referer: 'https://player.vimeo.com/', 'User-Agent': BROWSER_UA };
  var subs = ((cfg.request && cfg.request.text_tracks) || []).map(function (t) {
    return { url: absoluteUrl(t.url, 'https://player.vimeo.com'), language: languageCode(t.lang), name: t.label || t.lang || 'Subtitle', headers: headers };
  });
  return [{ url: cdn.url, type: 'm3u8', quality: '', headers: headers, subtitles: subs, host: 'Vimeo', label: (cfg.video && cfg.video.title) || '' }];
}

// --- GXPlayer (watch.gxplayer.xyz/watch?v=ID): page JSON -> /m3u8/{uid}/{md5}/master.txt ---
async function extractGxplayer(embedUrl, referer) {
  var page = await httpText(embedUrl, { Referer: referer || '' });
  var m = /var video\s*=\s*(\{[\s\S]*?\});/.exec(page.text);
  if (!m) return [];
  var video = JSON.parse(m[1]);
  if (!video.uid || !video.md5 || String(video.status) !== '1') return [];
  var origin = originOf(page.url);
  var url = origin + '/m3u8/' + video.uid + '/' + video.md5 + '/master.txt?s=1&id=' + video.id + '&cache=' + video.status;
  var headers = { Referer: page.url, Origin: origin, 'User-Agent': BROWSER_UA };
  var subs = [];
  if (Array.isArray(video.subtitles)) video.subtitles.forEach(function (s) {
    if (s && s.file) subs.push({ url: absoluteUrl(s.file, origin), language: languageCode(s.label), name: s.label || 'Subtitle', headers: headers });
  });
  return [{ url: url, type: 'm3u8', quality: qualityFromText(video.title), headers: headers, subtitles: subs, host: 'GXPlayer', label: video.title || '' }];
}

function hostLabel(url) {
  var h = hostOf(url);
  return h ? h.split('.').slice(-2, -1)[0].replace(/^./, function (c) { return c.toUpperCase(); }) : 'Embed';
}

// Pick the extractor from the embed host; unknown hosts get the generic packed-player reader.
function extractorFor(url) {
  var h = hostOf(url);
  if (/(^|\.)ok\.ru$/.test(h)) return extractOkru;
  if (/vimeo\.com$/.test(h)) return extractVimeo;
  if (/vidmoly\./.test(h)) return extractVidmoly;
  if (/streamtape|strtape|stape|tapecontent|streamta\.pe/.test(h)) return extractStreamtape;
  if (/mixdrop|m1xdrop|mxdrop/.test(h)) return extractMixdrop;
  if (/^dood|^d0+d|doods\.|playmogo|ds2play|dooood|vidply/.test(h)) return extractDood;
  if (/gxplayer/.test(h)) return extractGxplayer;
  if (/(^|\.)voe\.sx$|embedshare\.xyz$/.test(h)) return extractVoe;
  return extractPackedPlayer;
}

// Resolve one embed into live streams (dead/expired links are dropped).
async function resolveEmbed(url, referer) {
  if (/\.(m3u8)(\?|$)/i.test(url) && !/vimeo/.test(url)) {
    var direct = { url: url, type: 'm3u8', quality: '', headers: { 'User-Agent': BROWSER_UA }, subtitles: [], host: hostLabel(url), label: '' };
    return (await probeMedia(direct)) ? [direct] : [];
  }
  try {
    var streams = await withTimeout(extractorFor(url)(url, referer), 15000);
    var checks = await Promise.all(streams.map(function (s) { return s.trusted ? true : probeMedia(s); }));
    return streams.filter(function (s, i) { return checks[i]; });
  } catch (_) {
    return [];
  }
}

// ---------------------------------------------------------------------------
// TMDB + title matching helpers
// ---------------------------------------------------------------------------

var TMDB_KEY = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim())
  || '439c478a771f35c05022f9feabcca01c';

function tmdbGet(path) {
  var sep = path.indexOf('?') >= 0 ? '&' : '?';
  return httpGet('https://api.themoviedb.org/3' + path + sep + 'api_key=' + TMDB_KEY, { headers: { Accept: 'application/json' } }, 9000)
    .then(function (res) { if (!res.ok) throw new Error('TMDB ' + res.status); return res.json(); });
}

// Lowercase ASCII words only: "Dilwale Dulhania Le Jayenge!" -> "dilwale dulhania le jayenge".
function normTitle(s) {
  return decodeEntities(s).toLowerCase()
    .normalize('NFKD').replace(/[\u0300-\u036f]/g, '')
    .replace(/&/g, ' and ').replace(/['\u2019`.]/g, '')
    .replace(/[^a-z0-9]+/g, ' ').trim();
}

// Generic hoster page titles ("Embed", "Loading...") add nothing to the stream title.
function streamTitle(base, s) {
  var bits = [base];
  var label = decodeEntities(s.label || '').replace(/%20/g, ' ').trim();
  if (label.length >= 6 && !/^(embed|loading|watch|video)\b/i.test(label) && normTitle(label) !== normTitle(base)) bits.push(label.slice(0, 120));
  return bits.join('\n');
}

function uniq(list) {
  return list.filter(function (x, i) { return x && list.indexOf(x) === i; });
}

// ---------------------------------------------------------------------------
// KissAsian (kissasian.com.gr, "alidramacool" theme): every drama episode and movie is a post
// "Queen of Tears (2024) Episode 3" (movies are "Exhuma (2024) Episode 1") whose player is
// catalog.dramavibe.cfd/player_embed.php?episode={id}:
//   /player_source.php?episode={id} -> {list:[CDN HLS...]}, subtitles from storage.dramavibe.cfd.
// MyAsianTV (myasiantv.com.bz) posts "Queen of Tears (2024) Ep 3 Eng Sub" embed zumivids.com,
// which lists Vidmoly / StreamWish (hglink) players; those are added when alive.
// (dramahood.mom, the third site on this theme, only iframes TMDB embed APIs we already cover.)
// ---------------------------------------------------------------------------

var SITE = 'https://kissasian.com.gr';
var MIRROR = 'https://myasiantv.com.bz';
var PROVIDER = 'KissAsian';

function slugify(s) {
  return decodeEntities(s).toLowerCase().normalize('NFKD').replace(/[\u0300-\u036f]/g, '')
    .replace(/['\u2019]/g, '').replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '');
}

// "Crash Season 2: Fury Road (2026) Episode 6" -> { base: 'crash season 2 fury road', year: 2026, ep: 6 }
// "Exhuma (2024) Full HD Movie"                -> { base: 'exhuma', year: 2024, ep: 0 }
function parsePostTitle(title) {
  var m = /^(.*?)\s*\((\d{4})\)\s*(?:(?:Episode|Ep)\.?\s*(\d+))?/i.exec(decodeEntities(title || '').trim());
  if (!m) return null;
  return { base: normTitle(m[1]), year: parseInt(m[2], 10), ep: m[3] ? parseInt(m[3], 10) : 0 };
}

function titleMatches(post, want) {
  if (!post || Math.abs(post.year - want.year) > 1) return false;
  if (want.episode && post.ep !== want.episode) return false;
  return want.names.some(function (n) {
    if (want.season > 1) return post.base.indexOf(n) === 0 && new RegExp('\\bseason ' + want.season + '\\b').test(post.base);
    return post.base === n;
  });
}

async function wpSearch(site, query) {
  var res = await httpGet(site + '/wp-json/wp/v2/search?subtype=post&per_page=50&search=' + encodeURIComponent(query),
    { headers: { Accept: 'application/json' } }, 9000).catch(function () { return null; });
  if (!res || !res.ok) return [];
  var rows = await res.json().catch(function () { return []; });
  return Array.isArray(rows) ? rows : [];
}

// Try the predictable slug first, then the WordPress search.
async function findPost(site, slugs, query, want) {
  for (var i = 0; i < slugs.length; i++) {
    var page = await httpText(site + '/' + slugs[i] + '/', {}, 9000).catch(function () { return null; });
    var title = page && decodeEntities((/<title>([^<|]*)/i.exec(page.text) || [])[1] || '');
    if (page && titleMatches(parsePostTitle(title), want)) return page;
  }
  var rows = await wpSearch(site, query);
  var hit = rows.find(function (r) { return titleMatches(parsePostTitle(r.title), want); });
  return hit ? httpText(hit.url, {}, 9000).catch(function () { return null; }) : null;
}

async function dramavibeStreams(embedUrl) {
  var origin = originOf(embedUrl);
  var episodeId = (/episode=(\d+)/.exec(embedUrl) || [])[1];
  if (!episodeId) return [];
  var headers = { Referer: origin + '/', Origin: origin, 'User-Agent': BROWSER_UA };
  var embed = await httpText(embedUrl, { Referer: SITE + '/' }, 9000);
  var subApi = (/subApi\s*=\s*"([^"]+)"/.exec(embed.text) || [])[1];
  var label = decodeEntities((/<title>([^<]*)<\/title>/i.exec(embed.text) || [])[1] || '');
  var sourceRes = await httpGet(origin + '/player_source.php?episode=' + episodeId, { headers: { Accept: 'application/json', Referer: embedUrl } }, 9000);
  var source = sourceRes.ok ? await sourceRes.json() : null;
  if (!source || source.ok !== true || !Array.isArray(source.list)) return [];
  var subtitles = [];
  if (subApi) {
    var subRes = await httpGet(subApi.replace(/\\\//g, '/'), { headers: headers }, 8000).catch(function () { return null; });
    var list = subRes && subRes.ok ? await subRes.json().catch(function () { return []; }) : [];
    (Array.isArray(list) ? list : []).forEach(function (s) {
      if (s && s.url) subtitles.push({ url: s.url, language: languageCode(s.lang), name: (s.lang || 'Subtitle') + (s.format ? ' (' + s.format + ')' : ''), headers: headers });
    });
  }
  var streams = uniq(source.list).map(function (url, i) {
    return { url: url, type: 'm3u8', quality: '', headers: headers, subtitles: subtitles, host: 'DramaVibe' + (i ? ' ' + (i + 1) : ''), label: label };
  });
  var alive = await Promise.all(streams.map(probeMedia));
  return streams.filter(function (s, i) { return alive[i]; });
}

async function kissasianStreams(want) {
  var slugs = want.season > 1 ? [] : want.names.map(function (n) { return slugify(n) + '-' + want.year + '-episode-' + (want.episode || 1); });
  var query = want.title + (want.season > 1 ? ' season ' + want.season : '') + ' episode ' + (want.episode || 1);
  var page = await findPost(SITE, uniq(slugs).slice(0, 2), query, Object.assign({}, want, { episode: want.episode || 1 }));
  if (!page) return [];
  var players = collectEmbedUrls(page.text, SITE).filter(function (u) { return /player_embed\.php\?episode=\d+/.test(u); });
  var results = await Promise.all(players.slice(0, 2).map(function (u) { return dramavibeStreams(u).catch(function () { return []; }); }));
  // Movies are stored as "Episode 1"; that player label would only confuse.
  return [].concat.apply([], results).map(function (s) { return want.episode ? s : Object.assign({}, s, { label: '' }); });
}

async function myasiantvStreams(want) {
  var slugs = want.season > 1 ? [] : want.names.map(function (n) {
    return slugify(n) + '-' + want.year + (want.episode ? '-ep-' + want.episode + '-eng-sub' : '-full-hd-movie');
  });
  var query = want.title + (want.season > 1 ? ' season ' + want.season : '');
  var page = await findPost(MIRROR, uniq(slugs).slice(0, 1), query, want);
  if (!page) return [];
  var players = collectEmbedUrls(page.text, MIRROR).filter(function (u) { return /zumivids\.com\/embed\//.test(u); });
  if (!players.length) return [];
  var list = await httpText(players[0], { Referer: MIRROR + '/' }, 9000).catch(function () { return null; });
  if (!list) return [];
  var embeds = collectEmbedUrls(list.text, players[0]).filter(function (u) { return u !== players[0]; });
  var resolved = await Promise.all(embeds.slice(0, 4).map(function (u) { return resolveEmbed(u, 'https://zumivids.com/'); }));
  return [].concat.apply([], resolved);
}

async function getStreams(tmdbId, mediaType, season, episode) {
  var id = String(tmdbId || '').replace(/^tmdb:/, '');
  if (!/^\d+$/.test(id)) return [];
  var isTv = mediaType === 'tv' || mediaType === 'series';
  if (!isTv && mediaType !== 'movie') return [];
  season = Number(season); episode = Number(episode);
  if (isTv && (!(season >= 1) || !(episode >= 1))) return [];
  try {
    var info = await tmdbGet('/' + (isTv ? 'tv' : 'movie') + '/' + id);
    var title = info.name || info.title || '';
    var date = info.first_air_date || info.release_date || '';
    if (isTv && season > 1) {
      var s = (info.seasons || []).find(function (x) { return x.season_number === season; });
      if (s && s.air_date) date = s.air_date;
    }
    var want = {
      title: title,
      names: uniq([normTitle(title), normTitle(info.original_name || info.original_title)]),
      year: parseInt(String(date).slice(0, 4), 10) || 0,
      season: isTv ? season : 0,
      episode: isTv ? episode : 0
    };
    if (!want.year || !want.names.length) return [];
    var groups = await Promise.all([
      kissasianStreams(want).catch(function () { return []; }),
      myasiantvStreams(want).catch(function () { return []; })
    ]);
    var label = title + ' (' + want.year + ')' + (isTv ? ' · ' + (season > 1 ? 'S' + season + ' ' : '') + 'E' + episode : '');
    var lang = info.original_language || 'und';
    var out = [].concat.apply([], groups).map(function (s) {
      return {
        name: PROVIDER + ' · ' + s.host + ' · Eng Sub',
        title: streamTitle(label, s),
        url: s.url,
        type: s.type,
        quality: s.quality || 'Auto',
        language: lang,
        provider: PROVIDER,
        headers: s.headers,
        subtitles: s.subtitles
      };
    });
    return out.filter(function (s, i) { return out.findIndex(function (t) { return t.url === s.url; }) === i; });
  } catch (_) {
    return [];
  }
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
