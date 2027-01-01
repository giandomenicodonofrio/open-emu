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
