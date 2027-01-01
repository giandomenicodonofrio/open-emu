#!/usr/bin/env python3
"""Archive the exact tracked Play! checkout, and inventory redistribution notices.

This is source provenance and notice collection, NOT a legal audit of linked code.
"""
import argparse
import hashlib
import pathlib
import subprocess
import tarfile
import zipfile

def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()

def tracked_files(source):
    raw = subprocess.check_output(["git", "-C", str(source), "ls-files", "--recurse-submodules", "-z"])
    names = sorted(set(raw.decode("utf-8").split("\0")) - {""})
    if not names or "License.txt" not in names:
        raise ValueError("Missing tracked upstream source or license")
    for name in names:
        p = pathlib.PurePosixPath(name)
        if p.is_absolute() or ".." in p.parts or "\\" in name:
            raise ValueError("Unsafe tracked path")
        f = source / name
        if not (f.is_file() or f.is_symlink()):
            raise ValueError(f"Missing tracked file: {name}")
    return names

def package(source, output, revision):
    source, output = source.resolve(), output.resolve()
    actual = subprocess.check_output(["git", "-C", str(source), "rev-parse", "HEAD"], text=True).strip()
    if revision != actual:
        raise ValueError("Play! source revision mismatch")
    if subprocess.check_output(["git", "-C", str(source), "status", "--porcelain", "--untracked-files=all"]):
        raise ValueError("Play! checkout changed during build")
    names = tracked_files(source)
    if output == source or source in output.parents:
        raise ValueError("Output must be outside source checkout")
    output.mkdir(parents=True, exist_ok=True)
    archive = output / "Play-corresponding-source.tar.gz"
    notices = output / "THIRD-PARTY-NOTICES.zip"
    with tarfile.open(archive, "w:gz", dereference=False) as tar:
        for name in names:
            tar.add(source / name, arcname="Play/" + name, recursive=False)
    selected = []
    with zipfile.ZipFile(notices, "w", compression=zipfile.ZIP_DEFLATED) as z:
        for name in names:
            f = source / name
            lower = f.name.lower()
            if lower.startswith(("license", "licence", "copying", "copyright", "notice", "authors", "legal", "thirdparty", "third-party")):
                if not f.is_file() or f.is_symlink() or f.stat().st_size > 2 * 1024 * 1024:
                    raise ValueError(f"Unsupported notice file: {name}")
                z.write(f, name)
                selected.append(f"{digest(f)}  {name}")
        z.writestr("OPENEMU-NOTICE-INVENTORY.txt",
                   "Tracked notice files from pinned Play! source; not a linked-dependency license audit.\n"
                   + "\n".join(selected) + "\n")
    if not selected:
        raise ValueError("No upstream notice files collected")
    return len(names), len(selected)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=pathlib.Path, required=True)
    parser.add_argument("--output", type=pathlib.Path, required=True)
    parser.add_argument("--revision", required=True)
    args = parser.parse_args()
    count, notices = package(args.source, args.output, args.revision)
    print(f"Packaged {count} tracked paths and {notices} notice files")
