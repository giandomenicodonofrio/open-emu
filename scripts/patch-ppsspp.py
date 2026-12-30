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
# The GL core emulation thread produces samples while retro_run drains them.
# Protect both the pointer (which can be realloc'ed) and the sample count.
patch("libretro/libretro.cpp",
      "} output_audio_buffer = {NULL, 0, 0};",
      "} output_audio_buffer = {NULL, 0, 0};\n   static std::mutex openemu_audio_mutex;")
for function in (
    "static void init_output_audio_buffer(int32_t capacity)",
    "static void free_output_audio_buffer()",
    "static void upload_output_audio_buffer()",
):
    patch("libretro/libretro.cpp",
          function + "\n   {",
          function + "\n   {\n      std::lock_guard<std::mutex> guard(openemu_audio_mutex);")
patch("libretro/libretro.cpp",
      "void System_AudioPushSamples(const int32_t *audio, int numSamples, float volume) {",
      "void System_AudioPushSamples(const int32_t *audio, int numSamples, float volume) {\n   std::lock_guard<std::mutex> guard(openemu_audio_mutex);")
patch("libretro/libretro.cpp",
      """      output_audio_buffer.data = (int16_t*)realloc(output_audio_buffer.data, capacity * sizeof(*output_audio_buffer.data));
      output_audio_buffer.capacity = capacity;""",
      """      int16_t *next = (int16_t*)realloc(output_audio_buffer.data, capacity * sizeof(*output_audio_buffer.data));
      if (!next)
         return;
      output_audio_buffer.data = next;
      output_audio_buffer.capacity = capacity;""")
# Pace the actual CPU emulation thread using its guest clock. A rendered frame
# can cover more than one PSP vblank; pacing retro_run at 60 Hz alone is wrong.
# Keep the helper identical to the one tested by the host timing regression.
helper = pathlib.Path(__file__).resolve().parent.parent / "experiments/psp/openemu_realtime.h"
(root / "libretro/openemu_realtime.h").write_bytes(helper.read_bytes())
patch("libretro/libretro.cpp",
      "#include <mutex>",
      "#include <mutex>\n#include <chrono>\n#include <thread>\n#include \"openemu_realtime.h\"")
patch("libretro/libretro.cpp",
      """   static std::thread emuThread;
   static void EmuFrame()
   {
      ctx->SetRenderTarget();""",
      """   static std::thread emuThread;
   static oe_realtime::Pacer openemu_guest_pacer;
   static int64_t OpenEmuNowNs() {
      return std::chrono::duration_cast<std::chrono::nanoseconds>(
          std::chrono::steady_clock::now().time_since_epoch()).count();
   }
   static void EmuFrame()
   {
      const int64_t openemu_wall_start = OpenEmuNowNs();
      const uint64_t openemu_guest_start = CoreTiming::GetGlobalTimeUs();
      ctx->SetRenderTarget();""")
patch("libretro/libretro.cpp",
      """      PSP_RunLoopWhileState();
      switch (coreState) {""",
      """      PSP_RunLoopWhileState();
      const uint64_t openemu_guest_end = CoreTiming::GetGlobalTimeUs();
      const uint64_t openemu_guest_delta = openemu_guest_end >= openemu_guest_start
          ? openemu_guest_end - openemu_guest_start : 0;
      switch (coreState) {""")
patch("libretro/libretro.cpp",
      """         ctx->GetDrawContext()->Present(Draw::PresentMode::FIFO, 1);
      }
   }

   static void EmuThreadFunc()""",
      """         ctx->GetDrawContext()->Present(Draw::PresentMode::FIFO, 1);
      }

      // Let CPU/GPU work overlap, then wait on the CPU emulation thread.
      // Software rendering runs here on the frontend thread as well.
      const int64_t openemu_target = openemu_guest_pacer.target(openemu_wall_start, openemu_guest_delta);
      if (openemu_target > OpenEmuNowNs()) {
         std::this_thread::sleep_until(std::chrono::steady_clock::time_point(
             std::chrono::duration_cast<std::chrono::steady_clock::duration>(
                 std::chrono::nanoseconds(openemu_target))));
      }
      if (openemu_guest_delta > 0 && openemu_guest_delta <= 2000000) {
         uint64_t elapsed = openemu_guest_delta;
         environ_cb(oe_realtime::GUEST_TIME, &elapsed);
      }
   }

   static void EmuThreadFunc()""")
patch("libretro/libretro.cpp",
      "   useEmuThread              = ctx->GetGPUCore() == GPUCORE_GLES;",
      "   useEmuThread              = ctx->GetGPUCore() == GPUCORE_GLES;\n   Libretro::openemu_guest_pacer.reset();")
print("PPSSPP boot, synchronized audio and real-time guest clock patches applied")
