import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("verify_ps2_core", Path(__file__).resolve().parents[1] / "scripts" / "verify-ps2-core.py")
v = importlib.util.module_from_spec(spec)
spec.loader.exec_module(v)

HEADER = "Class: ELF64\nType: DYN (Shared object file)\nMachine: AArch64\n"
SEGMENTS = "  LOAD 0x004000 0x008000 0x008000 0x1000 0x1000 R E 0x4000\n"
SYMBOLS = "\n".join(f"{i}: 0000000000000010 4 FUNC GLOBAL DEFAULT 1 {name}" for i, name in enumerate(sorted(v.REQUIRED), 1))
DYNAMIC = " 0x1 (NEEDED) Shared library: [libc.so]\n"

class Verify(unittest.TestCase):
    def test_valid(self):
        self.assertEqual(v.inspect(HEADER, SEGMENTS, SYMBOLS, DYNAMIC)["needed"], ["libc.so"])
    def test_wrong_cpu(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER.replace("AArch64", "X86-64"), SEGMENTS, SYMBOLS, DYNAMIC)
    def test_pie(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER, SEGMENTS+"  INTERP 0x0\n", SYMBOLS, DYNAMIC)
    def test_page_alignment(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER, SEGMENTS.replace("0x4000", "0x1000"), SYMBOLS, DYNAMIC)
    def test_page_congruence(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER, SEGMENTS.replace("0x008000", "0x009000"), SYMBOLS, DYNAMIC)
    def test_missing_export(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER, SEGMENTS, SYMBOLS.replace("retro_run", "other"), DYNAMIC)
    def test_undefined_export(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER, SEGMENTS, SYMBOLS.replace("DEFAULT 1 retro_run", "DEFAULT UND retro_run"), DYNAMIC)
    def test_foreign_dependency(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER, SEGMENTS, SYMBOLS, DYNAMIC.replace("libc.so", "libc.so.6"))
    def test_runpath(self):
        with self.assertRaises(ValueError):
            v.inspect(HEADER, SEGMENTS, SYMBOLS, DYNAMIC+" (RUNPATH) [/tmp]\n")

if __name__ == "__main__":
    unittest.main()
