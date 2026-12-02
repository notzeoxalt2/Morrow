// HDMovie2 1.0.0 (2026-12) — hdmovie2.forum (DooPlay site; Bollywood, South Indian and
// Hindi-dubbed movies; listed in BeeTV under its old hdmovie2.sb domain).
// Search: DooPlay live-search JSON (nonce read from the site). Servers: DooPlay
// admin-ajax player options. Abyss/Hydrax links (short.ink, prvs.top mirrors, which no
// longer resolve as given) are opened on player.abyssplayer.com and decrypted to their
// direct MP4 renditions; OK.ru embeds are read from their signed metadata.
const HDM_NAME = 'HDMovie2';
const HDM_SITES = ['https://hdmovie2.forum'];
const HDM_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const HDM_TMDB_KEY = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || '439c478a771f35c05022f9feabcca01c';
const ABYSS_PLAYER = 'https://player.abyssplayer.com/';

async function hdmFetch(url, options, timeoutMs) {
  let timer;
  try {
    return await Promise.race([
      fetch(url, Object.assign({ timeoutMs: timeoutMs || 10000 }, options || {})),
      new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout')), timeoutMs || 10000); })
    ]);
  } finally { if (timer !== undefined) clearTimeout(timer); }
}
function hdmHeaders(ref, extra) { return Object.assign({ 'User-Agent': HDM_UA, Accept: 'text/html,application/json,*/*;q=0.8', 'Accept-Language': 'en-US,en;q=0.9' }, ref ? { Referer: ref } : {}, extra || {}); }
function hdmNorm(s) { return String(s || '').toLowerCase().normalize('NFKD').replace(/[̀-ͯ]/g, '').replace(/&amp;/g, '&').replace(/\band\b/g, '&').replace(/[^a-z0-9&]+/g, ''); }
function hdmEntities(s) { return String(s || '').replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#0?39;/g, "'").replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n))); }
function hdmB64(s) { s = String(s).replace(/-/g, '+').replace(/_/g, '/'); while (s.length % 4) s += '='; return atob(s); }

// --- Abyss / Hydrax direct MP4 (same scheme as animesalt.js) ---
function abyssCrypto() { try { return require('crypto-js'); } catch (_) { return globalThis.CryptoJS || null; } }
function abyssWordArray(C, bytes) { const words = []; for (let i = 0; i < bytes.length; i++) words[i >>> 2] |= bytes[i] << (24 - (i % 4) * 8); return C.lib.WordArray.create(words, bytes.length); }
function abyssWordBytes(wa) { const out = new Uint8Array(wa.sigBytes); for (let i = 0; i < wa.sigBytes; i++) out[i] = (wa.words[i >>> 2] >>> (24 - (i % 4) * 8)) & 255; return out; }
function abyssMd5(C, value) {
  // The player's md5 library hashes numbers as digit values, strings as UTF-8.
  if (typeof value === 'number') return C.MD5(abyssWordArray(C, String(value).split('').map(Number))).toString();
  return C.MD5(String(value)).toString();
}
function abyssCtr(C, keySource, bytes) {
  const keyHex = abyssMd5(C, keySource), keyBytes = Array.from(keyHex, ch => ch.charCodeAt(0));
  const counter = keyBytes.slice(0, 16), blocks = Math.ceil(bytes.length / 16), stream = [];
  for (let b = 0; b < blocks; b++) { stream.push(...counter); for (let i = 15; i >= 0; i--) { counter[i] = (counter[i] + 1) & 255; if (counter[i]) break; } }
  const key = abyssWordArray(C, keyBytes);
  const keystream = abyssWordBytes(C.AES.encrypt(abyssWordArray(C, stream), key, { mode: C.mode.ECB, padding: C.pad.NoPadding }).ciphertext);
  const out = new Uint8Array(bytes.length); for (let i = 0; i < bytes.length; i++) out[i] = bytes[i] ^ keystream[i]; return out;
}
function abyssLatin1(bytes) { let s = ''; for (let i = 0; i < bytes.length; i += 8192) s += String.fromCharCode.apply(null, Array.from(bytes.subarray(i, i + 8192))); return s; }
function abyssUtf8(bytes) { if (typeof TextDecoder !== 'undefined') return new TextDecoder().decode(bytes); return decodeURIComponent(escape(abyssLatin1(bytes))); }
function abyssBtoa(s) { return btoa(s).replace(/=+$/, ''); }
function abyssPlayerData(html) {
  const C = abyssCrypto(); if (!C) return null;
  const match = String(html).match(/(?:const|let|var)\s+datas\s*=\s*["']([A-Za-z0-9+/=_-]+)["']/); if (!match) return null;
  const data = JSON.parse(hdmB64(match[1]));
  if (typeof data.media === 'string') {
    const raw = Uint8Array.from(data.media, ch => ch.charCodeAt(0) & 255);
    data.media = JSON.parse(abyssUtf8(abyssCtr(C, data.user_id + ':' + data.slug + ':' + data.md5_id, raw)));
  }
  return data;
}
function abyssSoraUrl(C, data, source, host) {
  const path = '/mp4/' + data.md5_id + '/' + source.res_id + '/' + source.size + '?v=' + data.slug;
  return 'https://' + host + '/sora/' + source.size + '/' + abyssBtoa(abyssBtoa(abyssLatin1(abyssCtr(C, source.size, Array.from(new TextEncoder().encode(path))))));
}
async function abyssStreams(slug, target) {
  const page = await hdmFetch(ABYSS_PLAYER + '?v=' + encodeURIComponent(slug), { headers: hdmHeaders(target.site + '/') }, 10000);
  if (!page.ok) return [];
  const html = await page.text();
  const fileTitle = hdmEntities(((html.match(/<title[^>]*>([\s\S]*?)<\/title>/i) || [])[1] || '').trim());
  // The upload's file name carries the movie name; reject files for other titles.
  if (!target.names.some(n => n && hdmNorm(fileTitle).indexOf(n) === 0)) return [];
  const C = abyssCrypto(), data = abyssPlayerData(html), mp4 = data && data.media && data.media.mp4;
  if (!C || !mp4 || !Array.isArray(mp4.sources) || !Array.isArray(mp4.domains) || !data.md5_id || !data.slug) return [];
  const usable = mp4.sources.filter(s => s && Number(s.size) > 0 && s.res_id != null && s.label);
  const av1Sizes = usable.filter(s => String(s.codec).toLowerCase() === 'av1').map(s => Number(s.size));
  const h264 = usable.filter(s => String(s.codec || 'h264').toLowerCase() === 'h264' && !av1Sizes.includes(Number(s.size)));
  const pool = h264.length ? h264 : usable, byLabel = {};
  for (const s of pool) { const prev = byLabel[s.label]; if (!prev || (!!s.status > !!prev.status) || (!!s.status === !!prev.status && Number(s.size) > Number(prev.size))) byLabel[s.label] = s; }
  const height = label => parseInt(String(label).replace(/\D/g, ''), 10) || 0;
  const picks = Object.values(byLabel).sort((a, b) => height(b.label) - height(a.label)).slice(0, 3);
  const headers = { Referer: ABYSS_PLAYER, 'User-Agent': HDM_UA };
  const results = await Promise.all(picks.map(async source => {
    const host = mp4.domains.find(d => String(d).includes(source.sub)) || mp4.domains[Number(source.size) % mp4.domains.length]; if (!host) return null;
    const url = abyssSoraUrl(C, data, { size: Number(source.size), res_id: source.res_id }, host);
    // Busy hosts 302 to an edge that also checks the Referer; follow by hand without Origin.
    const rangeHeaders = Object.assign({}, headers, { Range: 'bytes=0-15' });
    let playable = false;
    for (let attempt = 0; attempt < 2 && !playable; attempt++) {
      try {
        let probe = await hdmFetch(url, { headers: rangeHeaders, redirect: 'manual' }, 8000);
        for (let hop = 0; hop < 3 && probe.status >= 300 && probe.status < 400; hop++) {
          const next = probe.headers.get('location'); if (!next) break;
          probe = await hdmFetch(new URL(next, url).href, { headers: rangeHeaders, redirect: 'manual' }, 8000);
        }
        playable = (probe.status === 206 || probe.status === 200) && /^video\//i.test(probe.headers.get('content-type') || '');
      } catch (_) {}
    }
    if (!playable) return null;
    const q = height(source.label);
    return { url, type: 'mp4', quality: q >= 1600 ? '2160p' : q ? q + 'p' : 'Auto', headers, host: 'Abyss', fileTitle };
  }));
  return results.filter(Boolean);
}

// --- OK.ru: signed metadata from the embed's data-options ---
async function okruStreams(embedUrl) {
  const id = (/videoembed\/(\d+)/.exec(embedUrl) || /video\/(\d+)/.exec(embedUrl) || [])[1];
  if (!id) return [];
  const r = await hdmFetch('https://ok.ru/videoembed/' + id, { headers: hdmHeaders('https://ok.ru/') }, 10000);
  if (!r.ok) return [];
  const opt = /data-options="([^"]+)"/.exec(await r.text());
  if (!opt) return [];
  const options = JSON.parse(hdmEntities(opt[1]));
  let meta = options.flashvars && options.flashvars.metadata;
  if (typeof meta === 'string') meta = JSON.parse(meta);
  if (!meta || !meta.movie || meta.movie.status !== 'OK') return [];
  const headers = { Referer: 'https://ok.ru/', 'User-Agent': HDM_UA };
  const out = [];
  if (meta.hlsManifestUrl) out.push({ url: meta.hlsManifestUrl, type: 'm3u8', quality: 'Auto', headers, host: 'OK.ru', fileTitle: meta.movie.title || '' });
  const names = { full: '1080p', hd: '720p', sd: '480p', low: '360p', lowest: '240p', mobile: '144p' };
  const videos = (meta.videos || []).filter(v => v && v.url && names[v.name]);
  if (videos.length) { const best = videos[videos.length - 1]; out.push({ url: best.url, type: 'mp4', quality: names[best.name], headers, host: 'OK.ru MP4', fileTitle: meta.movie.title || '' }); }
  return out;
}

async function hdmResolve(embed, target) {
  const url = String(embed || '').trim().split(/\s+/)[0];
  if (!/^(?:https?:)?\/\//.test(url)) return [];
  const full = url.indexOf('//') === 0 ? 'https:' + url : url;
  const u = new URL(full);
  // short.ink/<slug> (domain gone) and mirror/?v=<slug> links are Abyss uploads.
  let slug = null;
  if (/(?:^|\.)short\.ink$/i.test(u.hostname)) slug = u.pathname.replace(/^\/+|\/+$/g, '');
  // Abyss uploads are also fronted by rotating mirror domains (prvs.top, imagelovers.com, ...)
  // as <mirror>/?v=<slug>; the player page's own file name is checked afterwards.
  else if (u.searchParams.get('v') && (u.pathname === '/' || u.pathname === '')) slug = u.searchParams.get('v');
  if (slug && /^[A-Za-z0-9_-]{5,20}$/.test(slug)) return abyssStreams(slug, target);
  if (/(?:^|\.)ok\.ru$/i.test(u.hostname)) return okruStreams(full);
  return [];
}

async function hdmSearch(site, target) {
  const home = await hdmFetch(site + '/?s=' + encodeURIComponent(target.query), { headers: hdmHeaders(site + '/') }, 10000);
  if (!home.ok) return null;
  const html = await home.text();
  const nonce = (html.match(/"nonce"\s*:\s*"([a-z0-9]+)"/i) || [])[1];
  const hits = [];
  if (nonce) {
    for (const q of target.queries) {
      try {
        const r = await hdmFetch(site + '/wp-json/dooplay/search/?keyword=' + encodeURIComponent(q) + '&nonce=' + nonce, { headers: hdmHeaders(site + '/', { 'X-Requested-With': 'XMLHttpRequest' }) }, 8000);
        if (!r.ok) continue;
        const j = await r.json();
        if (j && typeof j === 'object' && !j.error) for (const k of Object.keys(j)) hits.push({ id: k, title: hdmEntities(j[k].title), url: j[k].url, year: Number((j[k].extra && j[k].extra.date) || 0) });
      } catch (_) {}
      if (hits.length) break;
    }
  }
  for (const h of hits) {
    if (!/\/movies\//.test(h.url)) continue;
    const name = h.title.replace(/\s*\(\d{4}\).*$/, '').replace(/\s+(?:hindi|dual audio|hdts|hdtc|hd)\b.*$/i, '');
    const year = h.year || Number((h.title.match(/\((\d{4})\)/) || [])[1] || 0);
    if (!target.names.includes(hdmNorm(name))) continue;
    if (target.year && year && Math.abs(year - target.year) > 1) continue;
    return h;
  }
  return null;
}

async function getStreams(tmdbId, mediaType) {
  const id = String(tmdbId || '').replace(/^tmdb:/, '');
  if (mediaType !== 'movie' || !/^\d+$/.test(id)) return [];
  try {
    const dr = await hdmFetch('https://api.themoviedb.org/3/movie/' + id + '?api_key=' + HDM_TMDB_KEY, { headers: { Accept: 'application/json' } }, 8000);
    if (!dr.ok) return [];
    const detail = await dr.json();
    if (!detail.title) return [];
    const names = [detail.title, detail.original_title].filter(Boolean);
    const target = {
      query: detail.title, queries: names.concat(names.map(n => n.split(/\s+-\s+|:\s+/)[0])).filter((v, i, a) => v && a.indexOf(v) === i),
      names: names.map(hdmNorm).filter(Boolean), year: Number(String(detail.release_date || '').slice(0, 4)) || 0
    };
    for (const site of HDM_SITES) {
      target.site = site;
      const hit = await hdmSearch(site, target);
      if (!hit) continue;
      const pr = await hdmFetch(hit.url, { headers: hdmHeaders(site + '/') }, 10000);
      if (!pr.ok) continue;
      const page = await pr.text();
      const options = [];
      for (const m of page.matchAll(/<li[^>]*class=['"][^'"]*dooplay_player_option[^'"]*['"][^>]*>/g)) {
        const tag = m[0];
        const post = (tag.match(/data-post=['"](\d+)/) || [])[1], nume = (tag.match(/data-nume=['"]([^'"]+)/) || [])[1], type = (tag.match(/data-type=['"]([^'"]+)/) || [])[1];
        if (post && nume && nume !== 'trailer' && !options.some(o => o.nume === nume)) options.push({ post, nume, type: type || 'movie' });
      }
      const resolved = await Promise.all(options.slice(0, 6).map(async o => {
        try {
          const r = await hdmFetch(site + '/wp-admin/admin-ajax.php', {
            method: 'POST',
            headers: hdmHeaders(hit.url, { 'Content-Type': 'application/x-www-form-urlencoded', 'X-Requested-With': 'XMLHttpRequest', Origin: site }),
            body: 'action=doo_player_ajax&post=' + o.post + '&nume=' + encodeURIComponent(o.nume) + '&type=' + o.type
          }, 10000);
          if (!r.ok) return [];
          const j = await r.json();
          return j && j.embed_url ? await hdmResolve(j.embed_url, target) : [];
        } catch (_) { return []; }
      }));
      const hindi = /hindi/i.test(hit.title);
      const out = [];
      for (const s of resolved.flat()) {
        if (out.some(x => x.url === s.url)) continue;
        // A post can mix uploads (e.g. a Tamil original next to the Hindi dub); the file name wins.
        const ft = String(s.fileTitle || '');
        const lang = /hindi/i.test(ft) ? 'hi' : /tamil/i.test(ft) ? 'ta' : /telugu/i.test(ft) ? 'te' : /malayalam/i.test(ft) ? 'ml' : /kannada/i.test(ft) ? 'kn' : hindi ? 'hi' : 'und';
        const langName = { hi: ' · Hindi', ta: ' · Tamil', te: ' · Telugu', ml: ' · Malayalam', kn: ' · Kannada' }[lang] || '';
        out.push({
          name: HDM_NAME + ' · ' + s.host + langName + (s.quality === '2160p' ? ' [4K]' : ''),
          title: ft || hit.title,
          url: s.url, type: s.type, quality: s.quality, language: lang, provider: HDM_NAME, headers: s.headers, subtitles: []
        });
      }
      if (out.length) return out;
    }
  } catch (_) {}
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
