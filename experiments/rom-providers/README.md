# ROM provider foundation — experimental
CoolROM catalog URL: https://coolrom.com/it/roms/ps2/
Live listing and robots.txt could not be retrieved by the development tooling.
A third-party historical URL observation indicates /roms/ps2/<id>/<slug>.php;
Italian prefix support is provisional. No live DOM, page navigation or download
flow is verified. Do not treat this adapter as a working online CoolROM scraper.

Settings > Storage > ROM providers imports an explicitly supplied, authorized
HTML snapshot (UTF-8, max 2 MiB), extracts PS2 metadata, deduplicates numeric IDs,
and supports local title filtering. No JavaScript or remote content is executed,
no direct download URLs are extracted and no site restrictions are bypassed.
The catalog is in-memory only. A fixture uses fictional titles, not a live page.

Separately, the authorized download tool accepts a user-supplied direct HTTPS
ISO/CHD URL, independently trusted SHA-256 and permission confirmation. It
rejects redirects, HTML, other formats and hash mismatches, streams to a private
temporary file with a 9 GiB cap and storage reserve, and screens ISO9660/CHD v5
headers before committing. Header checks do not prove PS2 compatibility.
The most recent verified image can be exported through Android's document picker
or deleted from private storage; deleting it reveals the next most recent image. This is not
a background download service; leaving the screen may cancel acquisition.
Export may leave an incomplete destination if the document provider fails.
No archive extraction, download queue, automatic library insertion, or PS2
playback yet. Do not download files without authorization.

Host fixture: bash scripts/test-rom-providers.sh
Android build and device validation remain pending.

## Store navigation and publisher feeds

The Store tab is now in the primary navigation. It opens catalog browsing,
source configuration and verified-download management. CoolROM remains a
metadata-only HTML snapshot adapter, not a live download provider.
An authorized publisher may provide a UTF-8 tab-separated catalog. The first
line is `openemu-rom-feed-v1`; each following line has five columns:
title, literal PS2, direct HTTPS ISO/CHD URL, expected SHA-256, license or
permission description. No header row beyond the version line. Up to 500
entries and 256 KiB. Import a local TSV or explicitly configure a publisher
HTTPS URL; refreshing replaces the saved feed only after successful parsing.
No feed is bundled, and publisher permission claims are not independently
verified. The user must confirm permission before download. Titles are
searchable and select the download parameters without manually copying hashes.
Verified downloads can be selected, exported, deleted or moved into the
private PS2 library without duplicating multi-gigabyte files. The PS2 action
requires the packaged experimental core. The download is foreground activity
work only; closing may cancel it. No archive support or automatic download
from CoolROM. Android and network behavior still need validation.

## CoolROM foreground access experiment
The Store now exposes a CoolROM refresh button, fixed to the configured Italian
PS2 catalog. The site and robots policy were not retrievable in development;
no live selector or direct file endpoint has been verified. On device each
manual refresh/detail request first checks the public robots policy and refuses
unknown policies, declared crawl rates, redirects, challenges and non-HTML pages.
Only plain same-origin HTTPS ISO/CHD anchors without query or fragment are
recognized. No tokens, scripts, archives or guessed downloader endpoints.
Catalog snapshots are cached atomically after successful parsing and retained
when refresh fails. Selecting a supported direct link fills the existing
verified download form; a trusted SHA-256 and permission confirmation are still
required. No checksum or distribution rights are inferred from the page.
This is not evidence that CoolROM actually exposes downloadable files this way.

CoolROM-hosted direct file transfers also check the public robots policy before connecting. The adapter does not support alternate hosts or encoded URLs.

## Multi-system catalog (Store 0.3.0 implementation)
The Store home provides eight console tiles and the catalog screen has a
platform selector. StorePlatform maps GB, GBC, GBA, DS, NES, SNES, PSP and
PS2 to provisional CoolROM category paths. These are candidate paths, not
confirmed catalog coverage. Each foreground refresh uses the existing
robots/access gate and only parses matching-system detail anchors. Numeric
IDs are scoped to a system; each console has an independent HTML cache.
A failed refresh cannot replace a valid cache. Search is local to the selected
console. The existing authorized download flow remains PS2-only; no download
or import support for other consoles is claimed. Pagination, real fixtures,
coverage and live tests remain open. Synthetic host fixtures cover all eight
platforms, cross-system rejection and retaining cache on a failed parse.

## Homepage discovery verified on saved source (2027-01-01)
The user supplied a saved MHTML of the Italian CoolROM homepage. The Java
CoolRomDiscovery parser was compiled and run against its decoded HTML locally.
It recognized PSP and PS2 as ROM categories and GBC, GBA, DS, NES, SNES, PSP,
and PS2 as emulator categories; GB did not occur in either set. This only
establishes which links were listed on the saved homepage, not the content
or availability of each catalog. All eight Store categories remain selectable.
Refresh first discovers the actual ROM category link and stops when it is
absent or uses a new unverified URL layout. Last valid game caches remain intact.
No original homepage HTML or game links are checked into the repository.
The category parser was tested against the actual saved page; synthetic
regression tests are added to CI but the Android build remains unverified.

## ROMsGames metadata adapter
Eight category slugs observed in the supplied homepage; game-card anchors containing image alt and src, Next links and detail h1 itemprop=name observed in GBA fixtures. Store defaults to ROMsGames for Nintendo and CoolROM for PSP/PS2, allows switching, caches one latest HTML page per provider and platform, and parses metadata only. Live requests are manual, same-origin and robots-gated. No automatic artwork fetch or download endpoint integration. Other console layouts and network compatibility remain unverified.

## Universal authorized-file workflow
The same version-1 feed format now accepts GB, GBC, GBA, DS, NES, SNES, PSP and PS2 in the platform field. Direct files must have a trusted SHA-256; supported extensions follow existing core importers. Cartridge ZIPs are screened using the existing bounded staged importer (one supported ROM, matching selected console). PSP ISO/CSO/PBP and PS2 ISO/CHD require explicit console selection; headers alone do not prove an ISO belongs to PSP or PS2. Downloads are scoped by console, with the original PS2 folder preserved. Import uses existing canonical ROM namespaces and names; owned PSP files use a non-exported read-only content provider. These are source implementations pending host, Android and hardware validation. No ROMsGames or CoolROM commercial download resolver, no automated protected download flow, no disc archives or background transfers.

Safety hardening: PSP download limit matches the existing 4 GiB player limit; ZIP validation reserves disk space for staging and expansion; imports check cancellation. PSP-owned URIs resolve only canonical files within the private image directory. Removal of local PSP images is explicitly disclosed by the confirmation dialog. Cartridge names use the same Activity preference namespace as the library, including variant application IDs. Host and Android tests remain pending.

## Store 0.13 queue
Authorized direct transfers are submitted to a persistent private queue (up to 64 records). A user-started dataSync foreground service runs one job at a time, verifies hash and platform, and writes into the existing per-console download directory. The catalog can close while the service runs. The Download Manager shows progress, cancellation, retry from the beginning, and verified-file navigation; clearing history does not delete downloaded files. Interrupted jobs require explicit recovery/retry; Android force-stop or service termination can interrupt transfers. No HTTP Range resume, automatic boot restart, or automatic library import. ROMsGames file distribution remains unverified and is not enabled. Host and Android tests pending.

## Store 0.5–0.6 catalog index
Search Store indexes public metadata from successful refreshes and HTML imports into a private SQLite database. Entries are keyed by provider, platform and provider entry ID; transactions merge pages rather than replacing earlier pages. Each provider/platform scope retains at most 10,000 most recently observed entries. The old latest-page HTML cache remains intact and seeds empty index scopes on first global search. Search uses normalized title tokens, bound SQL arguments, console/provider filters and 50-row pages. Only observed metadata is searchable offline; this is not a complete or current provider catalog. Artwork references are stored but no image requests or download endpoint integration are added. Android verification pending.

## Game details
ROMsGames metadata screen reads the supplied GBA page structure: title, displayed region/language, displayed size and rating/count. Missing fields remain unknown. SQLite schema v2 adds the observed page URL (not a file download URL); existing rows are retained and become detail-refreshable after catalog refresh. Metadata refresh is explicit and uses the existing robots gate. No artwork fetch or download flow is inferred from a metadata page.

## Artwork cache
All 36 GBA catalog card images in the supplied MHTML use cache.downloadroms.io/static/<40 hex>/image.jpg or image.jpeg. Only these ROMsGames references are accepted. Detail screens offer explicit cover retrieval subject to CDN robots policy; search shows only existing cached covers. No redirects, cookies or arbitrary image hosts. JPEG limit 2 MiB, decoded bounds up to 4096 pixels per side and 12 megapixels, sampled to 512 or 160 pixels; cache capped at 128 entries or 32 MiB (best-effort LRU deletion). Failed retrieval leaves the placeholder. No bundled third-party images; distribution rights and live service compatibility must be validated. Android testing pending.

The artwork allowlist also recognizes the observed PNG image path. JPEG and PNG are validated against the declared path type and decoded bitmap MIME; existing JPEG cache keys remain unchanged. The cache uses the same 128-entry / 32 MiB limits.
