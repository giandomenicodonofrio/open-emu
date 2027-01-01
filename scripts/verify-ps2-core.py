#!/usr/bin/env python3
"""Static Android ELF gate for the isolated ARMSX2 experiment."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess

REQUIRED = {
    "retro_api_version", "retro_get_system_info", "retro_get_system_av_info",
    "retro_set_environment", "retro_set_video_refresh", "retro_set_audio_sample",
    "retro_set_audio_sample_batch", "retro_set_input_poll", "retro_set_input_state",
    "retro_init", "retro_deinit", "retro_load_game", "retro_unload_game",
    "retro_run", "retro_reset", "retro_set_controller_port_device",
    "retro_serialize_size", "retro_serialize", "retro_unserialize",
    "retro_get_memory_data", "retro_get_memory_size", "retro_get_region",
}
# Public Android platform libraries; a non-platform NEEDED entry needs a
# separate packaging/linkage decision before the core can be integrated.
PLATFORM = {
    "libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so",
    # OpenGL ES 1.x is a public NDK library since API 4; ARMSX2 links it.
    "libEGL.so", "libGLESv1_CM.so", "libGLESv2.so", "libGLESv3.so", "libvulkan.so",
    "libz.so", "libOpenSLES.so", "libaaudio.so", "libmediandk.so",
    "libjnigraphics.so", "libatomic.so", "libstdc++.so",
}

def inspect(header, segments, symbols, dynamic):
    if not re.search(r"Class:\s+ELF64\b", header) or not re.search(r"Machine:\s+AArch64\b", header):
        raise ValueError("Expected AArch64 ELF64")
    if not re.search(r"Type:\s+DYN\b", header):
        raise ValueError("Expected a shared ELF object")
    if re.search(r"^\s*INTERP\s", segments, re.M):
        raise ValueError("PIE executable is not a shared core")
    loads = [line.split() for line in segments.splitlines() if re.match(r"^\s*LOAD\s", line)]
    if not loads or any(int(row[-1], 0) < 16384 or int(row[1], 0) % 16384 != int(row[2], 0) % 16384 for row in loads):
        raise ValueError("LOAD segments must be compatible with 16 KiB pages")
    exported = set()
    for line in symbols.splitlines():
        fields = line.split()
        if len(fields) >= 8 and fields[0].endswith(":") and fields[4] in ("GLOBAL", "WEAK") and fields[5] in ("DEFAULT", "PROTECTED") and fields[6] != "UND":
            exported.add(fields[7].split("@")[0])
    missing = sorted(REQUIRED - exported)
    if missing:
        raise ValueError("Missing Libretro exports: " + ", ".join(missing))
    needed = sorted(set(re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", dynamic)))
    foreign = sorted(set(needed) - PLATFORM)
    if foreign:
        raise ValueError("Unexpected shared dependencies: " + ", ".join(foreign))
    if re.search(r"\((?:RPATH|RUNPATH|TEXTREL)\)", dynamic):
        raise ValueError("Unexpected runtime path or text relocations")
    return {"architecture": "AArch64", "elf_class": 64, "page_alignment": 16384,
            "required_exports": len(REQUIRED), "needed": needed}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--readelf", default="readelf")
    parser.add_argument("--core", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()
    args.report.unlink(missing_ok=True)
    def read(*opts):
        return subprocess.check_output([args.readelf, *opts, str(args.core)], text=True, env={"LC_ALL": "C", "PATH": __import__("os").environ.get("PATH", "")})
    try:
        report = inspect(read("-h"), read("-lW"), read("--dyn-syms", "-W"), read("-dW"))
    except (ValueError, OSError, subprocess.CalledProcessError) as exc:
        parser.exit(1, f"PS2 core verification failed: {exc}\n")
    with args.core.open("rb") as stream:
        report["sha256"] = hashlib.file_digest(stream, "sha256").hexdigest()
    report["bytes"] = args.core.stat().st_size
    report["scope"] = "static ELF checks only; runtime loading and gameplay unverified"
    args.report.write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report, indent=2))

if __name__ == "__main__":
    main()
