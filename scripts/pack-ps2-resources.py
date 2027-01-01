#!/usr/bin/env python3
"""Package only tracked upstream resource files; never include firmware or games."""
import argparse
import pathlib
import subprocess
import zipfile

def pack(source, output):
    root = source / "bin" / "resources"
    paths = subprocess.check_output(["git", "-C", str(source), "ls-files", "-z", "--", "bin/resources/"]).decode().split("\0")
    entries = sorted(p for p in paths if p)
    if not entries or len(entries) > 2048:
        raise ValueError("Unexpected resource count")
    names = {pathlib.PurePosixPath(p).relative_to("bin/resources").as_posix() for p in entries}
    if not {"fonts/Roboto-Regular.ttf", "GameIndex.yaml"} <= names:
        raise ValueError("Missing required resources")
    output.parent.mkdir(parents=True, exist_ok=True)
    total = 0
    temp = output.with_suffix(".tmp")
    try:
        with zipfile.ZipFile(temp, "w", compression=zipfile.ZIP_DEFLATED) as z:
            for p in entries:
                file = source / p
                if file.is_symlink() or not file.is_file():
                    raise ValueError(f"Not a regular resource: {p}")
                rel = file.relative_to(root).as_posix()
                if pathlib.PurePosixPath(rel).suffix.lower() in {".bin", ".rom", ".iso", ".chd", ".elf", ".nvm", ".mec"}:
                    raise ValueError(f"Unexpected firmware/content extension: {rel}")
                total += file.stat().st_size
                if total > 64 * 1024 * 1024:
                    raise ValueError("Resource bundle too large")
                info = zipfile.ZipInfo(rel, (1980, 1, 1, 0, 0, 0))
                info.compress_type = zipfile.ZIP_DEFLATED
                info.external_attr = 0o100644 << 16
                z.writestr(info, file.read_bytes())
        temp.replace(output)
    finally:
        temp.unlink(missing_ok=True)

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("source", type=pathlib.Path)
    p.add_argument("output", type=pathlib.Path)
    a = p.parse_args()
    pack(a.source.resolve(), a.output.resolve())
