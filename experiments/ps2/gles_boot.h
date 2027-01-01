#pragma once
#ifdef __ANDROID__
#include <stdbool.h>
#include <stddef.h>
#include <android/native_window.h>
#include "libretro.h"

/* Single owner-thread EGL context, offscreen proof of real GS frame delivery.
 * This is not a production presentation or audio implementation. */
bool oe_ps2_gl_open(ANativeWindow *window, char *error, size_t size);
bool oe_ps2_gl_open_play(ANativeWindow *window,char *error,size_t size);
bool oe_ps2_gl_negotiate(struct retro_hw_render_callback *request);
bool oe_ps2_gl_accepted(void);
void oe_ps2_gl_reset(void);
void oe_ps2_gl_destroy(void);
void oe_ps2_gl_close(void);
void oe_ps2_gl_video(const void *data, unsigned width, unsigned height);
unsigned oe_ps2_gl_frames(void);
bool oe_ps2_gl_failed(void);
#endif
