#!/usr/bin/env python3
"""Idempotent fixes to pinned PPSSPP v1.19.3's libretro software frontend."""
import pathlib
import sys

root = pathlib.Path(sys.argv[1])

def patch(relative, old, new):
    path = root / relative
    text = path.read_text()
    if new in text:
        return
    if text.count(old) != 1:
        raise SystemExit("Unexpected upstream source: " + relative)
    path.write_text(text.replace(old, new, 1))

# retro_run calls SwapBuffers while asynchronous boot is still in progress.
# gpuDebug can be null, or GetOutputFramebuffer can fail. Don't touch an
# uninitialized debug buffer; submit a duplicate/empty video frame instead.
patch("libretro/LibretroGraphicsContext.h",
      "\t\tgpuDebug->GetOutputFramebuffer(buf);",
      """\t\tif (!gpuDebug || !gpuDebug->GetOutputFramebuffer(buf) || !buf.GetData()) {
\t\t\tvideo_cb(nullptr, w, h, 0);
\t\t\treturn;
\t\t}""")

# Do not poll emulated controller state before the boot has initialized it.
patch("libretro/libretro.cpp",
      """         // Not done yet. Do maintenance stuff and bail.
         retro_input();
         ctx->SwapBuffers();
         return;""",
      """         // Boot has not initialized the GPU and controller yet.
         // Let the frontend duplicate its last frame until boot completes.
         LibretroGraphicsContext::video_cb(nullptr, NATIVEWIDTH, NATIVEHEIGHT, 0);
         return;""")

# Upstream converts only the first 1024 frames repeatedly and then copies
# origSamples from a fixed stack buffer. Convert into the sized output buffer
# instead, advancing through the input; avoid stack overread for larger batches.
patch("libretro/libretro.cpp",
      """   // Convert to 16-bit audio for further processing.
   int16_t buffer[1024 * 2];
   int origSamples = numSamples * 2;

   while (numSamples > 0) {
      int blockSize = std::min(1024, numSamples);
      for (int i = 0; i < blockSize; i++) {
         buffer[i * 2] = Clamp16(audio[i * 2]);
         buffer[i * 2 + 1] = Clamp16(audio[i * 2 + 1]);
      }

      numSamples -= blockSize;
   }

   if (output_audio_buffer.capacity - output_audio_buffer.size < origSamples)
      ensure_output_audio_buffer_capacity((output_audio_buffer.capacity + origSamples) * 1.5);
   memcpy(output_audio_buffer.data + output_audio_buffer.size, buffer, origSamples * sizeof(*output_audio_buffer.data));
   output_audio_buffer.size += origSamples;""",
      """   if (!audio || numSamples <= 0 || numSamples > 65536)
      return;
   int origSamples = numSamples * 2;
   if (output_audio_buffer.capacity - output_audio_buffer.size < origSamples)
      ensure_output_audio_buffer_capacity(output_audio_buffer.size + origSamples);
   if (!output_audio_buffer.data || output_audio_buffer.capacity - output_audio_buffer.size < origSamples)
      return;
   for (int i = 0; i < origSamples; ++i)
      output_audio_buffer.data[output_audio_buffer.size + i] = Clamp16(audio[i]);
   output_audio_buffer.size += origSamples;""")
print("PPSSPP software boot and audio patches applied")
