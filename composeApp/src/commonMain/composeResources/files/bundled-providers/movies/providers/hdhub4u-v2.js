// HDHub4u (new17.hdhub4u.cl; hdhub4u.hot is only a link page) — HubCloud / HubCDN / MultiCloudLinks links for Bollywood, Hindi-dubbed movies and web series.
// Built 2026-12 for Morrow (QuickJS provider runtime).
// Chain (2026-12): TMDB -> current domain (hdhub4u.hot host API) -> pingora search (IMDb id) -> post ->
//   quality link: HubCloud/HubDrive/HubCDN directly, or "?id=" redirect (10 s client-side timer, read directly)
//   -> hblinks page -> HubCloud + MultiCloudLinks /view -> /watch (streamSrc1/2 direct files).
const PROVIDER = 'HDHub4u';

// ---------------------------------------------------------------------------
// Shared helpers (same block in every Morrow desi provider of 2026-12):
// HTTP with timeouts, TMDB lookup, link checking and the file-host resolvers
// HubCloud / HubDrive / HubCDN / GDFlix / DriveSeed / pixeldrain / 10Gbps.
// ---------------------------------------------------------------------------
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const TMDB_KEY_FALLBACK = '439c478a771f35c05022f9feabcca01c';
const REQUEST_TIMEOUT_MS = 10000;
const CHECK_TIMEOUT_MS = 6000;
// GDFlix/DriveSeed generate the instant file on demand; the redirect can take 10-15 s.
const INSTANT_TIMEOUT_MS = 18000;

function log(msg) { try { console.log('[' + PROVIDER + '] ' + msg); } catch (e) {} }

function httpFetch(url, options, timeoutMs) {
    const ms = timeoutMs || REQUEST_TIMEOUT_MS;
    let timer;
    const opts = Object.assign({ timeoutMs: ms }, options || {});
    opts.headers = Object.assign({ 'User-Agent': UA }, (options && options.headers) || {});
    return Promise.race([
        fetch(url, opts),
        new Promise((_, reject) => { timer = setTimeout(() => reject(new Error('timeout ' + url)), ms + 500); })
    ]).finally(() => clearTimeout(timer));
}

async function getText(url, headers, timeoutMs) {
    try {
        const res = await httpFetch(url, { headers: headers || {} }, timeoutMs);
        if (!res || !res.ok) return '';
        return await res.text();
    } catch (e) { return ''; }
}

async function getJson(url, headers, timeoutMs) {
    try {
        const res = await httpFetch(url, { headers: Object.assign({ Accept: 'application/json' }, headers || {}) }, timeoutMs);
        if (!res || !res.ok) return null;
        return await res.json();
    } catch (e) { return null; }
}

async function postForm(url, fields, headers, timeoutMs) {
    const body = Object.keys(fields).map((k) => encodeURIComponent(k) + '=' + encodeURIComponent(fields[k])).join('&');
    try {
        const res = await httpFetch(url, {
            method: 'POST',
            body: body,
            headers: Object.assign({ 'Content-Type': 'application/x-www-form-urlencoded' }, headers || {})
        }, timeoutMs);
        if (!res || !res.ok) return '';
        return await res.text();
    } catch (e) { return ''; }
}

// One redirect hop without following it: returns the absolute Location or ''.
async function redirectTarget(url, headers, timeoutMs) {
    try {
        const res = await httpFetch(url, { redirect: 'manual', headers: headers || {} }, timeoutMs || CHECK_TIMEOUT_MS);
        const loc = res && res.headers && res.headers.get && res.headers.get('location');
        return loc ? new URL(loc, url).toString() : '';
    } catch (e) { return ''; }
}

function decodeHtml(s) {
    return String(s || '')
        .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
        .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCharCode(parseInt(n, 16)))
        .replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#039;|&apos;/g, "'")
        .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ');
}

function stripTags(s) { return decodeHtml(String(s || '').replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').trim(); }

function absUrl(href, base) {
    try { return new URL(decodeHtml(href), base).toString(); } catch (e) { return ''; }
}

function b64decode(s) {
    try {
        let t = String(s || '').replace(/-/g, '+').replace(/_/g, '/').replace(/\s+/g, '');
        while (t.length % 4) t += '=';
        return atob(t);
    } catch (e) { return ''; }
}

function normTitle(s) {
    return decodeHtml(String(s || '')).toLowerCase()
        .replace(/&/g, ' and ').replace(/['’`]/g, '')
        .replace(/[^a-z0-9]+/g, ' ').replace(/\s+/g, ' ').trim();
}

function slugify(s) { return normTitle(s).replace(/\s+/g, '-'); }

// True when every word of the wanted title appears at the start of the candidate title.
function titleMatches(wanted, candidate) {
    const w = normTitle(wanted).replace(/^the /, '');
    const c = normTitle(candidate).replace(/^(download|watch) /, '').replace(/^the /, '');
    if (!w || !c) return false;
    if (c === w) return true;
    if (c.indexOf(w + ' ') !== 0) return false;
    // "Fight Club" must not match "Fight Club Returns" etc.: what follows must be year/season/meta.
    const rest = c.slice(w.length + 1);
    return /^(19|20)\d{2}\b|^(season|s\d|series|hindi|dual|multi|full|web|movie|tv|complete|all|part|\d{3,4}p)/.test(rest);
}

function parseQuality(s) {
    const t = String(s || '').toLowerCase();
    if (/2160p|\b4k\b|uhd/.test(t)) return '2160p';
    if (/1080p/.test(t)) return '1080p';
    if (/720p/.test(t)) return '720p';
    if (/480p/.test(t)) return '480p';
    if (/360p/.test(t)) return '360p';
    return 'Unknown';
}

function parseSize(s) {
    const m = String(s || '').match(/(\d+(?:\.\d+)?)\s*(GB|MB)/i);
    return m ? m[1] + ' ' + m[2].toUpperCase() : '';
}

function sizeMb(size) {
    const m = String(size || '').match(/([\d.]+)\s*(GB|MB)/i);
    if (!m) return 0;
    return parseFloat(m[1]) * (/GB/i.test(m[2]) ? 1024 : 1);
}

function qualityRank(q) { return { '2160p': 5, '1080p': 4, '720p': 3, '480p': 2, '360p': 1 }[q] || 0; }

function pad2(n) { return String(n).padStart(2, '0'); }

async function getTmdb(tmdbId, type) {
    const key = (typeof globalThis !== 'undefined' && typeof globalThis.TMDB_API_KEY === 'string' && globalThis.TMDB_API_KEY.trim()) || TMDB_KEY_FALLBACK;
    const kind = type === 'movie' ? 'movie' : 'tv';
    const data = await getJson('https://api.themoviedb.org/3/' + kind + '/' + encodeURIComponent(tmdbId) +
        '?api_key=' + key + '&append_to_response=external_ids', {}, 8000);
    if (!data || !(data.title || data.name)) return null;
    const date = kind === 'movie' ? data.release_date : data.first_air_date;
    return {
        title: kind === 'movie' ? data.title : data.name,
        originalTitle: data.original_title || data.original_name || '',
        year: date ? Number(String(date).slice(0, 4)) : 0,
        poster: data.poster_path || '',
        backdrop: data.backdrop_path || '',
        imdbId: (data.external_ids && data.external_ids.imdb_id) || data.imdb_id || ''
    };
}

// "ok": answered with a non-HTML body; "dead": definite refusal / HTML error page;
// "unknown": the check itself timed out (the link may still play).
// When `info` is given, the file name from Content-Disposition is stored in info.fileName.
async function checkLink(url, headers, info) {
    const looksLikeVideo = (res) => {
        if (!res || !(res.status === 200 || res.status === 206)) return false;
        const ct = String((res.headers && res.headers.get && res.headers.get('content-type')) || '').toLowerCase();
        if (/text\/|json|html/.test(ct)) return false;
        if (info) {
            const cd = String((res.headers.get && res.headers.get('content-disposition')) || '');
            const fn = cd.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i);
            if (fn) { try { info.fileName = decodeURIComponent(fn[1]); } catch (e) { info.fileName = fn[1]; } }
        }
        return true;
    };
    // Drive-backed workers.dev mirrors answer HEAD (and tiny ranges) with success even when
    // the file's Drive download quota is exhausted; a 1 MiB range is refused in that case.
    // Presigned S3/R2 links (HubCloud "FSL") are signed for GET only: HEAD answers 403.
    const presigned = /[?&]X-Amz-Signature=/i.test(url);
    const headFirst = !/\.workers\.dev\//i.test(url) && !presigned;
    const probeRange = /\.workers\.dev\//i.test(url) ? 'bytes=0-1048575' : 'bytes=0-1';
    if (headFirst) try {
        const head = await httpFetch(url, { method: 'HEAD', headers: headers || {} }, CHECK_TIMEOUT_MS);
        if (looksLikeVideo(head)) return 'ok';
        if (!head || !head.status) return 'unknown';
        if (head.status === 404 || head.status === 410) return 'dead';
        // 403/405/5xx on HEAD is not conclusive (method-signed URLs, cold workers): try a range GET.
    } catch (e) { return 'unknown'; }
    try {
        const get = await httpFetch(url, { headers: Object.assign({}, headers || {}, { Range: probeRange }) }, CHECK_TIMEOUT_MS);
        if (!get || !get.status) return 'unknown';
        if (!looksLikeVideo(get)) return 'dead';
        if (!/\.workers\.dev\//i.test(url)) return 'ok';
        // Some over-quota Drive mirrors still serve small closed ranges but refuse the large /
        // open-ended request ("bytes=0-") a player sends: ask for that with a body-less HEAD.
        const full = await httpFetch(url, { method: 'HEAD', headers: Object.assign({}, headers || {}, { Range: 'bytes=0-' }) }, CHECK_TIMEOUT_MS);
        if (!full || !full.status) return 'unknown';
        return full.status === 401 || full.status === 403 || full.status === 404 || full.status === 410 ? 'dead' : 'ok';
    } catch (e) { return 'unknown'; }
}

// HLS playlists are checked by fetching the playlist itself.
async function checkPlaylist(url, headers) {
    try {
        const res = await httpFetch(url, { headers: headers || {} }, CHECK_TIMEOUT_MS);
        if (!res || !res.status) return 'unknown';
        if (!res.ok) return 'dead';
        const body = await res.text();
        return /#EXTM3U/.test(body) ? 'ok' : 'dead';
    } catch (e) { return 'unknown'; }
}

function isDirectHost(url) {
    return /(\.r2\.cloudflarestorage\.com|\.r2\.dev|\.workers\.dev|googleusercontent\.com|pixeldrain\.[a-z]+\/api\/file)/i.test(url);
}

// --- pixeldrain: keep only files that still exist --------------------------------
async function resolvePixeldrain(href) {
    const m = String(href).match(/pixeldrain\.[a-z]+\/(?:u|api\/file)\/([A-Za-z0-9]+)/i);
    if (!m) return null;
    const info = await getJson('https://pixeldrain.dev/api/file/' + m[1] + '/info', {}, CHECK_TIMEOUT_MS);
    if (!info || !info.id) return null;
    return { url: 'https://pixeldrain.dev/api/file/' + m[1] + '?download', server: 'Pixeldrain', fileName: info.name || '', size: info.size ? (info.size / 1073741824).toFixed(2) + ' GB' : '' };
}

// --- HubCloud "10Gbps" button: walk the redirects to the ?link= googleusercontent file --
async function resolveTenGbps(url) {
    let current = url;
    for (let hop = 0; hop < 5; hop++) {
        const next = await redirectTarget(current, { Referer: 'https://hubcloud.mov/' });
        if (!next) break;
        const m = next.match(/[?&](?:link|url)=([^&]+)/);
        if (m) {
            let direct = m[1];
            try { direct = decodeURIComponent(direct); } catch (e) {}
            if (/^https?:\/\//.test(direct)) return direct;
        }
        if (/googleusercontent\.com/i.test(next)) return next;
        current = next;
    }
    return null;
}

// --- HubCloud (drive/video page -> gamerxyt/hubcloud.php -> server buttons) -------
async function resolveHubCloud(url, referer) {
    const page = await getText(url, { Referer: referer || url });
    if (!page) return [];
    let next = (page.match(/var\s+url\s*=\s*['"]([^'"]+)['"]/) || [])[1] ||
        (page.match(/href="(https?:\/\/[^"]*hubcloud\.php\?[^"]+)"/) || [])[1] ||
        (page.match(/<a[^>]+id="download"[^>]+href="([^"]+)"/) || [])[1] || '';
    let html = page;
    if (next) {
        next = absUrl(next, url);
        html = await getText(next, { Referer: url }, 12000);
        if (!html) return [];
    }
    const fileName = stripTags((html.match(/<div[^>]*class="[^"]*card-header[^"]*"[^>]*>([\s\S]*?)<\/div>/i) || [])[1] || '') ||
        stripTags((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '');
    const size = parseSize((html.match(/id="size"[^>]*>([^<]*)/i) || [])[1] || '');
    const out = [];
    const pending = [];
    const re = /<a\s[^>]*href="(https?:\/\/[^"]+)"[^>]*>([\s\S]*?)<\/a>/gi;
    const seen = {};
    let m;
    while ((m = re.exec(html)) !== null) {
        const href = decodeHtml(m[1]);
        const text = stripTags(m[2]).toLowerCase();
        if (seen[href] || /\/tg\/go|telegram|hbplay|\.zip(\?|$)/i.test(href + ' ' + text)) continue;
        seen[href] = true;
        if (/pixeldrain\./i.test(href)) {
            pending.push(resolvePixeldrain(href).then((r) => { if (r) out.push(Object.assign(r, { fileName: fileName || r.fileName, size: size || r.size })); }));
        } else if (/10gbps/.test(text) || /^https?:\/\/(pixel|gpdl\d*|fsl|10gbps)\.hubcloud\./i.test(href)) {
            pending.push(resolveTenGbps(href).then((u) => { if (u) out.push({ url: u, server: '10Gbps', fileName: fileName, size: size }); }));
        } else if (/(fsl|server|download)/.test(text) && isDirectHost(href)) {
            out.push({ url: href, server: /fslv2/.test(text) ? 'FSLv2' : /fsl/.test(text) ? 'FSL' : 'Direct', fileName: fileName, size: size });
        } else if (/fsl/.test(text) && /^https?:\/\//.test(href) && !/hubcloud\.[a-z]+\/(drive|video)/i.test(href)) {
            out.push({ url: href, server: 'FSL', fileName: fileName, size: size });
        }
    }
    if (pending.length) await Promise.all(pending);
    return out;
}

// --- HubDrive file page -> its HubCloud link ----------------------------------
async function resolveHubDrive(url, referer) {
    const html = await getText(url, { Referer: referer || url });
    const hub = (html.match(/href="(https?:\/\/hubcloud\.[a-z]+\/(?:drive|video)\/[^"]+)"/i) || [])[1];
    return hub ? resolveHubCloud(hub, url) : [];
}

// --- HubCDN "Instant": base64 redirect to .../dl/?link=<googleusercontent> --------
async function resolveHubCdn(url) {
    const html = await getText(url, {});
    const reurl = (html.match(/reurl\s*=\s*"([^"]+)"/) || [])[1] || '';
    let target = reurl;
    const r = reurl.match(/[?&]r=([^&]+)/);
    if (r) target = b64decode(decodeURIComponent(r[1]));
    const link = (target.match(/[?&]link=(https?:\/\/[^&]+)/) || [])[1];
    if (!link) return [];
    let direct = link;
    try { direct = decodeURIComponent(link); } catch (e) {}
    return [{ url: direct, server: 'HubCDN', fileName: '', size: '' }];
}

// --- GDFlix / DriveSeed (same file-page software): "Instant DL" -> ?url=<google file> --
async function resolveFilePage(url, label, referer) {
    let pageUrl = url;
    let html = '';
    for (let i = 0; i < 3 && !html; i++) {
        const res = await httpFetch(pageUrl, { headers: { Referer: referer || pageUrl } }).catch(() => null);
        if (!res || !res.ok) return [];
        const finalUrl = res.url || pageUrl;
        const body = await res.text();
        // DriveSeed "r?key=" pages are a one-line JS redirect to /file/<id>.
        const jsRedirect = body.length < 3000 && (body.match(/location\.replace\("([^"]+)"\)/) || [])[1];
        if (jsRedirect) {
            if (jsRedirect === '/404') return [];
            pageUrl = absUrl(jsRedirect, finalUrl);
            continue;
        }
        pageUrl = finalUrl;
        html = body;
    }
    if (!html) return [];
    const fileName = stripTags((html.match(/Name\s*:\s*([^<]+)</i) || [])[1] || '');
    const size = parseSize((html.match(/Size\s*:\s*([^<|]+)/i) || [])[1] || '');
    const out = [];
    const pending = [];
    const re = /<a\s[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi;
    let m;
    while ((m = re.exec(html)) !== null) {
        const href = absUrl(m[1], pageUrl);
        const text = stripTags(m[2]).toLowerCase();
        if (/instant\s*(dl|download)/.test(text)) {
            pending.push(redirectTarget(href, { Referer: pageUrl }, INSTANT_TIMEOUT_MS).then((loc) => {
                const q = loc.match(/[?&]url=([^&]+)/);
                let direct = q ? q[1] : (/googleusercontent\.com/.test(loc) ? loc : '');
                try { direct = decodeURIComponent(direct); } catch (e) {}
                // These generated Google links stop answering ~1-2 min after they are made.
                if (/^https?:\/\//.test(direct)) out.push({ url: direct, server: label + ' Instant', fileName: fileName, size: size, shortLived: true });
            }));
        } else if (/pixeldrain\./i.test(href)) {
            pending.push(resolvePixeldrain(href).then((r) => { if (r) out.push(Object.assign(r, { fileName: fileName || r.fileName, size: size || r.size })); }));
        }
    }
    if (pending.length) await Promise.all(pending);
    return out;
}

// --- MultiCloudLinks: "/view/<id>" download page -> "/watch/<id>" player page -------
// The player page has no captcha; its script holds the file URLs directly:
//   const streamSrc1 = "https://dr1.multidownload.click/d/...&action=watch"
//   const streamSrc2 = "https://dr1.multidownload.cyou/d/...&action=watch"
// plus a prepareSrc (&action=prepare) that the page only opens (as an SSE "transfer")
// after both stream URLs failed, so it is not needed for normal playback.
async function resolveMultiCloud(url, referer) {
    let watchUrl = url;
    if (/\/view\//i.test(url)) {
        const res = await httpFetch(url, { headers: { Referer: referer || url } }).catch(() => null);
        if (!res || !res.ok) return [];
        const viewUrl = res.url || url;
        const html = await res.text().catch(() => '');
        const watch = (html.match(/href=['"](https?:\/\/[^'"]*multicloudlinks\.[a-z]+\/watch\/[^'"]+)['"]/i) || [])[1];
        if (!watch) return [];
        watchUrl = absUrl(watch, viewUrl);
        referer = viewUrl;
    }
    const res = await httpFetch(watchUrl, { headers: { Referer: referer || watchUrl } }).catch(() => null);
    if (!res || !res.ok) return [];
    const pageUrl = res.url || watchUrl;
    const html = await res.text().catch(() => '');
    let origin = '';
    try { origin = new URL(pageUrl).origin; } catch (e) { return []; }
    const fileName = stripTags((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '').replace(/\s*-\s*Premium Stream\s*$/i, '');
    const headers = { Referer: origin + '/', 'User-Agent': UA };
    const out = [];
    const seen = {};
    const re = /const\s+(?:streamSrc\d*|dbStreamSrc)\s*=\s*["'](https?:\/\/[^"']+)["']/g;
    let m;
    while ((m = re.exec(html)) !== null) {
        const u = decodeHtml(m[1]);
        if (seen[u] || /action=prepare/i.test(u)) continue;
        seen[u] = true;
        out.push({ url: u, server: 'MultiCloud', fileName: fileName, size: '', headers: headers });
    }
    return out;
}

// Dispatch any supported host link to its resolver.
async function resolveHost(url, referer) {
    try {
        if (/multicloudlinks\.[a-z]+\/(view|watch)\//i.test(url)) return await resolveMultiCloud(url, referer);
        if (/hubcloud\.[a-z]+\/(drive|video)\//i.test(url)) return await resolveHubCloud(url, referer);
        if (/hubdrive\.[a-z]+\/file\//i.test(url)) return await resolveHubDrive(url, referer);
        if (/hubcdn\.[a-z]+\/file\//i.test(url)) return await resolveHubCdn(url);
        if (/gdflix\.|fastdlserver\./i.test(url)) return await resolveFilePage(url, 'GDFlix', referer);
        if (/driveseed\.|driveleech\./i.test(url)) return await resolveFilePage(url, 'DriveSeed', referer);
        if (/pixeldrain\./i.test(url)) { const r = await resolvePixeldrain(url); return r ? [r] : []; }
    } catch (e) { log('resolve failed ' + url + ': ' + e.message); }
    return [];
}

// Checks every candidate, drops dead ones and builds the Morrow stream objects.
// cand: {url, server, fileName, size, quality, label, headers, subtitles, type}
async function finalizeStreams(cands, meta) {
    const seen = {};
    const list = cands.filter((c) => c && c.url && !seen[c.url] && (seen[c.url] = true));
    const infos = list.map(() => ({}));
    const checks = await Promise.all(list.map((c, i) => c.state ? c.state : /\.m3u8|\/hls/i.test(c.url) ? checkPlaylist(c.url, c.headers) : checkLink(c.url, c.headers, infos[i])));
    list.forEach((c, i) => { if (!c.fileName && infos[i].fileName) c.fileName = infos[i].fileName; });
    const out = [];
    list.forEach((c, i) => {
        if (checks[i] === 'dead') return;
        const text = (c.fileName || '') + ' ' + (c.label || '') + ' ' + (c.langHint || '');
        const quality = c.quality && c.quality !== 'Unknown' ? c.quality : parseQuality((c.fileName || '') + ' ' + (c.label || ''));
        const size = c.size || parseSize(c.label || '');
        const hindi = /hindi|\bhin\b/i.test(text);
        const lines = [
            (c.fileName || (meta.title + (meta.year ? ' (' + meta.year + ')' : '') + ' ' + (c.label || ''))).trim(),
            [quality !== 'Unknown' ? quality : '', size ? '💾 ' + size : '', c.server || '', checks[i] === 'ok' ? '✅ checked' : '⚠️ unverified', c.shortLived ? '⏱ play soon (link expires in ~1 min)' : ''].filter(Boolean).join(' | ')
        ];
        const stream = {
            name: PROVIDER + ' | ' + (quality !== 'Unknown' ? quality : 'Auto') + (c.server ? ' | ' + c.server : ''),
            title: lines.join('\n'),
            url: c.url,
            quality: quality !== 'Unknown' ? quality : 'Auto',
            size: size || undefined,
            headers: c.headers || undefined
        };
        if (c.type) stream.type = c.type;
        if (c.subtitles && c.subtitles.length) stream.subtitles = c.subtitles;
        if (hindi) stream.language = 'hi';
        stream._rank = (checks[i] === 'ok' ? 100 : 0) + (c.shortLived ? 0 : 50) + qualityRank(quality) * 10 + Math.min(9, sizeMb(size) / 2048);
        out.push(stream);
    });
    out.sort((a, b) => b._rank - a._rank);
    out.forEach((s) => { delete s._rank; });
    log('links: ' + out.length + ' live of ' + list.length);
    return out;
}

// --- Embed players (JWPlayer pages: vidmoly, lulustream/lplaygo, ...) -----------------
// Dean Edwards p,a,c,k,e,d unpacker (pure string substitution, nothing is evaluated).
function unpackPacked(html) {
    const m = String(html).match(/}\('([\s\S]*?)',\s*(\d+),\s*(\d+),\s*'([\s\S]*?)'\.split\('\|'\)/);
    if (!m) return '';
    const payload = m[1].replace(/\'/g, "'");
    const radix = Number(m[2]);
    const words = m[4].split('|');
    return payload.replace(/\b\w+\b/g, (w) => {
        const i = parseInt(w, radix);
        return !isNaN(i) && i < words.length && words[i] ? words[i] : w;
    });
}

// Reads the "sources"/"tracks" of a JWPlayer setup from an embed page.
async function extractJwEmbed(embedUrl, referer) {
    let origin = '';
    try { origin = new URL(embedUrl).origin; } catch (e) { return null; }
    const res = await httpFetch(embedUrl, { headers: { Referer: referer } }).catch(() => null);
    if (!res || !res.ok) return null;
    const finalUrl = res.url || embedUrl;
    try { origin = new URL(finalUrl).origin; } catch (e) {}
    let html = await res.text();
    if (/eval\(function\(p,a,c,k,e,d\)/.test(html)) html += '\n' + unpackPacked(html);
    let title = stripTags((html.match(/<title>([^<]*)<\/title>/i) || [])[1] || '');
    if (!title || /^(embed|player|watch)$/i.test(title)) title = stripTags((html.match(/name="description"\s+content="([^"]*)"/i) || [])[1] || '');
    const files = [];
    // StreamWish-style players keep their HLS URLs in a "links" object (hls2 = absolute CDN URL).
    const links = html.match(/var\s+links\s*=\s*(\{[^}]*\})/);
    if (links) {
        try {
            const obj = JSON.parse(links[1]);
            ['hls4', 'hls2', 'hls3'].forEach((k) => { if (obj[k] && /\.m3u8/.test(obj[k])) files.push(obj[k]); });
        } catch (e) {}
    }
    const re = /(?:file|src)\s*:\s*["']([^"']+\.(?:m3u8|mp4)[^"']*)["']/g;
    let m;
    while ((m = re.exec(html)) !== null) if (files.indexOf(m[1]) < 0) files.push(m[1]);
    const subtitles = [];
    const tr = /\{\s*file\s*:\s*["']([^"']+\.(?:vtt|srt)[^"']*)["']\s*,\s*label\s*:\s*["']([^"']+)["']\s*,\s*kind\s*:\s*["']captions["']/g;
    while ((m = tr.exec(html)) !== null) {
        if (/empty\.srt/.test(m[1])) continue;
        const lang = m[2];
        subtitles.push({ url: absUrl(m[1], finalUrl), language: lang.slice(0, 2).toLowerCase(), name: lang });
    }
    if (!files.length) return null;
    const headers = { Referer: origin + '/', Origin: origin, 'User-Agent': UA };
    // Several mirrors of one file: keep the first that answers with a playlist.
    const urls = files.slice(0, 3).map((f) => absUrl(f, finalUrl));
    const states = await Promise.all(urls.map((u) => /\.m3u8/.test(u) ? checkPlaylist(u, headers) : checkLink(u, headers)));
    let pick = states.indexOf('ok');
    if (pick < 0) pick = states.indexOf('unknown');
    if (pick < 0) return null;
    return { title: title, url: urls[pick], headers: headers, subtitles: subtitles, state: states[pick] };
}

// ---------------------------------------------------------------------------
// HDHub4u: the site search is a Typesense proxy (search.pingora.fyi) that also
// indexes the IMDb id, so posts are found by IMDb id first and by title second.
// Movies: HubCloud "drive" buttons per quality. Series: one post per season with
// "EPiSODE N" blocks; each quality line has HubDrive (-> HubCloud) and HubCDN
// "Instant" (-> googleusercontent) links.
// ---------------------------------------------------------------------------
// Known site domains (newest first). The current one is also looked up at run time.
const KNOWN_SITES = ['https://new17.hdhub4u.cl'];
// hdhub4u.hot is the official "link page": its script asks these endpoints for
// {"c": base64(current site URL)} and sends visitors there.
const LINK_PAGE = 'https://hdhub4u.hot/';
const HOST_APIS = [
    'https://h4.suncdn.org/host/',
    'https://points.topapii.com/host/',
    'https://ml.theapii.org/host/',
    'https://dns.pingora.fyi/v2/host'
];
const DISCOVERY_TIMEOUT_MS = 5000;
const SEARCH_URL = 'https://search.pingora.fyi/collections/post/documents/search';
const MAX_MOVIE_LINKS = 8;
// Overall budget: link resolution stops waiting after this point so that, with the
// final link check (~6 s), the provider answers within ~25 s even when hosts hang.
const RESOLVE_DEADLINE_MS = 17000;

let discoveredSites = null;
let discoveredAt = 0;

function originOf(u) {
    try { return /^https?:\/\//i.test(u) ? new URL(u).origin : ''; } catch (e) { return ''; }
}

async function siteFromHostApi(api) {
    const d = new Date();
    const v = d.getFullYear() * 1e6 + (d.getMonth() + 1) * 1e4 + d.getDate() * 100 + d.getHours() + 1;
    const data = await getJson(api + '?v=' + v, { Referer: LINK_PAGE, Origin: originOf(LINK_PAGE) }, DISCOVERY_TIMEOUT_MS);
    if (!data || typeof data !== 'object' || !data.c) return '';
    return originOf(b64decode(String(data.c)).trim());
}

// Current site origin(s) first, then the known fallbacks. Never throws.
async function discoverSites() {
    if (discoveredSites && Date.now() - discoveredAt < 30 * 60 * 1000) return discoveredSites;
    const found = [];
    const add = (o) => { if (o && /hdhub4u/i.test(o) && found.indexOf(o) < 0) found.push(o); };
    try {
        (await Promise.all(HOST_APIS.map((a) => siteFromHostApi(a).catch(() => '')))).forEach(add);
        if (!found.length) {
            // The endpoint list may have changed: read it from the link page itself.
            const page = await getText(LINK_PAGE, {}, DISCOVERY_TIMEOUT_MS);
            const apis = [];
            const re = /atob\(\s*["']([A-Za-z0-9+/=]+)["']\s*\)/g;
            let m;
            while ((m = re.exec(page)) !== null) {
                const s = b64decode(m[1]);
                if (/^https?:\/\/[^\s"']+\/host\/?$/i.test(s) && HOST_APIS.indexOf(s) < 0) apis.push(s);
            }
            (await Promise.all(apis.slice(0, 6).map((a) => siteFromHostApi(a).catch(() => '')))).forEach(add);
        }
    } catch (e) { log('domain lookup failed: ' + e.message); }
    const live = found.length > 0;
    KNOWN_SITES.forEach(add);
    if (live) { discoveredSites = found; discoveredAt = Date.now(); }
    return found;
}

async function searchPosts(base, query) {
    const url = SEARCH_URL + '?q=' + encodeURIComponent(query) +
        '&query_by=post_title,category,stars,director,imdb_id&query_by_weights=4,2,2,2,4' +
        '&sort_by=sort_by_date:desc&limit=15&highlight_fields=none&use_cache=true&page=1';
    const data = await getJson(url, { Referer: base + '/', Origin: base });
    return ((data && data.hits) || []).map((h) => h.document).filter(Boolean);
}

function seasonOf(title) {
    const m = String(title).match(/season\s*0*(\d+)|\bS0*(\d+)\b/i);
    return m ? Number(m[1] || m[2]) : 0;
}

function pickPost(docs, meta, isTv, season) {
    let best = null;
    for (const d of docs) {
        const title = decodeHtml(d.post_title || '');
        const byImdb = meta.imdbId && d.imdb_id === meta.imdbId;
        if (!byImdb && !titleMatches(meta.title, title) && !(meta.originalTitle && titleMatches(meta.originalTitle, title))) continue;
        const isSeries = /season|episode|series/i.test(title);
        if (isTv !== isSeries) continue;
        let score = byImdb ? 3 : 1;
        if (isTv) {
            if (seasonOf(title) !== Number(season)) continue;
        } else if (meta.year) {
            const y = Number((title.match(/\((19|20)\d{2}\)/) || ['', 0])[0].slice(1, 5));
            if (y && Math.abs(y - meta.year) > 1) continue;
            if (y === meta.year) score += 1;
        }
        if (!best || score > best.score) best = { url: d.permalink, title: title, score: score };
    }
    return best;
}

// Movie posts list one link per quality. Some go straight to HubCloud/HubDrive/HubCDN,
// newer ones to a "?id=" redirect page (greenmotors, ...) that leads to an hblinks page
// (HubCloud + MultiCloudLinks mirrors), and "WATCH" goes to a MultiCloudLinks player.
function movieEntries(html, pageUrl) {
    const out = [];
    const seen = {};
    const re = /<a\s[^>]*href="(https?:\/\/[^"]+)"[^>]*>([\s\S]*?)<\/a>/gi;
    let m;
    while ((m = re.exec(html)) !== null) {
        const url = decodeHtml(m[1]);
        const label = stripTags(m[2]);
        if (seen[url]) continue;
        const direct = /^https?:\/\/(?:hubcloud|hubdrive|hubcdn)\.[a-z]+\/(?:drive|video|file)\//i.test(url) ||
            /multicloudlinks\.[a-z]+\/(?:view|watch)\//i.test(url);
        const redirect = !direct && /[?&]id=[A-Za-z0-9+/=%_-]{20,}/.test(url) && !/hdhub4u\./i.test(url);
        if (!direct && !redirect) continue;
        const isWatch = /\bwatch\b|\bplayer\b/i.test(label);
        if (!/\d{3,4}p|4k/i.test(label) && !isWatch) continue;
        seen[url] = true;
        out.push({ label: isWatch ? 'Watch' : label, url: url, redirect: redirect });
    }
    // Prefer one link per quality/size: the page lists x264 and HEVC variants.
    return out.slice(0, MAX_MOVIE_LINKS);
}

// Posts wrap many links in a "?id=" redirect page (greenmotors, gadgetsweb, ...) whose
// s('o','...') value is base64(rot13(base64(base64(json)))); json = {w: 10, o: base64(target)}.
// "w" is the 10-second countdown the visitor sees: it is purely client-side (the target
// is already in the page and opens immediately), so the target is read directly.
function rot13(s) {
    return String(s || '').replace(/[a-zA-Z]/g, (c) => {
        const code = c.charCodeAt(0) + 13;
        return String.fromCharCode(code <= (c <= 'Z' ? 90 : 122) ? code : code - 26);
    });
}

async function decodeRedirect(url) {
    const html = await getText(url, {});
    const v = (html.match(/s\(\s*'o'\s*,\s*'([^']+)'/) || html.match(/['"]o['"]\s*,\s*['"]([^'"]+)['"]/) || [])[1];
    if (!v) return '';
    try {
        const data = JSON.parse(b64decode(rot13(b64decode(b64decode(v)))));
        return data && data.o ? b64decode(data.o).trim() : '';
    } catch (e) { return ''; }
}

// Variant: one <h4> per episode, "<a href=redirect>E02</a> | <a>Watch</a>".
function shortEpisodeEntries(html, episode) {
    const out = [];
    const re = /<a\s[^>]*href="([^"]+)"[^>]*>\s*(?:<[^>]+>)*\s*(?:E|EP|Episode)\s*0*(\d+)\s*(?:<[^>]+>)*\s*<\/a>/gi;
    let m;
    while ((m = re.exec(html)) !== null) {
        if (Number(m[2]) === Number(episode)) out.push({ label: 'E' + pad2(episode), quality: 'Unknown', url: decodeHtml(m[1]), redirect: !/hub(cloud|drive|cdn)\./i.test(m[1]) });
    }
    return out.slice(0, 4);
}

function episodeEntries(html, episode) {
    const parts = html.split(/(?=EPiSODE\s*\d+)/i);
    const out = [];
    for (const part of parts) {
        const em = part.match(/^EPiSODE\s*0*(\d+)/i);
        if (!em || Number(em[1]) !== Number(episode)) continue;
        const re = /<h4[^>]*>([\s\S]*?)<\/h4>/gi;
        let m;
        while ((m = re.exec(part)) !== null) {
            const quality = parseQuality(stripTags(m[1]));
            if (quality === 'Unknown') continue;
            const links = m[1].match(/href="https?:\/\/(?:hubdrive|hubcdn|hubcloud)\.[a-z]+\/[^"]+"/gi) || [];
            links.forEach((h) => out.push({ label: quality + ' E' + pad2(episode), quality: quality, url: decodeHtml(h.slice(6, -1)) }));
        }
        break;
    }
    return out;
}

const HOST_LINK_RE = /href=["'](https?:\/\/(?:(?:hubcloud|hubdrive|hubcdn)\.[a-z]+\/(?:drive|video|file)\/|[a-z0-9.-]*multicloudlinks\.[a-z]+\/(?:view|watch)\/)[^"']+)["']/gi;

function isHostLink(url) {
    return /^https?:\/\/(?:(?:hubcloud|hubdrive|hubcdn)\.[a-z]+\/(?:drive|video|file)\/|[a-z0-9.-]*multicloudlinks\.[a-z]+\/(?:view|watch)\/)/i.test(url);
}

// Turns one post entry into resolvable host links: follows the "?id=" redirect page and
// expands an hblinks "archives" page into its mirrors. Never throws.
async function expandEntry(e, pageUrl) {
    try {
        let url = e.url;
        if (e.redirect) url = await decodeRedirect(url);
        if (!/^https?:\/\//i.test(url)) return [];
        if (isHostLink(url)) return [Object.assign({}, e, { url: url })];
        const page = await getText(url, { Referer: pageUrl });
        const seen = {};
        const links = [];
        let m;
        HOST_LINK_RE.lastIndex = 0;
        while ((m = HOST_LINK_RE.exec(page)) !== null) {
            const u = decodeHtml(m[1]);
            if (seen[u] || /hubdrive\./i.test(u)) continue; // HubDrive only repeats the HubCloud file
            seen[u] = true;
            links.push(u);
        }
        return links.slice(0, 6).map((u) => ({ label: e.label, quality: e.quality || 'Unknown', url: u }));
    } catch (err) {
        return [];
    }
}

// Fetches the post page from the current domain, falling back to the other known ones.
async function fetchPost(permalink, bases) {
    let path = permalink;
    const own = originOf(permalink);
    try { if (own) { const u = new URL(permalink); path = u.pathname + u.search; } } catch (e) {}
    const tries = bases.slice();
    if (own && tries.indexOf(own) < 0) tries.push(own);
    for (const b of tries.slice(0, 3)) {
        const pageUrl = absUrl(path, b);
        const html = await getText(pageUrl, { Referer: b + '/' });
        if (html && /<a\s/i.test(html)) return { pageUrl: pageUrl, html: html };
    }
    return null;
}

async function getStreams(tmdbId, mediaType, season, episode) {
    const isTv = mediaType === 'tv' || mediaType === 'series';
    if (!isTv && mediaType !== 'movie') return [];
    const started = Date.now();
    try {
        const sitesP = discoverSites().catch(() => KNOWN_SITES.slice());
        const meta = await getTmdb(tmdbId, isTv ? 'tv' : 'movie');
        if (!meta) return [];
        const bases = await sitesP;
        const base = bases[0] || KNOWN_SITES[0];
        const queries = [];
        if (meta.imdbId) queries.push(meta.imdbId);
        queries.push(isTv ? meta.title + ' season ' + season : meta.title);
        const results = await Promise.all(queries.map((q) => searchPosts(base, q).catch(() => [])));
        const post = pickPost([].concat.apply([], results), meta, isTv, season);
        if (!post) { log('no match for ' + meta.title); return []; }
        const page = await fetchPost(post.url, bases);
        if (!page) { log('post page unreachable ' + post.url); return []; }
        const pageUrl = page.pageUrl;
        const html = page.html;
        log('post ' + pageUrl);
        let entries = isTv ? episodeEntries(html, episode) : movieEntries(html, pageUrl);
        if (isTv && !entries.length) entries = shortEpisodeEntries(html, episode);

        // Resolve everything in parallel; whatever is ready by the deadline is used.
        const cands = [];
        let pending = 0;
        const tasks = entries.map(async (e) => {
            const links = (e.redirect || !isHostLink(e.url)) ? await expandEntry(e, pageUrl) : [e];
            pending += links.length;
            await Promise.all(links.map(async (l) => {
                const list = await resolveHost(l.url, pageUrl).catch(() => []);
                (list || []).forEach((r) => cands.push(Object.assign(r, {
                    label: l.label, langHint: post.title, quality: parseQuality((r.fileName || '') + ' ' + l.label)
                })));
            }));
        });
        const wait = Math.max(3000, RESOLVE_DEADLINE_MS - (Date.now() - started));
        let timedOut = false;
        let timer;
        await Promise.race([
            Promise.all(tasks.map((t) => t.catch(() => null))),
            new Promise((resolve) => { timer = setTimeout(() => { timedOut = true; resolve(); }, wait); })
        ]);
        clearTimeout(timer);
        log('entries ' + entries.length + ', host links ' + pending + (timedOut ? ' (deadline reached, using partial results)' : ''));
        let list = cands.slice();
        if (isTv) {
            const want = new RegExp('S0*' + season + '\\s*E0*' + episode + '(?!\\d)|E(?:P|pisode)?\\s*0*' + episode + '(?!\\d)', 'i');
            list = list.filter((c) => !c.fileName || want.test(c.fileName));
        }
        return await finalizeStreams(list, meta);
    } catch (e) {
        log('error ' + (e && e.message));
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
