# Morrow provider request-format audit

Audited 2026-10-30 against the production provider repositories, the PC-bundled preview, and the app's request-construction code. The live anime matrix checked 156 catalog entries per enabled X1 Anime adapter (147 series and 9 films; 1,872 provider/title checks). The checkpoint's SHA-256 code hash matches the provider script at current X1 Anime commit `42346f3a850884eba0dd769aff3659d8ef6af4b1` for all 12 enabled adapters. That pins the run to adapter code; site APIs can still change independently.

The installed PC preview and the production repository are different snapshots: the PC bundle is `1.8.4-preview.1` with 26 entries / 14 enabled; production X1 Anime is `1.8.7` with 21 entries / 12 enabled. The Movies & TV repository is `1.7.0` with 40 entries / 39 enabled. Read the section for the build/repository you actually have installed; do not combine those provider lists.

## What the format means

This is the episode coordinate Morrow sends to a provider adapter. It is not a claim that the site is reachable, that a returned source plays, or that a server offers a particular language.

| Contract | What Morrow sends | Example for Re:Zero S4E3 |
| --- | --- | --- |
| `season-local` | Season 4, episode 3 | `season=4`, `episode=3` |
| `absolute` | The verified flat episode number; later seasons are skipped if no verified crosswalk exists | absolute episode 69 |
| `anilist-entry` | The AniList ID for the installment, plus its episode number | `anilist:189046`, episode 3 |

The Re:Zero crosswalk test records S4E3 as entry `189046` / entry episode 3 / absolute episode 69, and S4E4 as entry episode 4 / absolute episode 70. AnimeSalt and SaltAnime explicitly declare season-local coordinates. The AniList-entry providers use the selected installment ID. This avoids sending S4E3 as S1E3 or guessing that it is episode 3 in a flat catalog.

### Live page spot-check (2026-10-30)

I compared the adapter contracts against the user-supplied Re:Zero pages, not just their manifest declarations:

| Site | Live page structure observed | Request implication |
| --- | --- | --- |
| [AnimeSalt](https://animesalt.cx/series/re-zero-starting-life-in-another-world/) | The page reports four seasons and labels entries as `1x1`, `1x2`, etc.; season 1–4 have their own episode ranges. It also advertises English, Hindi, and Japanese, which is a site-level language claim, not proof every individual episode has each audio track. | Send the selected season and its local episode. Only use the AniZip whole-series crosswalk as a hint when validating a later-season URL whose suffix is franchise-wide. |
| [SaltAnime](https://saltanime.in/series/re-zero-starting-life-in-another-world) | The page has separate season selectors and episode links labelled `1x1`, `1x2`, etc. | Same season-local request contract as AnimeSalt; preserve source suffix and validate it against the selected season. |
| [HiAnime](https://hianime.at/watch/rezero-starting-life-in-another-world-1387?ep=24245) | The watch page lists separate Season 1, movie, Season 2, Season 2 Part 2, Season 3, and Season 4 pages. The `ep` query value is a site episode identifier, not a whole-series episode number. | Resolve the chosen installment first, then use its entry-local episode and the provider's resolved episode ID. Do not reuse the numeric AnimeSalt/SaltAnime suffix. |
| Miruro | The supplied page could not be read by the live page inspection tool in this run. The checked-in Miruro adapter and request tests still declare AniList-installment coordinates. | The code contract is documented, but this run did not independently verify Miruro's live site layout. |

#### Re:Zero live catalog consistency check (2026-10-30)

A fresh read of the user-supplied pages confirms that provider season catalogs are not interchangeable. AnimeSalt currently advertises 4 seasons and 81 episodes, with season counts S1 25, S2 25, S3 16, and S4 15, and its visible episode links use labels such as `1x1`. SaltAnime also advertises four seasons and 81 episodes and exposes separate season selectors. HiAnime lists separate entries for Season 1, the movie, Season 2, Season 2 Part 2, Season 3, and Season 4; its rendered page reports 19 episodes for the Season 4 entry. Miruro's supplied page remained inaccessible to the page reader.

The AnimeSalt and HiAnime Season 4 counts therefore differ in this live snapshot. The application must treat each provider's own selected installment and episode list as authoritative, reject an episode that the provider does not list, and avoid translating an AniList/TMDb season number directly into another site's episode ID. This check cannot determine whether the count difference is a catalog update, specials/cour grouping, or a site data error; it is a warning against assuming matching season boundaries.

This spot-check shows why “season and episode” cannot be one universal number. Adapter request contracts come from each site's catalog/player shape; availability and audio tracks remain per-title and can change without an app update.

## Checked-in desktop preview adapters

There are 26 scraper entries in `composeApp/src/desktopMain/resources/morrow-provider-preview/manifest.json`.

| Provider | ID | Effective contract | Evidence |
| --- | --- | --- | --- |
| AnimeSalt | `animesalt` | `season-local` | Manifest |
| HiAnime | `hianime-site` | `anilist-entry` | Manifest |
| Anikage | `anikage` | `anilist-entry` | Manifest |
| Miruro | `miruro` | `anilist-entry` | Manifest |
| ReAnime | `reanime` | `anilist-entry` | Manifest |
| KickAssAnime | `kickassanime` | `anilist-entry` | Manifest |
| Anidap | `anidap` | `anilist-entry` | Manifest |
| Anistream | `anistream` | `anilist-entry` | Manifest |
| AnimeX | `animex` | `anilist-entry` | Manifest |
| JustAnime | `justanime` | `anilist-entry` | Manifest |
| AniFlix | `aniflix` | `anilist-entry` | Manifest |
| ANIMEGG | `animegg` | `anilist-entry` | Manifest |
| MeguAnimes | `meguanimes` | `anilist-entry` | Manifest |
| AnimeHeaven | `animeheaven` | `absolute` | Manifest |
| Anikoto | `anikoto-site` | `absolute` | Manifest |
| Anikoto | `anikototv` | `absolute` | App ID fallback; manifest omits the field |
| SaltAnime | `saltanime` | `season-local` | Manifest |
| AnimeWorld | `animeworld` | `season-local` | Manifest |
| AnimePahe | `animepahe` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |
| AniDB | `anidb` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |
| Aniwaves | `aniwaves` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |
| Anitaku | `anitaku` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |
| Kurage | `kurage` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |
| AnimeDekho | `animedekho` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |
| Anime Nexus | `anime-nexus` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |
| LunarX | `lunarx` | unverified | Disabled legacy Anidap wrapper; later-season calls skipped |

Of 26 entries, 17 declare a verified numbering mode, eight are explicitly marked `unverified`, and Anikoto's legacy ID fallback supplies the remaining `absolute` mode. The eight Anidap-backed wrappers are disabled in the checked-in preview manifest. Their JavaScript wrappers accept `season` and `episode` arguments, but that signature alone does not prove how each site maps those values internally. Older cached manifests are also recognized by adapter ID so they cannot silently inherit season-local behavior.

### Complete format map for the bundled Anime adapters

This groups every entry in the bundled preview manifest by the format Morrow sends. The contract is supplied to the script as `getStreams(id, type, season, episode)` plus `MORROW_MEDIA_CONTEXT` fields such as `animeSeason`, `animeSeasonEpisode`, `animeEpisodeAbsolute`, `anilistId`, and `animeEpisode`. The actual site API remains adapter-specific; these are the verified coordinates at the app-to-adapter boundary.

| App-to-adapter format | Bundled adapters | Request rule | Current preview state |
| --- | --- | --- | --- |
| Season-local | AnimeSalt (`animesalt`), SaltAnime (`saltanime`), AnimeWorld (`animeworld`) | Send the selected season and episode. AnimeSalt/SaltAnime pages can encode coordinates as `SxE` or `season x episode`; do not flatten a later season to episode 1. The scripts match the selected season and its episode against the site's season catalog. | All three enabled |
| AniList installment-local | HiAnime (`hianime-site`), Anikage (`anikage`), Miruro (`miruro`), ReAnime (`reanime`), KickAssAnime (`kickassanime`), Anidap (`anidap`), Anistream (`anistream`), AnimeX (`animex`), JustAnime (`justanime`), AniFlix (`aniflix`), ANIMEGG (`animegg`), MeguAnimes (`meguanimes`) | Resolve the selected installment to its AniList ID, then send the episode number within that installment. Later-season requests require a known installment mapping; they must not receive the season-local number from a different installment. | HiAnime, Anikage, Miruro, ReAnime, KickAssAnime, Anidap, JustAnime, ANIMEGG, MeguAnimes enabled; Anistream, AnimeX, AniFlix disabled |
| Flat absolute | AnimeHeaven (`animeheaven`), Anikoto (`anikoto-site`); legacy Anikoto ID (`anikototv`) uses the same fallback | Convert the selected installment coordinate to a verified whole-series episode number. Skip later-season requests when the crosswalk is missing. | AnimeHeaven and `anikoto-site` enabled; legacy `anikototv` ID disabled |
| Unknown / unsafe to infer | AnimePahe (`animepahe`), AniDB (`anidb`), Aniwaves (`aniwaves`), Anitaku (`anitaku`), Kurage (`kurage`), AnimeDekho (`animedekho`), Anime Nexus (`anime-nexus`), LunarX (`lunarx`) | These checked-in scripts are wrappers around Anidap's shared resolver, not native integrations for the site names. No site-specific episode conversion has been established, so their later-season Anime requests are skipped. | All eight disabled and explicitly `unverified` |

There are 14 enabled Anime adapters in this preview manifest. The manifest also includes disabled adapters and compatibility IDs; its 26 entries are not 26 currently active, independently verified sites. A site may expose multiple server choices or audio variants inside one adapter, but those are not additional episode-numbering formats.

New safety behavior: if an Anime plugin omits `animeEpisodeNumbering` and its ID has no explicit compatibility contract, Morrow now treats it as `unverified` instead of silently assuming `season-local`. The app skips that plugin for later seasons until the manifest or adapter declares a tested coordinate format. For generic stream-addon results, a bare `Episode 1` label is rejected for a later season when no verified absolute crosswalk exists; an explicit `S2E1` label or a result with no episode label is handled separately.

AnimeSalt and SaltAnime have a second, conditional coordinate need: their request remains season-local, but some site episode URLs use a franchise-wide suffix. The desktop stream list, player source list, and next-episode prefetch now share the absolute AniZip crosswalk when one is already available or still being enriched. This is passed as an optional hint; it does not block local catalogs whose episode URLs start at 1, and the adapter still fails closed if an offset URL cannot be proven.

For AniList-entry adapters, the adapter context now includes `animeEpisode` on season 1 as well as later installments: season 1 uses the regular episode argument, and later seasons use the verified installment crosswalk. The positional `episode` argument remains populated too, so adapters using either interface receive the same episode coordinate.

Title-based search adapters also need a usable title when stream lookup is retried from the player or next-episode prefetch path. These paths now use the same provider-entry → metadata → caller-title fallback as the main stream search, and discard ID-shaped values instead of submitting `tmdb:…`, `anilist:…`, `mal:…`, `kitsu:…`, or IMDb IDs as titles. This is separate from episode numbering: it prevents a valid episode coordinate from being paired with a useless title query.

Crosswalk enrichment also retains AniZip episode records that have an installment key/title/air date but no TV season coordinates. The resolver can use a unique exact title/date match for those records; it still requires an explicit TV episode coordinate for its year-only fallback, so an AniList installment episode number is not guessed to be a TMDB season episode.

## Adapter identity and shared backends

The provider label and the system that actually supplies catalog/source data are not always the same. This distinction is important: two labels can be two wrappers around one backend, not two independent site results.

| Displayed provider IDs | Declared source site in wrapper | Backend actually called by the checked-in code | Episode value sent | Finding |
| --- | --- | --- | --- | --- |
| `animepahe`, `anidb`, `aniwaves`, `anitaku`, `kurage`, `animedekho`, `anime-nexus`, `lunarx` | Each wrapper names its own site | All eight call `https://anidap.lol/api/anime/...` and `https://chad.anidap.lol/rest/api/...` | `safeEpisode`, copied from the positional episode argument; no season-to-absolute or AniList-entry conversion in these wrappers | These are shared Anidap-backed wrappers, not evidence of eight independent site adapters. Their episode-numbering contract is **unknown**. They are disabled in the current preview manifest. The app now skips later-season requests for these IDs instead of assuming season-local numbering; the provider needs a verified native contract before it is re-enabled. |
| `anidap`, `anistream`, `animex` | Anidap, Anistream, AnimeX | Shared Anidap catalog/search and GraphQL catalog; each has a configured service API (`chad.anidap.lol`, `api.anistream.one`, `pp.animex.one`) | AniList installment ID plus the episode number within that installment | Separate service endpoints are configured, but the catalog identity layer is shared. Do not count these as three fully independent catalogs. |
| `animesalt`, `saltanime`, `animeworld` | AnimeSalt, SaltAnime, WatchAnimeWorld | Their own configured site roots | Season and season-local episode; AnimeSalt/SaltAnime page links can encode an absolute franchise suffix inside a season slug, which requires a verified crosswalk | Explicitly modeled as season-local at the app boundary. X1 1.8.7 labels results with the requested S/E while using the provider's mapped URL suffix for lookup. |

The eight shared-backend wrappers are confirmed by their source constants and request construction, not by live-site testing. In particular, their wrapper's `Source Site:` comment and output label do not make requests to that named site's catalog. The source-level audit therefore cannot certify those names as distinct or their language/server lists as site-native. AnimeDekho's manifest description was corrected to identify its current script as a legacy Anidap route, not a native AnimeDekho.tv integration.

### Per-site request and numbering formats for the 12 enabled Anime X1 adapters

This is a source-code contract audit of the enabled provider scripts, not a claim that every endpoint is currently reachable. The episode number below means the value sent to the provider after Morrow's AniList installment/episode mapping.

| Site/adapter | Catalog and episode request shape | Episode coordinate expected | Server/audio shape and important caveat |
| --- | --- | --- | --- |
| HiAnime (`hianime-site`) | Search the HiAnime title page, read its episode list, select the exact `data-number`, then call the server endpoint using the selected episode ID. | Episode-local to the matched AniList installment. | Enumerates site server IDs and SUB/DUB types; server variants are returned separately. |
| AnimeSalt (`animesalt`) | WordPress search (`/?s=`); exact title page; episode links have a `{slug}-{season}x{siteEpisode}` form, with selected-season episode lists fetched through the site's season AJAX route when present. | Morrow sends season-local S/E. The site's suffix can instead be an absolute franchise number within that season (for example, Naruto S5E41 is site suffix `5x220`); use the verified AniList/AniZip absolute crosswalk to select that URL. | X1 1.8.7 labels results with the requested coordinate. Live Morrow decode: Naruto S5E41 and Mushoku Tensei Cour 2 S1E23. This does not certify Abyss or every listed server/audio track. |
| Anikage (`anikage`) | Search `/api/media/anime/search?q=...`, match the selected AniList ID, then request `/episodes/{episode}/servers` and `/episodes/{episode}/sources?provider=...&type=...`. | Episode-local to the matched AniList installment. Later seasons require a selected installment ID. | API lists provider IDs and SUB/DUB types; the adapter validates source response episode IDs and media URLs. |
| Miruro (`miruro`) | Search `/api/v1/anime`; select by AniList external ID when available; request that catalog entry's episode list and then `/episodes/{sourceEpisode}/play`. Without an AniList entry, the adapter uses TMDb season/episode air-date matching to translate into Miruro's episode number. | AniList-installment-local when the selected entry is known; otherwise derived from an exact TMDb episode/air-date crosswalk, never simply assumed. | Playback response supplies server/audio choices. Current network evidence includes HTTP 403 from Miruro's API host, so a zero-result run can mean site access denial rather than an episode-number mismatch. |
| ReAnime (`reanime`) | Search `/api/v1/search`; validate the catalog row, request `/api/v1/watch/{anime_id}?ep=N`, verify `/api/v1/anime/{anime_id}/episodes?number=N`, then request `/api/flix/{AniListId}/{N}` for servers. | Episode-local to the selected AniList installment. If ReAnime leaves the row AniList ID at zero, only a unique exact-title row is safe; conflicting nonzero IDs must be rejected. Release names can use bracketed tags and `SxxEyy`, and season-bearing catalog titles can be shortened in release names; the adapter normalizes those forms and verifies the season/episode when present. | X1 1.8.7 includes the zero-ID exact-title fallback, release-title parsing, and one extraction per unique FlixCloud embed URL. Live Morrow decode: Re:Zero S1E1 and Attack on Titan S2E12. |
| AnimeHeaven (`animeheaven`) | Search `search.php?s=...`, require one exact catalog match per language, select the exact numbered episode key, then pass that key through `gate.php` to the published MP4 URL. | Flat absolute episode number; a later season is queried only with a verified crosswalk. | SUB/DUB are separate catalog entries; returned links are HEAD-checked MP4 media. |
| SaltAnime (`saltanime`) | PHP search (`/search.php?search=`); exact title page; selected-season episode links use the same `SxE` slug family as AnimeSalt, including possible absolute-in-season suffixes. | Morrow sends season-local S/E; convert to the site's suffix using the verified crosswalk when the season's first site number is above 1. | X1 1.8.7 preserves each distinct embed/audio variant and labels the requested S/E. Live Morrow decode: Mushoku Tensei Cour 2 S1E23. Naruto S5E41 had no source in the sampled live request, so numbering correctness for that sample comes from the contract test rather than playback evidence. |
| KickAssAnime (`kickassanime`) | Resolve an exact show slug, request `/api/show/{slug}/episodes?ep=N&lang=ja-JP`, then read the exact episode detail and player manifest. | Episode-local to the selected AniList installment. | Enumerates sources and language; validates episode number in both catalog and detail responses. |
| Anidap (`anidap`) | Resolve the selected AniList record through the Anidap GraphQL detail query, list episodes from its REST API, then request servers/sources with `epNum=N`. | Episode-local to the selected AniList record. | SUB and DUB server arrays are separate. Some results can overlap with Anistream/AnimeX and should be identified as shared links, not independent media. |
| Anistream (`anistream`) | Use the shared AniList catalog/search identity helper; query its configured GraphQL/REST service, then `/episodes?id=...`, `/servers?id=...&epNum=N`, and `/sources?...`. | Episode-local to the selected AniList record. | The service endpoint is Anistream's, but catalog identity/search code is shared with Anidap; source URLs may overlap. |
| AnimeX (`animex`) | Same AniList entry and episode-list contract as Anistream, using AnimeX's configured GraphQL and REST source API. | Episode-local to the selected AniList record. | Source URLs can be shared with Anidap/Anistream. Keep the adapter label for provenance, but report matching fingerprints so the same stream is not mistaken for multiple independent links. |
| JustAnime (`justanime`) | Query `core.justanime.to/api/anime/{AniListId}/episodes`, then `/watch/{AniListId}/episode/{N}` and `/servers`; validate AniList ID and episode at each response. | Episode-local to the selected AniList entry. | Requests each advertised server and rejects a response whose AniList ID or episode differs. |

The three coordinate families above are used by the enabled providers: season-local with explicit site-specific conversion, absolute with a verified crosswalk, and episode-local to a selected AniList installment. The eight Anidap-backed aliases in the disabled set still have no verified contract or conversion logic. Do not infer a correct episode from a provider name, a `getStreams(id, type, season, episode)` signature, a responding URL, or an unlabelled result.

### What the live audit can establish

The earlier baseline opt-in run checked 156 titles against 12 adapters (1,872 provider/title checks): 619 decoded samples, 1,245 no-source results, 3 episode mismatches, and 5 timeouts. That run predates the current X1 1.8.7 fixes and is retained here only for historical comparison. “No sources” is not automatically a numbering bug; a title may be absent, an API blocked, or a site temporarily unavailable.

### Post-fix live evidence (2026-10-30)

| Adapter | Requested sample | Observed result in Morrow | Limit |
| --- | --- | --- | --- |
| AnimeSalt | Naruto S5E41; Mushoku Tensei Cour 2 S1E23 | Both returned and decoded; output labels preserved the requested S/E. Naruto lookup used site suffix `5x220`; Mushoku returned the provider suffix while remaining labeled S1E23. | MyStream only; Hindi audio is not established by the provider's `und` multi-audio metadata. |
| SaltAnime | Mushoku Tensei Cour 2 S1E23; Naruto S5E41 | Mushoku returned and decoded with the requested label. Naruto returned no source in the sampled live request. | The request-coordinate contract passes, but no playback evidence exists for the Naruto result. |
| ReAnime | Re:Zero S1E1 and S4E3; Attack on Titan S2E12 | Re:Zero S1E1 and S4E3 returned through Morrow's QuickJS runtime and decoded at 1920×1080 using the local proxy and bundled libmpv. Attack on Titan S2E12 decoded in an earlier run, but a repeat lookup returned no source. | Three named samples, with intermittent source availability; not an all-title or all-server guarantee. ReAnime's sub/dub server records sometimes point to the same embed, now extracted once and represented as one underlying stream. |

#### Additional live listing check: AnimeSalt and SaltAnime (2026-10-30)

The opt-in current-host test requested these exact coordinates from the checked-in PC preview scripts. The initial run exposed a ctypes declaration bug in the test decoder: a 64-bit libmpv handle was passed to `mpv_get_property_string` as a 32-bit integer while reading audio tracks. The test harness now declares that function's pointer argument correctly. This was a verification-harness bug, not a provider or player failure.

| Site request | Returned candidates | What this confirms |
| --- | --- | --- |
| AnimeSalt — One Piece S2E1 | MegaPlay SUB and DUB | The adapter selected a season-2 episode and kept the user-facing label S2E1. Two language/server results were returned. |
| SaltAnime — One Piece S2E1 | MegaPlay SUB | Same requested episode label; SaltAnime returned one candidate in this sample. |
| AnimeSalt — Naruto S1E1 | MyStream Multi-Audio (Japanese, English, Telugu, Tamil, Hindi); Abyss Hindi-default browser player | MyStream advertises multiple tracks and the adapter returns the Hindi-default Abyss option. Abyss is external/browser playback, not verified as an in-app HLS stream. |
| AnimeSalt — Demon Slayer S1E26 | MyStream Multi-Audio (English, Japanese, Hindi); Abyss Hindi-default browser player | The listing includes a Hindi-capable multi-audio candidate and a separate browser-only Abyss candidate. This does not prove that every episode has the same tracks. |
| SaltAnime — Demon Slayer S1E26 | MyStream Multi-Audio (English, Japanese, Hindi) | The listing includes a Hindi-capable multi-audio candidate. |
| AnimeSalt — Doraemon the Movie: Nobita's Earth Symphony | MyStream Multi-Audio; HLS playlist and media segments returned successfully | Bundled libmpv decoded 1920×1080 video and selected the `hin` audio track when Hindi was requested. |
| SaltAnime — Doraemon the Movie: Nobita's Earth Symphony | MyStream Multi-Audio; HLS playlist and media segments returned successfully | Bundled libmpv decoded 1920×1080 video and selected the `hin` audio track when Hindi was requested. |

The live test class completed four tests with no failures: selected-season One Piece S2E1 on both sites, Naruto S1E1 on AnimeSalt, Demon Slayer S1E26 on both sites, and the Doraemon movie on both sites with native Hindi-track selection. The cartoon results are direct Morrow runtime/proxy/libmpv evidence for these two site/title combinations.

The live trace reports stream-level language `und` for multi-audio rows. That is deliberate: the master playlist has several audio tracks, so a single stream-wide language value would be misleading. The player must use the audio-track metadata to select Hindi. The displayed provider title can list languages advertised by that specific manifest, but must not claim that Hindi is independently selectable if the media track metadata does not expose it.

AnimeSalt and SaltAnime also returned the same media fingerprint for the Mushoku sample. Those rows are two adapter observations of one stream, not two independent sources. The current evidence confirms these named examples and parser contracts only; it does not mean every site/title will always return a source or play.

### Full live adapter matrix (2026-10-30, production X1 Anime 1.8.7)

The completed run used Morrow's provider runtime and media decoder. **The 637 decoded samples are not a count of anime in the providers' catalogs.** This was a bounded request-coverage sample: 156 selected AniList entries (147 series and 9 films) were queried through 12 enabled production X1 adapters, giving 1,872 provider/title attempts. A result is counted separately for each adapter/title pair; multiple adapters can return the same underlying media. Grouped by AniList entry and requested episode, 148 of the 156 sampled entries had at least one decoder-accepted result; 11 of the 12 adapters returned at least one such result. That is sample coverage only, not evidence that every catalog title or every returned stream is correct. The audit did not crawl any provider's full A–Z catalog.

**This 1,872-check matrix did not cover the current PC preview manifest.** The packaged desktop preview manifest is `1.8.4-preview.1` with 14 enabled adapters, while the completed run used the production X1 Anime `1.8.7` manifest with 12. The current preview has four enabled adapters not in that production matrix (AnimeWorld, ANIMEGG, Anikoto, and MeguAnimes), omits Anistream and AnimeX, and has different preview builds for some shared adapters. Running the same 156-entry fixture against the preview would mean 2,184 adapter/title attempts, but still would not measure each site's full catalog or all episodes.

“Decoded” means a returned sample was accepted by the bundled native media decoder; it does not independently inspect every frame to prove the on-screen episode. “No source” means that adapter returned no candidate for that exact title/episode request in this run. The stored no-source result does not identify whether the title was absent, the site's API was blocked, or a title/episode mapping was wrong, so those outcomes need site-specific follow-up before calling a provider broken or unavailable. A timeout is kept separate from a no-source result. The mismatch column counts episode results explicitly rejected by Morrow's requested-episode validation.

| Adapter | Coordinate sent | Checks | Decoded samples | No source | Timeout | Decode failed | Episode mismatch rejects |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| AnimeSalt | Season + local episode, mapped to exact season catalog link | 156 | 44 | 112 | 0 | 0 | 0 |
| HiAnime | AniList installment + exact site episode ID | 156 | 116 | 40 | 0 | 0 | 0 |
| Anikage | AniList installment + episode within entry | 156 | 59 | 97 | 0 | 0 | 0 |
| Miruro | AniList installment + entry episode; verified TMDb crosswalk fallback | 156 | 0 | 156 | 0 | 0 | 0 |
| ReAnime | AniList installment + entry episode | 156 | 47 | 109 | 0 | 0 | 0 |
| AnimeHeaven | Verified whole-series absolute episode | 156 | 61 | 95 | 0 | 0 | 0 |
| SaltAnime | Season + local episode, mapped to exact season catalog link | 156 | 42 | 113 | 1 | 0 | 0 |
| KickAssAnime | AniList installment + entry episode | 156 | 31 | 123 | 1 | 1 | 0 |
| Anidap | AniList installment + entry episode | 156 | 77 | 79 | 0 | 0 | 0 |
| Anistream | AniList installment + entry episode | 156 | 66 | 90 | 0 | 0 | 0 |
| AnimeX | AniList installment + entry episode | 156 | 70 | 86 | 0 | 0 | 0 |
| JustAnime | AniList installment + entry episode | 156 | 24 | 128 | 4 | 0 | 0 |
| **Total** | **147 anime series + 9 anime films per adapter** | **1,872** | **637** | **1,228** | **6** | **1** | **0** |

The matrix finished all 1,872 attempts, but that is not evidence of broad provider coverage or “1,872 streams played”: 637 attempts produced a sample accepted by the decoder; 1,228 exact requests returned no candidate; six timed out; one returned media that failed decoding. The six timeouts were four JustAnime lookups, one KickAssAnime lookup, and one SaltAnime lookup. The decode failure was KickAssAnime / My Teen Romantic Comedy SNAFU S1E13 / VidStreaming. Morrow's episode validator rejected no returned candidate for an explicit episode mismatch. That supports only the tested request/label contracts; it cannot prove the actual visual contents for all 637 decodes or explain the no-source cases.

Eight sampled AniList-entry/episode requests returned no source from any of the 12 tested adapters: Demon Slayer: Mugen Train Arc S2E7, JoJo's Bizarre Adventure: Stardust Crusaders S2E24, JoJo's Bizarre Adventure: Diamond is Unbreakable S3E39, Kakegurui S1E12, My Hero Academia Season 4 S4E25, Re:Zero Season 2 Part 2 S2E25, The Disastrous Life of Saiki K. S1E120, and Tokyo Revengers: Santen Sensou-hen S4E13. These are priority follow-up cases for testing parent-franchise aliases and provider-native search; `no_sources` alone does not prove a site lacks the title.

Miruro returned no source in all 156 checks. A direct request to its current API host in this environment returned HTTP 403, so this run measures blocked access here rather than proving that Miruro's coordinate format is wrong. HiAnime had the highest decoded sample count in this matrix. The low decode counts for AnimeSalt, SaltAnime, KickAssAnime, and JustAnime show those adapters need more site-specific availability work; changing episode numbering alone would not account for the many no-source outcomes.

The audit checkpoint is `F:\Documents\Codex\2026-09-30\x20-i\outputs\popular-anime-live-20261030-x1-1.jsonl` (run `x1-1-20261030`). It contains provider/title statuses and media fingerprints, not raw stream URLs.

### Consequence for episode correctness

For an episode to be safe to request, Morrow needs a verified provider contract and a coordinate conversion when the catalog differs from the selected season. Do not infer the correct format from a provider name, its `getStreams(id, type, season, episode)` signature, a responding URL, or an unlabelled result. Those signals do not establish which episode was returned.

The most reliable remediation is to retain one Anidap-backed adapter for the shared resolver and not present its cloned wrappers as independent site providers unless they are replaced by verified native adapters. For every adapter we retain, record the source/catalog host, accepted identity, episode coordinate (season-local, absolute, or installment-local), server/language fields, and result-label validation. This audit does **not** establish playback for every site or guarantee perfect results; it identifies which current contracts are supported by checked-in evidence and where evidence is missing.

## Runtime repository snapshot

The PC app's default repositories are `morrowx1anime` and `morrowx1movies`; migration code retires the old `morrowx2anime` repository and its duplicate entries. The current `main` manifests were read on 2026-10-30. This is a source/manifest audit, not a live playback check.

| Repository snapshot | Manifest | Entries | Enabled | Route scope |
| --- | --- | ---: | ---: | --- |
| Production `morrowx1anime` at `42346f3a850884eba0dd769aff3659d8ef6af4b1` | [manifest.json](https://raw.githubusercontent.com/notzeoxalt2/morrowx1anime/42346f3a850884eba0dd769aff3659d8ef6af4b1/manifest.json), version 1.8.7 | 21 | 12 | All 12 enabled entries support Anime. |
| Production `morrowx1movies` at `711decd51d2e486d55d2d60ceeea16f5cf09c828` | [manifest.json](https://raw.githubusercontent.com/notzeoxalt2/morrowx1movies/711decd51d2e486d55d2d60ceeea16f5cf09c828/manifest.json), version 1.7.0 | 40 | 39 | All enabled entries support Movie/TV; KissKH also supports Anime. RiveStream is disabled. |
| PC-bundled preview | [local preview manifest](composeApp/src/desktopMain/resources/morrow-provider-preview/manifest.json), version 1.8.4-preview.1 | 26 | 14 | Separate provider snapshot; it enables some adapters absent/disabled in production and disables others that production enables. |
| Retired `morrowx2anime` | [manifest.json](https://raw.githubusercontent.com/notzeoxalt2/morrowx2anime/main/manifest.json) | 4 | 4 | AnimeDekho, Anime Nexus, LunarX, SaltAnime. The first three are legacy Anidap-backed copies; SaltAnime duplicates X1's native adapter. `MorrowProviderMigration` filters all four when loading/canonicalizing the retired repository. |

The production X1 Anime manifest declares `animeEpisodeNumbering` for all 12 enabled adapters: AnimeSalt and SaltAnime are `season-local`; AnimeHeaven is `absolute`; the remaining nine are `anilist-entry`. The app also retains compatibility mappings for older AnimeSalt/SaltAnime/AnimeWorld manifests and treats any other undeclared Anime adapter as `unverified` rather than assuming season-local numbering. Explicit declarations keep older and newer app versions from silently choosing different coordinate systems.

The Movies & TV manifest's `supportedTypes` describes which app route an adapter can be called through; it does not prove support for every title or exact episode matching. Only KissKH declares Anime in that production repository. The supplied new-site candidates are not all in this runtime catalog: among the recent Movies & Shows list, 1Shows, CinemaBZ, and CinemaCity are present; RiveStream is present but disabled. The rest need to be added as actual adapters before their formats can be audited.

## Movie and TV provider request format

The Movie/TV adapters share the app-to-adapter function shape `getStreams(id, mediaType, season, episode)`. The runtime argument is named `tmdbId`; Morrow prefers the selected title's numeric TMDB parent ID when available and also supplies an available IMDb ID as an alternate. For each installed add-on route, declared `idPrefixes` select the matching namespace; a route with no prefix declaration uses the numeric TMDB value by default. This matters because TMDB-keyed adapters reject an IMDb `tt...` value before making a site request, while an IMDb-only route cannot use a TMDB number. The app sends `mediaType=movie` or `tv`. A movie has no season/episode coordinate; a TV lookup receives the exact selected season and episode. Each adapter may then resolve that identity by direct ID, title/year search, a site slug, a season page, or an API episode key. The manifest records supported routes, but not those internal lookup rules, so the internal route must be checked in that adapter's source and its returned episode metadata must be checked before accepting a result.

There is no single Movie/TV site URL format: the common contract is the Morrow-to-adapter input above. For example, the inspected CinemaBZ and RiveStream adapters require a numeric TMDB ID and verify a TV season/episode through TMDB before querying their own site API. PlayIMDb is also TMDB-keyed despite its display name: its script looks up metadata and constructs the provider request from the supplied TMDB ID. The remaining enabled adapters have their own site-specific search/player paths; their manifests do not declare those path or ID rules. A site-specific URL contract should be recorded only from that adapter's current script and checked response, not inferred from its display name or the shared function signature.

### Site-level request traces for enabled Movie/TV adapters

I ran each checked-in enabled script in an isolated JavaScript VM with all HTTP calls replaced by a recorder and synthetic metadata for one Movie and one TV episode (TMDB 550 / TMDB 1399, TV S2E3). No request reached the internet. The table records the first provider-side route(s) that the script generated under that mock; query values and IDs are redacted. This confirms request construction only. It does not establish that the route is live, that the provider has that title, or that a returned stream is the correct episode. A route marked “not reached” means the generic mock did not satisfy that adapter's prerequisites, not that the adapter has no site request.

| Enabled adapter | Movie route observed | TV route observed | What this establishes / caveat |
| --- | --- | --- | --- |
| `4khdhub` | Site search `/?s=…` | Site search `/?s=…` | TMDB metadata is fetched first; title search route observed. |
| `uhdmovies` | Domain-list config, then `/?s=…` | Domain-list config, then `/?s=…` | TMDB metadata and a mutable domain list precede search. |
| `vegamovies` | Domain-list config, then `/search.php?page=…&per_page=…&q=…` | Same | Search is title-based after domain selection. |
| `moviebox` | Not reached | Not reached | Generic VM call failed before an HTTP request; route remains unverified by this trace. |
| `vidsrc` | `/embed/{tmdbId}` | `/embed/{tmdbId}/{season}-{episode}` | Direct-ID path; TV S/E are explicit path coordinates. |
| `vidlink` | `/api/enc-vidlink?text=…` | Same | The player payload is encoded; this trace does not decode or validate its embedded coordinates. |
| `videasy` | `/seed?mediaId=…` | Same | Seed lookup observed after TMDB metadata; later server/database requests depend on the seed. |
| `showbox` | Not reached | Not reached | Generic VM call produced no captured request; route not confirmed by this trace. |
| `cineby` | Domain-list config, then `/seed?mediaId=…` | Same | Captured route is a seed lookup, not proof of a returned stream. |
| `cinemacity` | TMDB external-ID lookup, then TMDB `find/{imdbId}` | Same | Mock did not reach a CinemaCity catalog/player request. |
| `dahmermovies` | `/movies/{title} ({year})/` | `/tvs/{title}/Season {SS}/` | TV season page is season-addressed; exact episode request was not reached. |
| `dahmermovies-4k` | `/movies/{title} ({year})/` | `/tvs/{title}/Season {SS}/` | Same catalog/season-page shape as DahmerMovies. |
| `hdhub4u` | Search API `/collections/post/documents/search` with `q`, `query_by`, paging/sort fields | Same | Search API observed; returned-result episode path needs a real response to establish. |
| `moviesdrive` | `/search.php?per_page=…&q=…` | Same | Search route observed; TV episode resolution is a later page/API step. |
| `moviesmod` | Domain-list config, then `/search/{title}` | Domain-list config, then `/search/{title} {year}` | Title/year query differs for TV in the mocked path. |
| `movies4u` | Domain-list config, then `/?s=…` | Same | Search route observed. |
| `movieshunt` | `/?s=…` | Same | TMDB metadata then title search. |
| `allmovieland` | `/index.php?do=…&story=…&subaction=…` | Same | DLE-style search route observed; episode selection was not reached. |
| `kisskh` | Not reached | Not reached | Generic VM call produced no captured request; route not confirmed by this trace. |
| `playimdb` | `/api.php?tmdb=…&type=movie` | `/api.php?episode=…&season=…&tmdb=…&type=tv` | Provider API receives TMDB identity and explicit TV S/E. |
| `castle` | `/v0.1/system/getSecurityKey/{id}?channel=…&clientType=…&lang=…` | Same first route | Security-key bootstrap observed; later media request not established by this trace. |
| `cinefreak` | TMDB details lookup only | TMDB details lookup only | Mock did not satisfy the resolver far enough to capture the site route. |
| `1shows` | Not reached | Not reached | Generic VM call produced no captured request; route not confirmed by this trace. |
| `ctgmovies` | `/api/v1/movies?search=…` and `/api/v1/tv?search=…` | Same | Separate catalog search endpoints for Movie and TV were observed. |
| `desiflix` | `/stream/movie/{imdbId}.json` (TMDB ID fallback also tried) | `/stream/series/{imdbId-or-tmdbId}:{season}:{episode}.json` | TV coordinate is explicit in the manifest path; title identity tries IMDb and TMDB forms. |
| `einthusan` | `/{language}/stream/movie/{imdbId}.json` | `/{language}/stream/series/{imdbId}:{season2}:{episode2}.json` | Hindi and Tamil routes were generated; TV coordinates are zero-padded. This is route evidence, not track/playback verification. |
| `fibwatch` | `/search?keyword=…&page_id=…` | Same | Title search route observed. |
| `goated` | Domain-list config, then challenge API | Same | Generic trace stops at challenge bootstrap; no media request verified. |
| `gramcinema` | Not reached | Not reached | Generic VM call produced no captured request; route not confirmed by this trace. |
| `movieblast` | `/api/search/{title}/{id-or-key}` | Same | Search endpoint observed; the final path value was dynamic and should not be assumed to be a year. |
| `movix` | Domain-list config, then `/api/purstream/movie/{tmdbId}/stream` | Domain-list config, then `/api/purstream/tv/{tmdbId}/stream?episode=…&season=…` | Direct-ID route; TV S/E are explicit query parameters. |
| `netmirror` | `/api/embed-tmdb/{tmdbId}` | `/api/embed-tmdb/{tmdbId}?e=…&s=…&type=tv` | Direct TMDB route; TV S/E are explicit query parameters. |
| `purstream` | Domain-list config, then `/api/v1/search-bar/search/{title}` | Same | Search route observed; later episode/source route not reached. |
| `vidfast` | `/movie/{tmdbId}/` | `/tv/{tmdbId}/{season}/{episode}/` | Direct-ID route; TV S/E are explicit path coordinates. |
| `vidlove` | `/movie?id=…&sources=…&mode=…&hevc=…` | `/tv?id=…&sources=…&mode=…&hevc=…&season=…&episode=…` | TV coordinates are explicit query parameters. |
| `vidrock` | Domain-list config, then `/api/movie/{tmdbId}` | Domain-list config, then `/api/tv/{tmdbId}/{season}/{episode}` | Direct-ID route; TV S/E are explicit path coordinates. |
| `zinkmovies` | Domain-list config, then `/?s=…` | Same | Search route observed after domain selection. |
| `onlykdrama` | `/?s=…` | `/?s=…` | TMDB page lookup then site search; episode resolution not reached. |
| `cinemabz` | Not reached | Not reached | Source inspection confirms TMDB-based lookup and TV S/E validation, but the generic trace did not pass its response checks to reveal the downstream site route. |

The route traces show why one “send season and episode” rule is insufficient: direct players encode S/E in a path or query, while catalog sites search title/year and resolve an episode later. Eight adapters' downstream provider routes were not exposed by the generic mock; those require a fixture matching their expected response/settings before an exact follow-up request can be asserted. The disabled `rivestream` adapter was not traced as enabled runtime behavior.

All 39 enabled Movie/TV adapters in the production manifest are below. The shared function signature is their app-boundary format; it is not evidence that their site APIs all use the same URL or that every result matches.

| Site adapter IDs | Supported routes |
| --- | --- |
| `4khdhub`, `uhdmovies`, `vegamovies`, `moviebox`, `vidsrc`, `vidlink`, `videasy`, `showbox`, `cineby`, `cinemacity`, `dahmermovies`, `dahmermovies-4k`, `hdhub4u`, `moviesdrive`, `moviesmod`, `movies4u`, `movieshunt`, `allmovieland`, `playimdb`, `castle`, `cinefreak`, `1shows`, `ctgmovies`, `desiflix`, `einthusan`, `fibwatch`, `goated`, `gramcinema`, `movieblast`, `movix`, `netmirror`, `purstream`, `vidfast`, `vidlove`, `vidrock`, `zinkmovies`, `onlykdrama`, `cinemabz` | Movie, TV |
| `kisskh` | Movie, TV, Anime |
| `rivestream` | Movie, TV; disabled pending playback verification |

For anime series that are also cartoons, animation alone must not switch a request to the anime route: use the title's verified Anime classification and the adapter's declared route. Production X1 Anime currently declares Anime only; the PC preview has a different manifest, so its cross-route support must be read from that bundled file.

## Requested anime-site inventory

This resolves the site names from the user's latest Anime list against the production X1 manifest. “Format known” means the checked-in adapter has an explicit coordinate contract; it does not mean the site returns every title or always plays.

| Requested site | Current integration state | Episode format / source note |
| --- | --- | --- |
| ReAnime | Production X1 enabled | AniList installment ID + episode within that entry |
| Miruro | Production X1 enabled | AniList installment episode; when the entry ID is missing, use a verified episode crosswalk, otherwise return no result |
| Anikage | Production X1 enabled | AniList installment ID + entry-local episode |
| Anidap | Production X1 enabled | AniList installment ID + entry-local episode; shares catalog identity code with Anistream/AnimeX |
| AnimeX | Production X1 enabled | AniList installment ID + entry-local episode; sources may overlap Anidap/Anistream |
| Anistream | Production X1 enabled | AniList installment ID + entry-local episode; sources may overlap Anidap/AnimeX |
| KickAssAnime | Production X1 enabled | AniList installment ID + entry-local episode |
| JustAnime | Production X1 enabled | AniList installment ID + entry-local episode |
| AnimeHeaven | Production X1 enabled | Absolute episode; later-season requests require a verified crosswalk |
| AnimeSalt | Production X1 enabled | Season-local season/episode, converted to the selected catalog URL episode (which may be franchise-numbered) |
| SaltAnime | Production X1 enabled | Season-local season/episode, converted against the selected season catalog |
| HiAnime | Production X1 enabled | AniList installment ID + exact episode row, then site episode ID for server lookup |
| AnimePahe, AniWaves, Anitaku, Anime Nexus, LunarX | Disabled legacy aliases in X1 | Old wrappers used Anidap's backend; there is no verified site-native format, so later seasons are skipped |
| Anikoto | Enabled only in the desktop preview manifest (`anikoto-site`); not production X1 | Absolute episode in preview; requires verified crosswalk for later seasons |
| AniFlix | No enabled production adapter | The preview entry is disabled and not a verified native site integration |
| Enma, Ani.pm, jjba, AniClover | No adapter in current production X1 or enabled desktop preview | No request format has been established; do not infer one from a site name |

The production X1 list above is the set of independent adapters the app should use for its default Anime repository. Additional names in old manifests or site candidate lists are not additional working integrations unless their own site catalog, episode lookup, and source extraction are implemented and checked.

### Remaining user-supplied provider candidates

These names appeared in the supplied provider lists but do not have an enabled native adapter in the current production manifest and enabled desktop preview. Their lookup and episode formats are therefore **unknown**; a homepage or a remembered URL pattern is not sufficient to implement a correct integration. `AnimePahe`, `AniWaves`, `Anitaku`, `Anime Nexus`, `LunarX`, and similar legacy names are covered above as disabled Anidap-backed aliases, not as native integrations. `WatchAnimeWorld` is present only in the desktop preview as a season-local adapter. `RiveStream` is present in the Movies & TV manifest but disabled pending playback verification.

| Category | Supplied candidates without a verified enabled adapter | Current format status |
| --- | --- | --- |
| Anime / anime movies / cartoons | Enma, Ani.pm, jjba, AniClover, Kartoonsme, AG48 Anime, AnimeJoker, blakiteanime, Anime4u, AnimeDrive, ToonWorld4All, DesiDubAnime, Anime Lok, RARE TOONS INDIA, AnimeSogo | Unknown. No current native adapter contract to inspect. |
| Movies / TV | 1Flex, 1Tube, MeowTV, Cinelite, rivo, FlickyStream, primeflix, Nepu, flixgaze, netplayz, HollyMovieHD, Cinejoy, Movy, onlyflix, bingr.one, popcornmovies.ac, lookmovie2, Willow, atlantic, StreamingUnity, PRMOVIES, Desicinemas, Movies Bazar, Bollyflix, NETNINJA, moviewala, MovieRulz, HINDILINKS4U, Multi movies, KMMovies, world4u, Alooytv, TheNextplanet, yupflix, 1tamilblasters, cinephile | Unknown. No current native adapter contract to inspect. |

Before adding a candidate, inspect that site's own search/catalog response, identity mapping, season and episode selector, server/audio enumeration, and final media URL response. Record those as separate evidence. Do not copy an adapter under another provider label or infer Hindi/Dub availability from site-wide claims. For episodic results, accept a stream only when its selected series/installment and requested episode can be checked from the provider response or a verified crosswalk.

## Repository scope

`providers/manifest.json` is a separate local bundle with one `anidap-shared-resolver` adapter, declared `absolute`. It is not the Movies & TV repository. The app's default repositories are listed in the runtime snapshot above.

The large known-anime-ID list in `PluginModels.kt` only lets legacy adapters be routed through the Anime path. A name in that list is not proof that a scraper is installed or has a distinct site adapter. The user's larger candidate-site lists are not all present as independent adapters in the checked-in provider manifests.

HiAnime server choices such as ZoroAnime and HD-1 are server variants within the HiAnime integration; their labels do not define different episode-numbering contracts. Likewise, reported audio labels must come from actual track metadata; the episode-format manifest cannot substantiate Hindi/English availability.

## Reliability limits and follow-up

- A site can change its episode URL scheme without changing its homepage status. `providers/site-status.json` records homepage reachability only and was last checked on 2026-09-21; it does not validate episode matching or playback.
- Provider manifests should declare `animeEpisodeNumbering` explicitly. Missing metadata now defaults to `unverified`; later-season lookups are skipped until the format is declared. The eight shared-backend aliases are also marked `unverified` and disabled. Re-enable them only after implementing and validating an actual episode-coordinate contract.
- Keep separate tests for title/season crosswalk, serialized request coordinates, returned episode labels, and actual playback. Passing routing tests alone does not prove that a site returns or plays a stream.
- Per-provider server IDs, language tracks, and media formats are a separate contract from episode numbering and need their own adapter evidence.

## Code and test references

- `composeApp/src/commonMain/kotlin/com/nuvio/app/features/plugins/PluginModels.kt`: provider numbering modes and legacy ID fallbacks.
- `composeApp/src/commonMain/kotlin/com/nuvio/app/features/plugins/PluginAnimeCallContext.kt`: coordinates passed to adapters.
- `composeApp/src/commonMain/kotlin/com/nuvio/app/features/player/PlayerStreamsRepository.kt` and `composeApp/src/commonMain/kotlin/com/nuvio/app/features/streams/EpisodeStreamPrefetcher.kt`: player retry and prefetch request paths use the same title fallback.
- `composeApp/src/commonMain/kotlin/com/nuvio/app/features/streams/StreamsRepository.kt`: lookup ID and episode request construction.
- `composeApp/src/commonTest/kotlin/com/nuvio/app/features/anime/AnimeSeasonMappingCandidatesTest.kt`: Re:Zero, Tokyo Revengers, One Piece, and season crosswalk contracts.
- `composeApp/src/commonTest/kotlin/com/nuvio/app/features/plugins/PluginEpisodeArgumentTest.kt`: mode overrides and the unknown-format guard for the eight legacy shared-backend IDs.

### Verification performed in the current workspace (2026-10-30)

The targeted desktop test runs passed for `StreamAudioGroupingTest`, `PluginProviderGroupsTest`, `StreamSourceCacheScopeTest`, `ProviderEpisodeAcceptanceMatrixTest`, `PluginScraperTypeSupportTest`, `PluginEpisodeArgumentTest`, `MorrowProviderContractTest`, `AnimeSeasonMappingCandidatesTest`, `RequestedEpisodeMatchTest`, `SkipIntervalLookupTest`, `AnimeSkipEpisodeSelectionTest`, and `AnimeEpisodeClassificationTest`. The current run also passed the expanded `AnimeSeasonMappingCandidatesTest`, `RequestedEpisodeMatchTest`, and `ProviderEpisodeAcceptanceMatrixTest` after the missing-TV-coordinate AniZip fix. These verify app-side request coordinates, season crosswalk and skip lookup selection, provider contracts, and duplicate classification. They do not verify that every remote site is reachable or that every returned media item plays the requested episode.

The latest desktop run passed `PluginScraperTypeSupportTest`, `PluginEpisodeArgumentTest`, `AnimeSeasonMappingCandidatesTest`, `ProviderEpisodeAcceptanceMatrixTest`, and `RequestedEpisodeMatchTest`, including the new title-fallback check for player retries and prefetch. Desktop main and test Kotlin compilation both succeeded.

Stream attribution now distinguishes exact matching direct-media URLs from matching torrent info hashes. A matching torrent hash is labeled as the same torrent and explicitly does not claim that the selected file/episode is identical; provider names alone are not counted as independent sources. See `StreamAudioGrouping.kt`, `StreamModels.kt`, and `StreamCard.kt`; regression coverage is in `StreamAudioGroupingTest.kt`.

### PC preview native lookup format inventory (2026-10-30)

This inventory covers the 14 enabled adapters in the bundled PC preview manifest `1.8.4-preview.1`. “Request format” below means the site's own lookup steps implemented by the adapter; “numbering” is the coordinate Morrow must translate into before those requests. Public pages were spot-checked for AnimeSalt, SaltAnime, HiAnime, Miruro, AnimeWorld, Anikage, ReAnime, Anidap, JustAnime, ANIMEGG, Anistream, MeguAnimes, and Anikoto. A homepage or responding API does not establish every title, episode, language, or playback path.

| Provider | Native lookup / episode shape in the adapter | Episode coordinate sent by Morrow | Source/server shape and caution |
| --- | --- | --- | --- |
| AnimeSalt | WordPress search `/?s=title` → exact `/series/{slug}` or movie page → season selector → episode slug `{series}-{season}x{episode}`. Public Re:Zero page shows 4 seasons and `1x1`-style entries. | Season-local S/E. If a site's episode suffix is franchise-wide, require the AniZip crosswalk and verify the selected season's first/last numbers before using it. | Player wrapper can list several language servers; MyStream may expose multiple HLS audio tracks, and Abyss may be a separate browser player. A page-level language list does not prove a specific episode has that track. |
| HiAnime | Search page → matched installment → `/api/theme/episode/list/{siteId}` (`data-number`, opaque `data-id`) → `/api/theme/episode/servers?episodeId={id}`. Public Re:Zero page has distinct Season 1, movie, Season 2 parts, Season 3, and Season 4 entries. | AniList installment ID + episode number within that entry; use the site's opaque episode ID only after matching the number. | Server roster declares SUB/DUB; ZokoAnime and HD-1 are server choices, not separate catalogs. Never treat the `ep` query value as a franchise episode number. |
| Anikage | `/api/media/anime/search?q=title` → exact matched anime slug → `/episodes/{episode}/servers` → `/episodes/{episode}/sources?provider=…&lang=…`. | AniList installment + entry-local episode. | Server IDs and language come from the API response. Similar source URLs across adapters must be deduplicated as shared media. |
| Miruro | `/api/v1/anime?q=title` → choose the AniList-linked record → `/episodes?kind=regular` → `/episodes/{sourceEpisode}/play`. | AniList installment + entry-local episode; fallback only through exact TMDB season/episode identity or air-date mapping. | Playback options are returned by the API. This environment received HTTP 403 from the API host during the older production matrix; that is an access failure, not evidence that the episode number was wrong. |
| ReAnime | `/api/v1/search?q=title` → validate the catalog record → `/api/v1/watch/{animeId}?ep=N` and episode list → `/api/flix/{AniListId}/{N}`. | AniList installment + entry-local episode. | Release names and server embeds are separate fields. Verify title/episode metadata before accepting a source; SUB/DUB entries can resolve to the same underlying embed. |
| AnimeHeaven | `search.php?s=title` → exact catalog item (SUB and DUB can be distinct entries) → exact numbered episode key → `gate.php` cookie selects the published MP4. | Verified whole-series absolute episode; later-season requests require a crosswalk. | Confirm the selected episode key and language-specific catalog before using the MP4. |
| SaltAnime | `/search.php?search=title` → exact series/movie page → select the requested season → episode slug `{series}-{season}x{episode}`. Public Re:Zero page exposes 4 seasons and `1x1` entries. | Season-local S/E; use a verified absolute hint only to resolve a proven franchise-numbered URL suffix. | Player wrapper can expose multiple language/server choices. Hindi is selected only when the individual stream's audio metadata supports it. |
| KickAssAnime | POST `/api/fsearch` → exact show slug → `/api/show/{slug}/episodes?ep=N&lang=ja-JP` → exact episode detail → server player manifest. | AniList installment + entry-local episode. | Confirm returned `episode_number` at both catalog and detail stages. HLS may contain multiple audio tracks; do not label it English or Hindi without track metadata. |
| Anidap | Catalog search or GraphQL detail by AniList ID → `/episodes?id={providerId}` → `/servers?id=…&epNum=N` → `/sources?id=…&epNum=N&providerId=…&type=sub|dub`. | AniList record + episode within that record. | SUB/DUB arrays are distinct server metadata, but source URLs may overlap with Anistream, AnimeX, or aggregator routes. |
| JustAnime | `/search/suggestions?query=title` → exact AniList catalog entry → `/anime/{id}/episodes` → `/watch/{id}/episode/{N}/servers` → per-server playback response. | AniList installment + entry-local episode. | Recheck the AniList ID and episode number at each response; a server name alone is not proof of unique media. |
| AnimeWorld | WordPress search → exact series page → season-select AJAX (`action_select_season`, `post`, `season`) → episode slug `{series}-{season}x{episode}`. The public catalog shows explicit season and episode ranges. | Season-local S/E. | Player wrappers can expose FirePlayer/Multi-Audio HLS and other hosts. Resolve only the selected season/episode and preserve each genuine source. |
| ANIMEGG | `/search/?q=title` → exact catalog card → exact numbered episode page → explicit `data-version=subbed|dubbed` server list → MP4 sources. | AniList installment + episode within that entry. | Movie requests are disabled in this adapter. Return only the site's listed subbed/dubbed version; don't infer other languages. |
| Anikoto | `/filter?keyword=title` → exact format/title card → `/ajax/episode/list/{id}?style=list` → exact `data-num`/`data-ids` → `/ajax/server/list` → `/ajax/server?get=token`. | Verified absolute episode for flat catalogs; later-season request is rejected if the crosswalk is unavailable. | The adapter then resolves each server embed and validates media. Site names and shared player/CDN hosts do not by themselves mean the streams are independent. |
| MeguAnimes | AniList identity → `/api/langinfo?al={id}` → request published language/episode routes such as `/api/animesalt`, `/api/miruro`, `/api/zoko`, `/api/kiwi`, `/api/stream`, or `/api/aa`. | AniList installment + entry-local episode. | This is an aggregator over a published third-party route roster, not one independent host per returned server. Deduplicate identical media URLs and derive language from the selected route/actual HLS tracks. |

#### What is directly confirmed versus inferred from adapter code

For Re:Zero, the current public AnimeSalt/SaltAnime pages list 4 seasons and 81 episodes, with local episode labels such as `1x1`; the counts shown are S1 25, S2 25, S3 16, and S4 15. HiAnime lists separate entries for its movie and each season/part, and uses its own episode ID (`ep=24245` on the supplied page). That is direct page evidence for three different episode schemes, not one universal format. Miruro's user-supplied info route could not be fetched by the page reader in this run; its API request shape above is from the checked-in adapter and must be confirmed from a successful live response before claiming that Miruro works here.

For the other rows, the API paths and response fields are taken from the checked-in PC adapter source. The separate live PC-preview matrix is still running; its per-title rows are evidence of requests returned by Morrow, not a crawl of each site's complete catalog. Keep those two evidence types separate when interpreting a zero-result count.
