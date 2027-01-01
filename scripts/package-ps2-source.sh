#!/usr/bin/env bash
# Copy the checked-out source used for the combined APK, without build outputs.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
source "$root/experiments/ps2/upstream.env"
work="$root/.openemu-ps2/$ARMSX2_REV-api$PS2_ANDROID_API-ndk$PS2_NDK_VERSION"
dest="$(realpath -m "${1:?destination required}")"
mkdir -p "$dest"
test -f "$work/result/verified.json"
python3 - "$work" "$dest" <<'PY'
import json, os, pathlib, shutil, subprocess, sys
work, dest = map(pathlib.Path, sys.argv[1:])
report = json.loads((work / "result/source-revisions.json").read_text())
for rel, revision in sorted(report["sources"].items()):
    repo = work / rel
    actual = subprocess.check_output(["git","-C",str(repo),"rev-parse","HEAD"],text=True).strip()
    if revision != actual:
        raise SystemExit(f"Source revision changed: {rel}")
    target = dest / rel
    target.mkdir(parents=True, exist_ok=True)
    # Capture actual tracked working-tree files; recurse through gitlinks.
    entries = subprocess.check_output(["git","-C",str(repo),"ls-files","--recurse-submodules","-z"]).split(b"\0")
    for item in entries:
        if not item:
            continue
        name = os.fsdecode(item)
        src, dst = repo / name, target / name
        dst.parent.mkdir(parents=True, exist_ok=True)
        if src.is_symlink():
            if dst.is_symlink():
                dst.unlink()
            dst.symlink_to(os.readlink(src))
        elif src.is_file():
            shutil.copy2(src,dst)
        else:
            raise SystemExit(f"Missing tracked source: {src}")
for name in ("source-revisions.json","verified.json","COPYING.GPLv3","ThirdPartyLicenses.html"):
    shutil.copy2(work / "result" / name,dest / name)
PY
