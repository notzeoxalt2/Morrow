/**
 * netmirror - Built from src/netmirror/
 * Generated: 2026-06-06T08:44:04.688Z
 */
var __defProp = Object.defineProperty;
var __defProps = Object.defineProperties;
var __getOwnPropDescs = Object.getOwnPropertyDescriptors;
var __getOwnPropSymbols = Object.getOwnPropertySymbols;
var __hasOwnProp = Object.prototype.hasOwnProperty;
var __propIsEnum = Object.prototype.propertyIsEnumerable;
var __defNormalProp = (obj, key, value) => key in obj ? __defProp(obj, key, { enumerable: true, configurable: true, writable: true, value }) : obj[key] = value;
var __spreadValues = (a, b) => {
  for (var prop in b || (b = {}))
    if (__hasOwnProp.call(b, prop))
      __defNormalProp(a, prop, b[prop]);
  if (__getOwnPropSymbols)
    for (var prop of __getOwnPropSymbols(b)) {
      if (__propIsEnum.call(b, prop))
        __defNormalProp(a, prop, b[prop]);
    }
  return a;
};
var __spreadProps = (a, b) => __defProps(a, __getOwnPropDescs(b));
var __async = (__this, __arguments, generator) => {
  return new Promise((resolve, reject) => {
    var fulfilled = (value) => {
      try {
        step(generator.next(value));
      } catch (e) {
        reject(e);
      }
    };
    var rejected = (value) => {
      try {
        step(generator.throw(value));
      } catch (e) {
        reject(e);
      }
    };
    var step = (x) => x.done ? resolve(x.value) : Promise.resolve(x.value).then(fulfilled, rejected);
    step((generator = generator.apply(__this, __arguments)).next());
  });
};

// src/netmirror/constants.js
var TMDB_API_KEY = "1865f43a0549ca50d341dd9ab8b29f49";
var PLATFORM_MAP = {
  netflix: {
    ott: "nf",
    search: "/mobile/search.php",
    post: "/mobile/post.php",
    episodes: "/mobile/episodes.php",
    playlist: "/mobile/playlist.php",
    img: "poster/v",
    epImg: "epimg/150"
  },
  primevideo: {
    ott: "pv",
    search: "/mobile/pv/search.php",
    post: "/mobile/pv/post.php",
    episodes: "/mobile/pv/episodes.php",
    playlist: "/mobile/pv/playlist.php",
    img: "pv/v",
    epImg: "pvepimg"
  },
  hotstar: {
    ott: "hs",
    search: "/mobile/hs/search.php",
    post: "/mobile/hs/post.php",
    episodes: "/mobile/hs/episodes.php",
    playlist: "/mobile/hs/playlist.php",
    img: "hs/v",
    epImg: "hsepimg"
  },
  disney: {
    ott: "hs",
    search: "/mobile/hs/search.php",
    post: "/mobile/hs/post.php",
    episodes: "/mobile/hs/episodes.php",
    playlist: "/mobile/hs/playlist.php",
    img: "hs/v",
    epImg: "hsepimg"
  }
};
var NEW_TV_BASE_HEADERS = {
  "Cache-Control": "no-cache, no-store, must-revalidate",
  "Pragma": "no-cache",
  "Expires": "0",
  "X-Requested-With": "NetmirrorNewTV v1.0",
  "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0 /OS.GatuNewTV v1.0",
  "Accept": "application/json, text/plain, */*"
};
var NEW_TV_DOMAINS = [
  "aHR0cHM6Ly9tb2JpbGVkZXRlY3QuYXBw",
  "aHR0cHM6Ly9tb2JpbGVkZXRlY3RzLmNvbQ==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LmFydA==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LmNj",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LmNsaWNr",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0Lmluaw==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LmxpdmU=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LnBybw==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LnNob3A=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LnNpdGU=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LnNwYWNl",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LnN0b3Jl",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0LnZpcA==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0Lndpa2k=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0Lnh5eg==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy5hcnQ=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy5jYw==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy5pbmZv",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy5pbms=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy5saXZl",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy5wcm8=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy5zdG9yZQ==",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy50b3A=",
  "aHR0cHM6Ly9tb2JpZGV0ZWN0cy54eXo="
];

// src/netmirror/utils.js
var resolvedApiUrl = "";
function safeAtob(encoded) {
  if (typeof atob === "function") {
    return atob(encoded);
  }
  return Buffer.from(encoded, "base64").toString("binary");
}
function resolveApiUrl() {
  return __async(this, null, function* () {
    if (resolvedApiUrl)
      return resolvedApiUrl;
    for (const encoded of NEW_TV_DOMAINS) {
      const base = safeAtob(encoded).replace(/\/$/, "");
      try {
        const response = yield fetch(`${base}/checknewtv.php`, {
          headers: __spreadProps(__spreadValues({}, NEW_TV_BASE_HEADERS), { "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36" })
        });
        const data = yield response.json();
        const tokenHash = data.token_hash;
        if (tokenHash) {
          resolvedApiUrl = safeAtob(tokenHash).replace(/\/$/, "");
          return resolvedApiUrl;
        }
      } catch (error) {
      }
    }
    throw new Error("Failed to resolve NewTV API base URL");
  });
}
// Optional NewTV "Usertoken": the user unlocks their own NetMirror TV app with its OTP and
// pastes the resulting token into this provider's settings. Never fetched or stored here.
function netMirrorTvUsertoken() {
  const settings = (typeof globalThis !== "undefined" && globalThis.SCRAPER_SETTINGS) || {};
  return String(settings.usertoken || settings.tvUsertoken || "").trim();
}
function buildNewTvHeaders(ott, extra = {}) {
  const headers = __spreadValues(__spreadProps(__spreadValues({}, NEW_TV_BASE_HEADERS), {
    "Ott": ott
  }), extra);
  const usertoken = netMirrorTvUsertoken();
  if (usertoken) headers.Usertoken = usertoken;
  return headers;
}

// src/netmirror/index.js
function normalizeNetMirrorTitle(value) {
  return String(value || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
}
function parseNetMirrorYear(value) {
  if (typeof value === "number" && Number.isInteger(value) && value >= 1800 && value <= 2200)
    return value;
  const match = String(value == null ? "" : value).match(/\b(18|19|20|21)\d{2}\b/);
  return match ? parseInt(match[0], 10) : null;
}
function getNetMirrorResultYear(item) {
  for (const value of [item.year, item.release_year, item.releaseYear, item.release_date, item.releaseDate, item.first_air_date, item.firstAirDate, item.date]) {
    const year = parseNetMirrorYear(value);
    if (year !== null)
      return year;
  }
  return null;
}
function selectNetMirrorSearchResult(searchResults, expectedTitles, expectedYear) {
  const exactTitles = new Set((Array.isArray(expectedTitles) ? expectedTitles : [expectedTitles]).map(normalizeNetMirrorTitle).filter(Boolean));
  if (!Array.isArray(searchResults) || exactTitles.size === 0)
    return null;
  const exact = searchResults.filter((item) => {
    if (!item || item.id == null || item.id === "")
      return false;
    return [item.t, item.title, item.name, item.original_name, item.original_title]
      .some((candidate) => exactTitles.has(normalizeNetMirrorTitle(candidate)));
  });
  if (exact.length === 0)
    return null;

  const requestedYear = parseNetMirrorYear(expectedYear);
  if (requestedYear === null)
    return exact.length === 1 ? exact[0] : null;

  const yearMatches = exact.filter((item) => getNetMirrorResultYear(item) === requestedYear);
  if (yearMatches.length === 1)
    return yearMatches[0];
  if (yearMatches.length > 1)
    return null;

  // Some NetMirror catalogs omit dates. A lone exact title is still usable,
  // but never choose arbitrarily when the catalog exposes multiple same-name shows.
  return exact.length === 1 && getNetMirrorResultYear(exact[0]) === null ? exact[0] : null;
}
function parseNetMirrorNumber(value) {
  const match = String(value == null ? "" : value).match(/\d+/);
  return match ? parseInt(match[0], 10) : null;
}
// Total length (minutes) of an HLS stream: master -> first variant -> sum of #EXTINF.
// Any failure counts as 0 so the stream is dropped rather than shown.
function netMirrorPlaylistMinutes(stream) {
  return __async(this, null, function* () {
    try {
      const headers = stream.headers || {};
      const res = yield fetch(stream.url, { headers, timeoutMs: 8000 });
      if (!res || res.status === 429 || res.status >= 400) return 0;
      let text = yield res.text();
      if (/too many requests|stop abuse/i.test(text)) return 0;
      const base = res.url || stream.url;
      if (/#EXT-X-STREAM-INF/i.test(text)) {
        const lines = text.split(/\r?\n/);
        const idx = lines.findIndex((l) => /^#EXT-X-STREAM-INF/i.test(l));
        const variant = idx >= 0 ? (lines.slice(idx + 1).find((l) => l.trim() && !l.startsWith("#")) || "").trim() : "";
        if (!variant) return 0;
        const vres = yield fetch(new URL(variant, base).toString(), { headers, timeoutMs: 8000 });
        if (!vres || vres.status >= 400) return 0;
        text = yield vres.text();
      }
      let seconds = 0;
      text.replace(/#EXTINF:\s*([\d.]+)/g, (_, d) => { seconds += Number(d) || 0; return _; });
      return seconds / 60;
    } catch (e) {
      return 0;
    }
  });
}
function netMirrorRateLimited() {
  const e = new Error("NetMirror rate limited");
  e.netMirrorRateLimited = true;
  return e;
}
function netMirrorJson(resp) {
  return __async(this, null, function* () {
    const text = yield resp.text();
    if (resp.status === 429 || /too many requests|stop abuse/i.test(text)) throw netMirrorRateLimited();
    return JSON.parse(text);
  });
}
function getStreams(tmdbId, mediaType, season, episode) {
  return __async(this, null, function* () {
    try {
      const tmdbType = mediaType === "tv" ? "tv" : "movie";
      const tmdbResp = yield fetch(`https://api.themoviedb.org/3/${tmdbType}/${tmdbId}?api_key=${TMDB_API_KEY}`, {
        headers: {
          "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36",
          "Accept": "application/json"
        }
      });
      const tmdbData = yield tmdbResp.json();
      const title = mediaType === "tv" ? tmdbData.name : tmdbData.title;
      if (!title)
        throw new Error("Could not fetch title from TMDB");
      const alternateTitle = mediaType === "tv" ? tmdbData.original_name : tmdbData.original_title;
      const expectedYear = parseNetMirrorYear(mediaType === "tv" ? tmdbData.first_air_date : tmdbData.release_date);
      const expectedTitles = [title, alternateTitle];
      // Expected length: guest previews run 10 min and the rate-limit placeholder
      // ("Too Many Requests ... STOP Abuse", VEED watermark) is a short clip; neither is the title.
      const runtime = Number(mediaType === "tv"
        ? ((tmdbData.episode_run_time || [])[0] || (tmdbData.last_episode_to_air && tmdbData.last_episode_to_air.runtime) || 0)
        : tmdbData.runtime) || 0;
      const minMinutes = mediaType === "tv" ? Math.max(8, runtime * 0.6) : Math.max(30, runtime * 0.6);
      const platforms = ["netflix", "primevideo", "hotstar", "disney"];
      for (const platformKey of platforms) {
        try {
          const streams = yield fetchFromPlatform(platformKey, title, expectedTitles, expectedYear, mediaType, season, episode);
          if (streams && streams.length > 0) {
            const minutes = yield Promise.all(streams.map((s) => netMirrorPlaylistMinutes(s)));
            const full = streams.filter((s, i) => minutes[i] >= minMinutes);
            if (full.length < streams.length) {
              console.log(`[NetMirror] Dropped ${streams.length - full.length} short stream(s) (${minutes.map((m) => m.toFixed(1)).join(", ")} min; need >= ${minMinutes.toFixed(0)})`);
            }
            // A short result means preview/placeholder for this account state; other
            // platforms return the same, so stop here instead of adding more requests.
            return full;
          }
        } catch (e) {
          if (e && e.netMirrorRateLimited) {
            console.log("[NetMirror] Rate limited; not trying further platforms");
            return [];
          }
        }
      }
      return [];
    } catch (error) {
      return [];
    }
  });
}
function fetchFromPlatform(platformKey, title, expectedTitles, expectedYear, mediaType, season, episode) {
  return __async(this, null, function* () {
    const platform = PLATFORM_MAP[platformKey];
    const apiBase = yield resolveApiUrl();
    const searchUrl = `${apiBase}/newtv/search.php?s=${encodeURIComponent(title)}`;
    const searchResp = yield fetch(searchUrl, {
      headers: buildNewTvHeaders(platform.ott)
    });
    const searchData = yield netMirrorJson(searchResp);
    if (!searchData.searchResult || searchData.searchResult.length === 0)
      return null;
    const result = selectNetMirrorSearchResult(searchData.searchResult, expectedTitles, expectedYear);
    if (!result || !result.id)
      return null;
    const contentId = result.id;
    const postUrl = `${apiBase}/newtv/post.php?id=${contentId}`;
    const postResp = yield fetch(postUrl, {
      headers: buildNewTvHeaders(platform.ott, { Lastep: "", Usertoken: "" })
    });
    const postData = yield netMirrorJson(postResp);
    let targetId = contentId;
    if (mediaType === "tv") {
      const episodes = yield getAllEpisodes(contentId, postData, platform, apiBase, season, episode);
      const targetEp = episodes.find((ep) => ep && ep.s === season && ep.ep === episode);
      if (targetEp) {
        targetId = targetEp.id;
      } else {
        return null;
      }
    } else {
      const isSeries = postData.type === "t" || postData.episodes && postData.episodes.filter((e) => e !== null).length > 0;
      if (isSeries)
        return null;
      targetId = postData.main_id || contentId;
    }
    // With the user's own NetMirror login (provider setting), Netflix titles play in full
    // through the website flow; without it the API only serves 10-minute previews.
    if (platform.ott === "nf" && netMirrorAccount()) {
      const accountStreams = yield netMirrorAccountStreams(targetId, title, mediaType, season, episode);
      if (accountStreams && accountStreams.length) return accountStreams;
    }
    const playerUrl = `${apiBase}/newtv/player.php?id=${targetId}`;
    const playerResp = yield fetch(playerUrl, {
      headers: buildNewTvHeaders(platform.ott, { "Usertoken": "" })
    });
    const response = yield netMirrorJson(playerResp);
    const streamUrl = String(response.video_link || "");
    if (/too.?many|abuse|rate.?limit/i.test(streamUrl + " " + String(response.title || "") + " " + String(response.error || ""))) throw netMirrorRateLimited();
    const playerStatus = String(response.status || "").toLowerCase();
    const responseTitle = normalizeNetMirrorTitle(response.title);
    const expectedTitle = normalizeNetMirrorTitle(title);
    const episodeLabel = String(response.ep || "");
    const episodeFirst = episodeLabel.match(/E\s*(\d+).*S\s*(\d+)/i);
    const seasonFirst = episodeLabel.match(/S\s*(\d+).*E\s*(\d+)/i);
    const reportedSeason = episodeFirst ? parseInt(episodeFirst[2], 10) : seasonFirst ? parseInt(seasonFirst[1], 10) : null;
    const reportedEpisode = episodeFirst ? parseInt(episodeFirst[1], 10) : seasonFirst ? parseInt(seasonFirst[2], 10) : null;
    const titleMatches = !responseTitle || responseTitle === expectedTitle;
    const episodeMatches = mediaType !== "tv" || reportedSeason === null || reportedEpisode === null || (reportedSeason === season && reportedEpisode === episode);
    // "otp" (usertoken "none") is the guest response: a 10-minute preview playlist, not the title.
    if (playerStatus === "ok" && /^https?:\/\//i.test(streamUrl) && titleMatches && episodeMatches) {
      const streamTitle = mediaType === "tv" ? title + " S" + String(season).padStart(2, "0") + "E" + String(episode).padStart(2, "0") : title;
      const streamHeaders = {
        Referer: response.referer || apiBase,
        Origin: response.referer || apiBase,
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36",
        Accept: "application/vnd.apple.mpegurl, application/x-mpegURL, video/*, */*"
      };
      // The NewTV playlist lives on the API host; send the user's token there too.
      const usertoken = netMirrorTvUsertoken();
      if (usertoken && streamUrl.indexOf(apiBase) === 0) streamHeaders.Usertoken = usertoken;
      return [{
        name: "NetMirror (" + platformKey.charAt(0).toUpperCase() + platformKey.slice(1) + ")",
        title: streamTitle,
        url: streamUrl,
        quality: "Auto",
        headers: streamHeaders
      }];
    }
    return null;
  });
}
function getAllEpisodes(contentId, postData, platform, apiBase, targetSeason, targetEpisode) {
  return __async(this, null, function* () {
    const seasonRows = Array.isArray(postData.season) ? postData.season : [];
    const requestedSeasonIdx = seasonRows.findIndex((row) => parseNetMirrorNumber(row.s || row.name || row.title) === targetSeason);
    if (requestedSeasonIdx < 0 || !seasonRows[requestedSeasonIdx].id)
      return [];
    const selectedSeasonIdx = seasonRows.findIndex((row) => row.selected === true);
    const selectedSeasonId = seasonRows[requestedSeasonIdx].id;
    const episodes = [];
    const addEpisodes = (rows, fallbackSeason) => {
      (Array.isArray(rows) ? rows : []).filter(Boolean).forEach((ep) => {
        const epNum = parseNetMirrorNumber(ep.ep) || parseNetMirrorNumber(ep.epNum) || parseNetMirrorNumber(ep.episode_number);
        const sNum = parseNetMirrorNumber(ep.s) || parseNetMirrorNumber(ep.sNum) || parseNetMirrorNumber(ep.season_number) || fallbackSeason;
        if (ep.id && sNum === targetSeason && epNum !== null)
          episodes.push({ id: ep.id, s: sNum, ep: epNum });
      });
    };
    if (requestedSeasonIdx === selectedSeasonIdx) {
      addEpisodes(postData.episodes, targetSeason);
      if (postData.nextPageShow === 1 && !episodes.some((ep) => ep.ep === targetEpisode))
        episodes.push(...yield fetchEpisodesPage(contentId, selectedSeasonId, 2, targetSeason, platform, apiBase, targetEpisode));
    } else {
      episodes.push(...yield fetchEpisodesPage(contentId, selectedSeasonId, 1, targetSeason, platform, apiBase, targetEpisode));
    }
    return episodes;
  });
}
function fetchEpisodesPage(contentId, seasonId, page, seasonNumber, platform, apiBase, targetEpisode) {
  return __async(this, null, function* () {
    const episodes = [];
    let pg = page;
    while (true) {
      const url = `${apiBase}/newtv/episodes.php?id=${seasonId}&page=${pg}`;
      const resp = yield fetch(url, {
        headers: buildNewTvHeaders(platform.ott)
      });
      const data = yield resp.json();
      if (data.episodes) {
        data.episodes.filter((e) => e !== null).forEach((ep) => {
          const epNum = parseNetMirrorNumber(ep.ep) || parseNetMirrorNumber(ep.epNum) || parseNetMirrorNumber(ep.episode_number);
          const sNum = parseNetMirrorNumber(ep.s) || parseNetMirrorNumber(ep.sNum) || parseNetMirrorNumber(ep.season_number) || seasonNumber;
          episodes.push({
            id: ep.id,
            s: sNum,
            ep: epNum
          });
        });
      }
      if (targetEpisode !== undefined && episodes.some((ep) => ep.s === seasonNumber && ep.ep === targetEpisode))
        break;
      if (data.nextPageShow !== 1)
        break;
      pg++;
    }
    return episodes;
  });
}

// ---- NetMirror account (user-supplied login; never stored in this repository) ----
// The website and its player move between netNN.cc domains. Each list is tried in order
// and the first host that answers is kept for the session; redirects to a new netNN host
// are followed, so a moved site is picked up without a provider update.
// (net78.cc / net79.cc are a different "NetMirror" site backed by the MovieBox/aoneroom
// catalog, without play.php/playlist.php, so they are not usable here.)
// net77.cc currently redirects to net11.cc; net52.cc/home redirects there too (2026-12).
var NETMIRROR_WEB_CANDIDATES = ["https://net11.cc", "https://net77.cc", "https://net52.cc"];
var NETMIRROR_PLAYER_CANDIDATES = ["https://net52.cc", "https://net11.cc"];
var NETMIRROR_WEB = "";
var NETMIRROR_PLAYER = "";
var netMirrorWebOverride = "";
var netMirrorPlayerOverride = "";
function netMirrorHostList(override, chosen, candidates) {
  const out = [];
  [override, chosen].concat(candidates).forEach((h) => {
    const v = String(h || "").replace(/\/$/, "");
    if (v && out.indexOf(v) < 0) out.push(v);
  });
  return out;
}
function netMirrorRedirectHost(res) {
  if (!res || res.status < 300 || res.status >= 400) return "";
  const loc = res.headers && res.headers.get ? res.headers.get("location") : "";
  if (!loc) return "";
  try {
    const u = new URL(loc);
    return /^net\w*\.\w+$/i.test(u.hostname) ? `${u.protocol}//${u.hostname}` : "";
  } catch (e) {
    return "";
  }
}
var NETMIRROR_WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
// Accepts {userToken, tHashP}, a "name=value; name=value" cookie string, or the browser
// cookie-export JSON array, in the "cookies" setting.
function netMirrorAccount() {
  const settings = (typeof globalThis !== "undefined" && globalThis.SCRAPER_SETTINGS) || {};
  let userToken = settings.userToken || settings.user_token || "";
  let tHash = settings.tHashP || settings.t_hash_p || "";
  const raw = settings.cookies || settings.cookie || "";
  if (raw && (!userToken || !tHash)) {
    try {
      const list = typeof raw === "string" && raw.trim().startsWith("[") ? JSON.parse(raw) : Array.isArray(raw) ? raw : null;
      if (list) {
        list.forEach((c) => {
          if (c && c.name === "user_token") userToken = userToken || c.value;
          if (c && c.name === "t_hash_p") tHash = tHash || c.value;
        });
      } else {
        String(raw).split(/;\s*/).forEach((part) => {
          const i = part.indexOf("=");
          if (i <= 0) return;
          const k = part.slice(0, i).trim(), v = part.slice(i + 1).trim();
          if (k === "user_token") userToken = userToken || v;
          if (k === "t_hash_p") tHash = tHash || v;
        });
      }
    } catch (e) {}
  }
  netMirrorWebOverride = settings.webBase ? String(settings.webBase).replace(/\/$/, "") : "";
  netMirrorPlayerOverride = settings.playerBase ? String(settings.playerBase).replace(/\/$/, "") : "";
  return userToken && tHash ? { userToken: String(userToken).trim(), tHash: String(tHash).trim() } : null;
}
function netMirrorAccountStreams(targetId, title, mediaType, season, episode) {
  return __async(this, null, function* () {
    const account = netMirrorAccount();
    if (!account) return [];
    const cookie = `t_hash_p=${account.tHash}; user_token=${account.userToken}`;
    const base = { "User-Agent": NETMIRROR_WEB_UA, Cookie: cookie };
    try {
      // Website: first host whose play.php answers with an "h" token (follows netNN redirects).
      let h = "";
      const webQueue = netMirrorHostList(netMirrorWebOverride, NETMIRROR_WEB, NETMIRROR_WEB_CANDIDATES);
      for (let i = 0; i < webQueue.length && i < 8 && !h; i++) {
        const host = webQueue[i];
        let play;
        try {
          play = yield fetch(`${host}/play.php`, {
            method: "POST",
            redirect: "manual",
            headers: __spreadValues(__spreadValues({}, base), { "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8", "X-Requested-With": "XMLHttpRequest", Referer: `${host}/home` }),
            body: "id=" + encodeURIComponent(targetId),
            timeoutMs: 8000
          });
        } catch (e) {
          continue;
        }
        const moved = netMirrorRedirectHost(play);
        if (moved) {
          if (webQueue.indexOf(moved) < 0) webQueue.splice(i + 1, 0, moved);
          continue;
        }
        const playText = yield play.text();
        if (play.status === 429 || /too many requests|stop abuse/i.test(playText)) throw netMirrorRateLimited();
        let parsed = null;
        try { parsed = JSON.parse(playText); } catch (e) {}
        if (!parsed || typeof parsed.h !== "string") continue;
        NETMIRROR_WEB = host;
        h = parsed.h;
        if (!h || /in=unknown/i.test(h)) {
          console.log("[NetMirror] Account login not accepted (expired cookies?)");
          return [];
        }
      }
      if (!h) {
        console.log("[NetMirror] No NetMirror web mirror answered");
        return [];
      }
      // Player: first host that returns the player page with data-h.
      let page = "";
      const playerQueue = netMirrorHostList(netMirrorPlayerOverride, NETMIRROR_PLAYER, NETMIRROR_PLAYER_CANDIDATES);
      for (let i = 0; i < playerQueue.length && i < 6 && !page; i++) {
        const host = playerQueue[i];
        try {
          const frame = yield fetch(`${host}/play.php?id=${encodeURIComponent(targetId)}&${h}`, { headers: __spreadValues(__spreadValues({}, base), { Referer: `${NETMIRROR_WEB}/` }), timeoutMs: 8000 });
          const text = yield frame.text();
          if (/data-h="[^"]+"/.test(text)) {
            NETMIRROR_PLAYER = host;
            page = text;
          } else if (/err:\s*100\d/i.test(text)) {
            // The NetMirror player answered but refused this login; other hosts would too.
            NETMIRROR_PLAYER = host;
            console.log("[NetMirror] Player refused the login (expired cookies?)");
            break;
          }
        } catch (e) {}
      }
      const attr = (name) => (page.match(new RegExp(name + '="([^"]*)"')) || [])[1] || "";
      const dataH = attr("data-h"), dataTime = attr("data-time") || String(Math.floor(Date.now() / 1000));
      const dataTitle = attr("data-title") || title;
      if (!dataH) return [];
      const listRes = yield fetch(`${NETMIRROR_PLAYER}/playlist.php?id=${encodeURIComponent(targetId)}&t=${encodeURIComponent(dataTitle)}&tm=${dataTime}&h=${encodeURIComponent(dataH)}`, {
        headers: __spreadValues(__spreadValues({}, base), { Referer: `${NETMIRROR_PLAYER}/play.php?id=${targetId}` }),
        timeoutMs: 10000
      });
      const listText = yield listRes.text();
      if (listRes.status === 429 || /too many requests|stop abuse/i.test(listText)) throw netMirrorRateLimited();
      const list = JSON.parse(listText);
      const item = Array.isArray(list) ? list[0] : list;
      const sources = (item && item.sources) || [];
      const tracks = ((item && item.tracks) || []).filter((t) => t && t.file && /captions|subtitles/i.test(t.kind || "captions"));
      const headers = { Referer: `${NETMIRROR_PLAYER}/`, Origin: NETMIRROR_PLAYER, "User-Agent": NETMIRROR_WEB_UA };
      const subtitles = tracks.map((t) => ({ url: new URL(String(t.file).replace(/\\\//g, "/"), NETMIRROR_PLAYER + "/").toString(), language: t.language || t.label || "en", name: t.label || "Subtitle", headers }));
      const streamTitle = mediaType === "tv" ? title + " S" + String(season).padStart(2, "0") + "E" + String(episode).padStart(2, "0") : title;
      const out = sources
        .filter((src) => src && src.file && !/in=unknown/i.test(src.file))
        .slice(0, 1) // the first source is the full master playlist (all qualities + audio tracks)
        .map((src) => ({
          name: "NetMirror (Netflix · account)",
          title: streamTitle + " · " + (src.label || "Auto"),
          url: new URL(String(src.file).replace(/\\\//g, "/"), NETMIRROR_PLAYER + "/").toString(),
          quality: /full hd|1080/i.test(src.label || "") ? "1080p" : "Auto",
          headers,
          subtitles
        }));
      return out;
    } catch (e) {
      if (e && e.netMirrorRateLimited) throw e;
      console.log("[NetMirror] Account path failed: " + (e && e.message));
      return [];
    }
  });
}
function onSettings() {
  return [{
    type: "text",
    key: "cookies",
    label: "NetMirror login (paste your net11.cc cookies: t_hash_p and user_token, or the cookie-export JSON)",
    default: ""
  }, {
    type: "text",
    key: "usertoken",
    label: "NetMirror TV Usertoken (optional, from your own OTP unlock in the NetMirror TV app)",
    default: ""
  }];
}
module.exports = { getStreams, selectNetMirrorSearchResult, onSettings };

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
