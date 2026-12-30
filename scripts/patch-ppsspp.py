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
# Exact pinned Vulkan ABI for the Android frontend. Remove only the upstream
# internal graphics-context includes, keep the full licensed interface.
abi = (root / "libretro/libretro_vulkan.h").read_text()
abi = abi.replace('#include "ext/vulkan/vulkan.h"', '#include <vulkan/vulkan.h>')
abi = abi.replace('#include "libretro.h"', '#include "libretro/libretro.h"')
abi = abi.replace('#include "LibretroGraphicsContext.h"', '')
(root / "libretro/openemu_vulkan_abi.h").write_text(abi)

# Vulkan negotiation needs to initialize the native loader before installing
# PPSSPP's libretro wrappers. Don't use a failed context.
patch("libretro/LibretroVulkanContext.cpp",
      "\tinit_glslang();\n\n\tvk = new VulkanContext();",
      """\tstd::string error;
\tif (!VulkanLoad(&error))
\t\treturn false;
\tinit_glslang();

\tvk = new VulkanContext();""")
patch("libretro/LibretroVulkanContext.cpp",
      "\tvk->CreateInstance({});",
      """\tif (vk->CreateInstance({}) != VK_SUCCESS) {
\t\tdelete vk;
\t\tvk = nullptr;
\t\tfinalize_glslang();
\t\tvk_libretro_shutdown();
\t\treturn false;
\t}""")
patch("libretro/LibretroVulkanContext.cpp",
      "\tvk->CreateDevice(physical_device);",
      """\tif (physical_device < 0 || vk->CreateDevice(physical_device) != VK_SUCCESS) {
\t\tvk->DestroyInstance();
\t\tdelete vk;
\t\tvk = nullptr;
\t\tfinalize_glslang();
\t\tvk_libretro_shutdown();
\t\treturn false;
\t}""")
# Before context_reset the interface is not yet installed. Core teardown and
# failed negotiation must not dereference a null interface in queue wrappers.
for line in ("\tvulkan->lock_queue(vulkan->handle);", "\tvulkan->unlock_queue(vulkan->handle);"):
    p = root / "libretro/libretro_vulkan.cpp"
    text = p.read_text()
    text = text.replace(line, "\tif (vulkan) " + line.strip())
    p.write_text(text)
# A frame skip or failed first draw must not indefinitely block retro_run.
patch("libretro/LibretroVulkanContext.cpp",
      "void vk_libretro_wait_for_presentation();",
      "bool vk_libretro_wait_for_presentation();")
patch("libretro/LibretroVulkanContext.cpp",
      "\tvk_libretro_wait_for_presentation();\n\tLibretroHWRenderContext::SwapBuffers();",
      """\tif (vk_libretro_wait_for_presentation())
\t\tLibretroHWRenderContext::SwapBuffers();
\telse
\t\tvideo_cb(nullptr, PSP_CoreParameter().pixelWidth, PSP_CoreParameter().pixelHeight, 0);""")
patch("libretro/libretro_vulkan.cpp",
      "#include <condition_variable>",
      "#include <condition_variable>\n#include <chrono>")
patch("libretro/libretro_vulkan.cpp",
      """void vk_libretro_wait_for_presentation() {
\tstd::unique_lock<std::mutex> lock(chain.mutex);
\tif (chain.current_index < 0)
\t\tchain.condVar.wait(lock);
#if 0
\tchain.current_index = -1;
\tchain.condVar.notify_all();
#endif
}""",
      """bool vk_libretro_wait_for_presentation() {
\tstd::unique_lock<std::mutex> lock(chain.mutex);
\tif (!chain.condVar.wait_for(lock, std::chrono::milliseconds(100), []{ return chain.current_index >= 0; }))
\t\treturn false;
\tchain.current_index = -1;
\treturn true;
}""")
patch("libretro/libretro_vulkan.cpp",
      """\t\tvkDestroyImage(device, chain.images[i].handle, pAllocator);
\t\tvkDestroyImageView(device, chain.images[i].retro_image.image_view, pAllocator);""",
      """\t\tvkDestroyImageView(device, chain.images[i].retro_image.image_view, pAllocator);
\t\tvkDestroyImage(device, chain.images[i].handle, pAllocator);""")
print("PPSSPP boot, audio, guest clock and experimental Vulkan patches applied")
