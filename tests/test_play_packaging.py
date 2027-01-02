#!/usr/bin/env python3
"""Synthetic source provenance and APK inventory regression; no Android SDK."""
import hashlib
import importlib.util
import json
from pathlib import Path
import subprocess
import tarfile
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]

def load(name):
    spec = importlib.util.spec_from_file_location(name, ROOT / "scripts" / (name + ".py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module

def git(repo, *args):
    return subprocess.check_output(["git", "-C", str(repo), *args],
                                   stderr=subprocess.DEVNULL, text=True).strip()

def init(repo):
    repo.mkdir()
    git(repo, "init")
    git(repo, "config", "user.name", "Open Emu fixture")
    git(repo, "config", "user.email", "fixture@example.invalid")
    git(repo, "config", "commit.gpgsign", "false")

def digest(data):
    return hashlib.sha256(data).hexdigest()

def rejects(fn):
    try:
        fn()
    except (ValueError, KeyError, zipfile.BadZipFile):
        return
    raise AssertionError("Expected gate refusal")

def main():
    source_gate = load("package-play-source")
    apk_gate = load("verify-play-apk")
    with tempfile.TemporaryDirectory() as work:
        root = Path(work)
        sub = root / "dep"
        init(sub)
        (sub / "LICENSE").write_text("fixture dependency")
        (sub / "dependency.c").write_text("int x;")
        header = sub / "deps/zlib-1.3.1/zconf.h"
        header.parent.mkdir(parents=True)
        header.write_bytes(b"fixture zlib header\n")
        git(sub, "add", ".")
        git(sub, "commit", "-m", "dep")
        repo = root / "source"
        init(repo)
        (repo / "License.txt").write_text("fixture")
        (repo / "source.c").write_text("int main(void){return 0;}")
        git(repo, "-c", "protocol.file.allow=always", "submodule", "add", str(sub), "deps/libchdr")
        git(repo, "add", ".")
        git(repo, "commit", "-m", "root")
        rev = git(repo, "rev-parse", "HEAD")
        result = root / "result"
        assert source_gate.package(repo, result, rev) == (6, 2)
        with tarfile.open(result / "Play-corresponding-source.tar.gz") as archive:
            assert "Play/deps/libchdr/dependency.c" in archive.getnames()
        with zipfile.ZipFile(result / "THIRD-PARTY-NOTICES.zip") as notices:
            assert "deps/libchdr/LICENSE" in notices.namelist()
        rejects(lambda: source_gate.package(repo, result, "wrong"))
        (repo / "source.c").write_text("dirty")
        rejects(lambda: source_gate.package(repo, result, rev))
        git(repo, "checkout", "--", "source.c")

        dep = repo / "deps/libchdr"
        header = dep / "deps/zlib-1.3.1/zconf.h"
        renamed = header.with_name("zconf.h.included")
        header.rename(renamed)
        rejects(lambda: source_gate.package(repo, result, rev))
        assert source_gate.package(repo, result, rev, normalize_zlib=True) == (6, 2)
        assert header.read_bytes() == b"fixture zlib header\n" and not renamed.exists()
        header.rename(renamed)
        renamed.write_bytes(b"tampered")
        rejects(lambda: source_gate.package(repo, result, rev, normalize_zlib=True))
        assert not header.exists()
        renamed.write_bytes(b"fixture zlib header\n")
        (dep / "dependency.c").write_text("unexpected edit")
        rejects(lambda: source_gate.package(repo, result, rev, normalize_zlib=True))
        git(dep, "checkout", "--", "dependency.c")
        assert source_gate.package(repo, result, rev, normalize_zlib=True) == (6, 2)

        elf = bytearray(4096)
        elf[:5] = b"\x7fELF\x02"
        elf[18:20] = (183).to_bytes(2, "little")
        lib, assets = apk_gate.LIB, apk_gate.ASSETS
        payload = {
            lib: bytes(elf),
            assets + "License.txt": (repo / "License.txt").read_bytes(),
            assets + "submodules.txt": b"fixture revisions",
            assets + "THIRD-PARTY-NOTICES.zip": (result / "THIRD-PARTY-NOTICES.zip").read_bytes(),
            assets + "UPSTREAM_COMMIT.txt": rev.encode(),
        }
        report = {
            "core": "Play!", "architecture": "AArch64", "page_alignment": 16384, "upstream": rev,
            "ndk": "25.2.9519653", "cmake": "3.31.1", "android_api": 28, "required_exports": 22,
            "sha256": digest(payload[lib]),
            "license_sha256": digest(payload[assets + "License.txt"]),
            "submodule_manifest_sha256": digest(payload[assets + "submodules.txt"]),
            "notices_sha256": digest(payload[assets + "THIRD-PARTY-NOTICES.zip"]),
            "source_archive_sha256": digest((result / "Play-corresponding-source.tar.gz").read_bytes()),
        }
        (result / "verified.json").write_text(json.dumps(report))
        apk = root / "fixture.apk"

        def write(data):
            with zipfile.ZipFile(apk, "w") as archive:
                for name, value in data.items():
                    archive.writestr(name, value)

        write(payload)
        pin = {"PLAY_REV": rev, "PLAY_NDK_VERSION": "25.2.9519653",
               "PLAY_CMAKE_VERSION": "3.31.1", "PLAY_ANDROID_API": "28"}
        apk_gate.verify(apk, result, pin)
        rejects(lambda: apk_gate.verify(apk, result, {**pin, "PLAY_REV": "wrong"}))
        rejects(lambda: apk_gate.verify(apk, result, {**pin, "PLAY_NDK_VERSION": "wrong"}))
        rejects(lambda: apk_gate.verify(apk))
        for changed in (
            {lib: payload[lib] + b"x"},
            {assets + "License.txt": b"tampered"},
            {"lib/x86_64/libplay_libretro.so": b"x"},
            {"lib/x86/libother.so": b"x"},
            {"lib/armeabi-v7a/libother.so": b"x"},
            {assets + "UPSTREAM_COMMIT.txt": b"wrong"},
        ):
            write({**payload, **changed})
            rejects(lambda: apk_gate.verify(apk, result))
        import warnings
        write(payload)
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            with zipfile.ZipFile(apk, "a") as duplicate:
                duplicate.writestr("classes.dex", b"first")
                duplicate.writestr("classes.dex", b"second")
        rejects(lambda: apk_gate.verify(apk, result, pin))
        write({"classes.dex": b"fixture"})
        apk_gate.verify(apk)
        rejects(lambda: apk_gate.verify(apk, result))
        write(payload)
        (result / "Play-corresponding-source.tar.gz").write_bytes(b"tampered")
        rejects(lambda: apk_gate.verify(apk, result))
    print("Play! package provenance fixture passed (synthetic only)")

if __name__ == "__main__":
    main()
