// HDToday 1.0.0 (2026-12) — hdtoday.one's own "Vidmoly" server.
// The site's server list points at 0123movie.space, which redirects straight to a
// Vidmoly embed (kaembed.net) keyed by IMDb id (movies) or TMDB id/season/episode (TV).
// The embed's <title> echoes that key, so a mismatch is rejected. Subtitles come from
// the embed's own track list. (The site's "UpCloud" server is a Byse player that needs
// a captcha/proof-of-work token, so it is not used.)
const HDT_NAME = 'HDToday';
const HDT_SITE = 'https://hdtoday.one/';
const HDT_ROUTER = 'https://0123movie.space';
const HDT_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const HDT_TMDB_KEY = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || '439c478a771f35c05022f9feabcca01c';

async function hdtFetch(url, options, timeoutMs) {
  let timer;
  try {
    return await Promise.race([
      fetch(url, Object.assign({ timeoutMs: timeoutMs || 10000 }, options || {})),
      new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout')), timeoutMs || 10000); })
    ]);
  } finally { if (timer !== undefined) clearTimeout(timer); }
}

async function hdtJson(url) {
  const r = await hdtFetch(url, { headers: { Accept: 'application/json' } }, 8000);
  if (!r.ok) throw new Error('HTTP ' + r.status);
  return r.json();
}

function hdtLang(label) {
  const l = String(label || '').toLowerCase();
  const map = { english: 'en', hindi: 'hi', spanish: 'es', french: 'fr', german: 'de', italian: 'it', portuguese: 'pt', arabic: 'ar', russian: 'ru', turkish: 'tr', japanese: 'ja', korean: 'ko', chinese: 'zh', dutch: 'nl', polish: 'pl', indonesian: 'id' };
  for (const k of Object.keys(map)) if (l.indexOf(k) === 0) return map[k];
  return 'und';
}

function hdtQuality(manifest) {
  let best = 0;
  for (const m of manifest.matchAll(/RESOLUTION=\d+x(\d+)/g)) best = Math.max(best, Number(m[1]));
  if (best >= 2000) return '2160p';
  if (best >= 1000) return '1080p';
  if (best >= 700) return '720p';
  if (best >= 400) return '480p';
  return best ? best + 'p' : 'Auto';
}

async function getStreams(tmdbId, mediaType, season, episode) {
  const id = String(tmdbId || '').replace(/^tmdb:/, '');
  const isTv = mediaType === 'tv' || mediaType === 'series';
  if (!/^\d+$/.test(id) || (!isTv && mediaType !== 'movie')) return [];
  const s = Number(season), e = Number(episode);
  if (isTv && (!(s >= 1) || !(e >= 1))) return [];
  try {
    const detail = await hdtJson('https://api.themoviedb.org/3/' + (isTv ? 'tv/' : 'movie/') + id + '?api_key=' + HDT_TMDB_KEY);
    const name = detail.title || detail.name;
    if (!name) return [];
    let route, expectTitle;
    if (isTv) {
      route = '/vms/' + id + '/' + s + '/' + e + '/';
      expectTitle = id + '-' + s + '-' + e;
    } else {
      const imdb = String(detail.imdb_id || '');
      if (!/^tt\d+$/.test(imdb)) return [];
      route = '/vmf/' + imdb + '/' + id + '/';
      expectTitle = imdb;
    }
    const page = await hdtFetch(HDT_ROUTER + route, { headers: { 'User-Agent': HDT_UA, Referer: HDT_SITE } }, 12000);
    if (!page.ok) return [];
    const embedUrl = page.url || '';
    const html = await page.text();
    // Unknown titles fall through to an unrelated embed site; only accept the Vidmoly player for this exact key.
    const title = ((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '').trim();
    if (title !== expectTitle || !/VidMoly/i.test(html)) return [];
    const origin = new URL(embedUrl).origin;
    const headers = { 'User-Agent': HDT_UA, Referer: origin + '/', Origin: origin };
    const sources = [];
    for (const m of html.matchAll(/sources\s*:\s*\[([\s\S]*?)\]/g)) {
      for (const f of m[1].matchAll(/file\s*:\s*['"]([^'"]+)['"]/g)) if (/^https?:\/\//.test(f[1]) && sources.indexOf(f[1]) < 0) sources.push(f[1]);
    }
    const subtitles = [];
    for (const t of html.matchAll(/\{\s*file\s*:\s*['"]([^'"]+\.(?:vtt|srt)[^'"]*)['"]\s*,\s*label\s*:\s*['"]([^'"]*)['"]\s*,\s*kind\s*:\s*['"](?:captions|subtitles)['"]/g)) {
      if (!subtitles.some(x => x.url === t[1])) subtitles.push({ url: t[1], name: t[2] || 'Subtitles', language: hdtLang(t[2]) });
    }
    const out = [];
    await Promise.all(sources.map(async url => {
      try {
        const r = await hdtFetch(url, { headers }, 8000);
        if (!r.ok) return;
        const body = (await r.text()).trim();
        if (!body.startsWith('#EXTM3U')) return;
        const quality = hdtQuality(body);
        out.push({
          name: HDT_NAME + ' · Vidmoly' + (quality === '2160p' ? ' [4K]' : ''),
          title: name + (isTv ? ' · S' + s + ' E' + e : ''),
          url, type: 'm3u8', quality, language: 'und', provider: HDT_NAME, headers, subtitles
        });
      } catch (_) {}
    }));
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
