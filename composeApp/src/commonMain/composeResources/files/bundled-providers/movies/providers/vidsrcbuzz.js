// VidSrc.buzz 1.0.0 (2026-12) — the player behind 2embed.cc's default server
// (vidsrc.buzz, mirror videm.buzz). The embed page carries a signed query token; its
// api.php lists servers, mints a playable /_stream proxy URL per server and serves
// subtitles. Servers are filled in progressively ("more": true), so the list is polled
// a few times. Every playlist is fetched once to confirm it is a real HLS manifest.
const BUZZ_NAME = 'VidSrc.buzz';
const BUZZ_HOSTS = ['https://vidsrc.buzz', 'https://videm.buzz'];
const BUZZ_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

async function buzzFetch(url, options, timeoutMs) {
  let timer;
  try {
    return await Promise.race([
      fetch(url, Object.assign({ timeoutMs: timeoutMs || 10000 }, options || {})),
      new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout')), timeoutMs || 10000); })
    ]);
  } finally { if (timer !== undefined) clearTimeout(timer); }
}
const buzzSleep = ms => new Promise(r => setTimeout(r, ms));

function buzzLang(label) {
  const l = String(label || '').toLowerCase();
  const map = { english: 'en', hindi: 'hi', spanish: 'es', french: 'fr', german: 'de', italian: 'it', portuguese: 'pt', arabic: 'ar', russian: 'ru', turkish: 'tr', japanese: 'ja', korean: 'ko', chinese: 'zh', dutch: 'nl', polish: 'pl', indonesian: 'id', tamil: 'ta', telugu: 'te', kannada: 'kn', malayalam: 'ml', bengali: 'bn', marathi: 'mr' };
  for (const k of Object.keys(map)) if (l.indexOf(k) === 0) return map[k];
  return 'und';
}

function buzzQuality(manifest) {
  let best = 0;
  for (const m of manifest.matchAll(/RESOLUTION=\d+x(\d+)/g)) best = Math.max(best, Number(m[1]));
  if (!best) { const m = manifest.match(/\/(2160|1080|720|480|360)\//); if (m) best = Number(m[1]); }
  if (best >= 1600) return '2160p';
  if (best >= 790) return '1080p';
  if (best >= 520) return '720p';
  if (best >= 340) return '480p';
  return best ? best + 'p' : 'Auto';
}

async function buzzFromHost(host, isTv, id, s, e) {
  const embed = host + (isTv ? '/embed/tv/' + id + '/' + s + '/' + e : '/embed/movie/' + id);
  const pageHeaders = { 'User-Agent': BUZZ_UA, Accept: 'text/html,application/xhtml+xml,*/*;q=0.8', 'Accept-Language': 'en-US,en;q=0.9', Referer: 'https://www.2embed.cc/' };
  let page = await buzzFetch(embed, { headers: pageHeaders }, 12000);
  if (page.status === 403 || page.status === 429) { await buzzSleep(1200); page = await buzzFetch(embed, { headers: pageHeaders }, 12000); }
  if (!page.ok) return null;
  const html = await page.text();
  const qm = html.match(/var Q\s*=\s*(\{[\s\S]*?\});\s/);
  if (!qm) return null;
  const Q = JSON.parse(qm[1]);
  if (!Q || !Q.id || !Q.t) return null;
  const base = host + (((html.match(/<base href="([^"]+)"/) || [])[1]) || '/');
  const api = base + 'api.php?';
  const qs = 'type=' + Q.type + '&id=' + encodeURIComponent(Q.id) + '&s=' + Q.s + '&e=' + Q.e + '&t=' + encodeURIComponent(Q.t);
  const headers = { 'User-Agent': BUZZ_UA, Referer: embed };
  let info = Q.ssr && Q.ssr.status === 'ok' ? Q.ssr : null;
  // The server list grows while the site harvests sources; poll briefly.
  for (let i = 0; i < 4 && (!info || info.more || info.harvest); i++) {
    if (i) await buzzSleep(1500);
    try {
      const r = await buzzFetch(api + 'a=sources&' + qs, { headers }, 10000);
      if (!r.ok) break;
      const j = await r.json();
      if (j.status === 'ok' && Array.isArray(j.servers)) info = j;
      if (!j.more && !j.harvest) break;
    } catch (_) { break; }
  }
  if (!info || !Array.isArray(info.servers) || !info.servers.length) return null;
  const title = String(info.title || '');
  // TV titles read "<Show> Season S Episode E"; reject anything else.
  if (isTv && !new RegExp('Season\\s+' + s + '\\s+Episode\\s+' + e + '\\b', 'i').test(title)) return null;
  let subtitles = [];
  try {
    const r = await buzzFetch(api + 'a=subs&' + qs, { headers }, 8000);
    if (r.ok) {
      const j = await r.json();
      subtitles = (Array.isArray(j.subs) ? j.subs : []).filter(x => x && x.ref).slice(0, 25)
        .map(x => ({ url: api + 'a=sub&ref=' + encodeURIComponent(x.ref), name: x.label || x.lang || 'Subtitles', language: buzzLang(x.lang || x.label), headers }));
    }
  } catch (_) {}
  const results = await Promise.all(info.servers.slice(0, 12).map(async server => {
    try {
      const r = await buzzFetch(api + 'a=play&ref=' + encodeURIComponent(server.ref), { headers }, 10000);
      if (!r.ok) return null;
      const j = await r.json();
      if (!j || !j.url) return null;
      const url = /^https?:\/\//.test(j.url) ? j.url : host + (j.url.charAt(0) === '/' ? '' : '/') + j.url;
      const m = await buzzFetch(url, { headers }, 10000);
      if (!m.ok) return null;
      const body = (await m.text()).trim();
      if (!body.startsWith('#EXTM3U') || !/#EXTINF|#EXT-X-STREAM-INF/.test(body)) return null;
      const quality = buzzQuality(body);
      const lang = server.lang ? buzzLang(server.lang) : 'und';
      const label = String(server.name || 'Server').replace(/^Server\s+/i, '');
      return {
        name: BUZZ_NAME + ' · ' + label + (quality === '2160p' ? ' [4K]' : ''),
        title: title || String(Q.id),
        url, type: 'm3u8', quality, language: lang, provider: BUZZ_NAME, headers, subtitles
      };
    } catch (_) { return null; }
  }));
  return results.filter(Boolean);
}

async function getStreams(tmdbId, mediaType, season, episode) {
  const id = String(tmdbId || '').replace(/^tmdb:/, '');
  const isTv = mediaType === 'tv' || mediaType === 'series';
  if (!/^\d+$/.test(id) || (!isTv && mediaType !== 'movie')) return [];
  const s = Number(season), e = Number(episode);
  if (isTv && (!(s >= 1) || !(e >= 1))) return [];
  for (const host of BUZZ_HOSTS) {
    try {
      const out = await buzzFromHost(host, isTv, id, s, e);
      if (out && out.length) return out;
    } catch (_) {}
  }
  return [];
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
