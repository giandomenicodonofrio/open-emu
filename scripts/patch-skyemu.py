#!/usr/bin/env python3
"""Use the pinned DS framebuffer directly inside Open Emu's private frontend."""
import pathlib
import sys
path = pathlib.Path(sys.argv[1]) / "src/libretro.c"
source = path.read_text()
old = """  static uint8_t flipped_frame[sizeof scratch.nds.framebuffer_full];
  *width = NDS_LCD_W;
  *height = NDS_LCD_H * 2; // we have two screens (bottom and top)
  for (int i = 0; i < sizeof(flipped_frame); i += 4) {
    // NOTE: assume little endian
    flipped_frame[i + 0] = scratch.nds.framebuffer_full[i + 2]; // blue
    flipped_frame[i + 1] = scratch.nds.framebuffer_full[i + 1]; // green
    flipped_frame[i + 2] = scratch.nds.framebuffer_full[i + 0]; // red
    flipped_frame[i + 3] = 0; // ignored
  }
  return flipped_frame;"""
new = """#ifdef OPENEMU_NDS_RAW_VIDEO
  // Private callback contract: RGBA bytes, not standard libretro XRGB8888.
  *width = NDS_LCD_W;
  *height = NDS_LCD_H * 2;
  return scratch.nds.framebuffer_full;
#else
""" + old + """
#endif"""
if new not in source:
    if source.count(old) != 1:
        raise SystemExit("Unexpected SkyEmu v5 DS framebuffer implementation")
    path.write_text(source.replace(old, new, 1))
print("SkyEmu private RGBA framebuffer path ready")
