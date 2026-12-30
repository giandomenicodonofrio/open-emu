#!/usr/bin/env python3
"""Fail-closed signing policy for CI. No private key material in output."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import sys

KEYS = ("KEYSTORE_B64", "OPENEMU_STORE_PASSWORD", "OPENEMU_KEY_ALIAS", "OPENEMU_KEY_PASSWORD")


def fingerprint(value):
    normalized = value.strip().replace(":", "").lower()
    if not re.fullmatch(r"[a-f0-9]{64}", normalized):
        raise ValueError("Expected certificate SHA-256 must contain exactly 64 hex digits")
    return normalized


def preflight(env):
    present = [bool(env.get(key, "").strip()) for key in KEYS]
    expected = env.get("OPENEMU_CERT_SHA256", "").strip()
    required = env.get("REQUIRE_PERSISTENT_SIGNING", "").lower() == "true"
    if any(present) and not all(present):
        raise ValueError("Incomplete signing secrets; refusing temporary fallback")
    if all(present):
        if not expected:
            raise ValueError("Set OPENEMU_CERT_SHA256 before publishing persistently signed APKs")
        fingerprint(expected)
        return "persistent"
    if required or expected:
        raise ValueError("Persistent signing required or configured, but signing secrets are missing")
    return "development"


def certificate(report):
    matches = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest:\s*([^\r\n]+)$", report, re.MULTILINE)
    if len(matches) != 1:
        raise ValueError("Expected exactly one verified APK signer")
    return fingerprint(matches[0])


def verify(mode, expected, report):
    actual = certificate(report)
    if mode == "persistent":
        if not expected or actual != fingerprint(expected):
            raise ValueError("APK signer differs from pinned certificate; publication blocked")
    elif mode == "development":
        if expected:
            raise ValueError("Development signing cannot be used with a pinned certificate")
    else:
        raise ValueError("Unknown signing mode")
    return actual


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("preflight")
    v = sub.add_parser("verify")
    v.add_argument("--mode", choices=("persistent", "development"), required=True)
    v.add_argument("--report", type=Path, required=True)
    v.add_argument("--apk", type=Path, required=True)
    v.add_argument("--output", type=Path, required=True)
    v.add_argument("--revision", required=True)
    v.add_argument("--version", required=True)
    args = parser.parse_args()
    try:
        if args.command == "preflight":
            print(preflight(os.environ))
            return
        actual = verify(args.mode, os.environ.get("OPENEMU_CERT_SHA256", ""), args.report.read_text(encoding="utf-8"))
        digest = hashlib.sha256()
        with args.apk.open("rb") as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(chunk)
        info = {
            "schema": 1,
            "version": args.version,
            "revision": args.revision,
            "application_id": "io.openemu.mobile",
            "signing_mode": args.mode,
            "certificate_sha256": actual,
            "apk_sha256": digest.hexdigest(),
            "apk": args.apk.name,
            "debuggable": True,
            "update_compatibility": "requires same installed certificate and non-decreasing version code" if args.mode == "persistent" else "not guaranteed; temporary CI debug key",
        }
        args.output.write_text(json.dumps(info, indent=2) + "\n", encoding="utf-8")
        print("APK signature policy verified: " + args.mode)
    except (ValueError, OSError) as exc:
        # Never echo credential values or file contents.
        print("Signing policy: " + str(exc), file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()
