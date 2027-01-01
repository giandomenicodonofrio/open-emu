#!/usr/bin/env python3
"""Verify the exact Play! binary and provenance assets in an experimental APK."""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

LIB = "lib/arm64-v8a/libplay_libretro.so"
ASSETS = "assets/ps2/play/"

def verify(apk_path, result=None, pin=None):
    with zipfile.ZipFile(apk_path) as apk:
        names = apk.namelist()
        if len(names) != len(set(names)):
            raise ValueError("Duplicate APK entry")
        if any(n.startswith("lib/") and not n.endswith("/") and
               not n.startswith("lib/arm64-v8a/") for n in names):
            raise ValueError("Unexpected non-ARM64 APK native library")
        play_libs = [n for n in names if n.startswith("lib/") and n.endswith("/libplay_libretro.so")]
        play_assets = [n for n in names if n.startswith(ASSETS) and not n.endswith("/")]
        if result is None:
            if play_libs or play_assets:
                raise ValueError("Unexpected Play! files in standard APK")
            return
        if play_libs != [LIB]:
            raise ValueError("Expected exactly one ARM64 Play! library")
        expected = {"License.txt": "license_sha256",
                    "submodules.txt": "submodule_manifest_sha256",
                    "THIRD-PARTY-NOTICES.zip": "notices_sha256"}
        if sorted(play_assets) != sorted(ASSETS + n for n in (*expected, "UPSTREAM_COMMIT.txt")):
            raise ValueError("Unexpected Play! asset inventory")
        report = json.loads((result / "verified.json").read_text())
        if report["core"] != "Play!" or report["architecture"] != "AArch64" or report["page_alignment"] != 16384:
            raise ValueError("Invalid Play! build report")
        if pin is not None:
            expected_pin = {
                "upstream": pin["PLAY_REV"],
                "ndk": pin["PLAY_NDK_VERSION"],
                "cmake": pin["PLAY_CMAKE_VERSION"],
                "android_api": int(pin["PLAY_ANDROID_API"]),
                "required_exports": 22,
            }
            if any(report.get(k) != val for k, val in expected_pin.items()):
                raise ValueError("Play! build report does not match pinned toolchain/revision")
        with apk.open(LIB) as stream:
            header = stream.read(20)
            if header[:5] != b"\x7fELF\x02" or int.from_bytes(header[18:20], "little") != 183:
                raise ValueError("Expected ARM64 ELF64")
        for name, key in [(LIB, "sha256"), *[(ASSETS+n, k) for n, k in expected.items()]]:
            with apk.open(name) as stream:
                actual = hashlib.file_digest(stream, "sha256").hexdigest()
            if actual != report[key]:
                raise ValueError("APK content differs from verified build: " + name)
        if apk.read(ASSETS + "UPSTREAM_COMMIT.txt").decode("ascii").strip() != report["upstream"]:
            raise ValueError("APK Play! revision mismatch")
        with (result / "Play-corresponding-source.tar.gz").open("rb") as source:
            if hashlib.file_digest(source, "sha256").hexdigest() != report["source_archive_sha256"]:
                raise ValueError("Play! source archive mismatch")
    print("Play! APK binary and provenance verified (runtime not tested)")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--absent", action="store_true")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    pin = dict(line.split("=", 1) for line in (root / "experiments/ps2/play-upstream.env").read_text().splitlines() if "=" in line and not line.startswith("#"))
    result = root / ".openemu-play" / (pin["PLAY_REV"]+"-api"+pin["PLAY_ANDROID_API"]+"-ndk"+pin["PLAY_NDK_VERSION"]) / "result"
    verify(args.apk, None if args.absent else result, pin)
