#!/usr/bin/env python3
"""Regression tests for the static PS2 ELF verifier (synthetic readelf output)."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("verify_ps2_core", Path(__file__).with_name("verify-ps2-core.py"))
verify = importlib.util.module_from_spec(spec)
spec.loader.exec_module(verify)

HEADER = "Class: ELF64\nMachine: AArch64\nType: DYN\n"
SEGMENTS = "  LOAD 0x000000 0x000000 0x000000 0x1000 0x1000 R E 0x4000\n"
SYMBOLS = "\n".join(f"{i}: 00000001 4 FUNC GLOBAL DEFAULT 1 {name}"
                    for i, name in enumerate(sorted(verify.REQUIRED), 1))

def dynamic(*libs):
    return "\n".join(f" 0x00000001 (NEEDED) Shared library: [{lib}]" for lib in libs)

class GateTest(unittest.TestCase):
    def test_public_gles1(self):
        report = verify.inspect(HEADER, SEGMENTS, SYMBOLS,
                                dynamic("libGLESv1_CM.so", "libGLESv3.so", "libc.so"))
        self.assertIn("libGLESv1_CM.so", report["needed"])
        self.assertEqual(report["page_alignment"], 16384)

    def test_reject_unknown_dependency(self):
        with self.assertRaisesRegex(ValueError, "Unexpected shared dependencies"):
            verify.inspect(HEADER, SEGMENTS, SYMBOLS, dynamic("libunknown.so"))

    def test_reject_wrong_arch(self):
        with self.assertRaisesRegex(ValueError, "AArch64"):
            verify.inspect(HEADER.replace("AArch64", "X86-64"), SEGMENTS, SYMBOLS, "")

    def test_reject_alignment(self):
        with self.assertRaisesRegex(ValueError, "16 KiB"):
            verify.inspect(HEADER, SEGMENTS.replace("0x4000", "0x1000"), SYMBOLS, "")

    def test_reject_missing_symbols(self):
        with self.assertRaisesRegex(ValueError, "Missing Libretro exports"):
            verify.inspect(HEADER, SEGMENTS, "", "")

    def test_reject_runpath(self):
        with self.assertRaisesRegex(ValueError, "runtime path"):
            verify.inspect(HEADER, SEGMENTS, SYMBOLS, "(RUNPATH) [/tmp]")

if __name__ == "__main__":
    unittest.main()
