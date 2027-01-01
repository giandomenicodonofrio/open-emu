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
