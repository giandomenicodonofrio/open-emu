#pragma once
#include <stddef.h>
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif
/* Single session; call all functions on the same emulation thread. The core
 * library must be a locally built, trusted PPSSPP libretro binary. */
void oe_psp_set_trace(const char *path);
void oe_psp_configure(int mode,int frame_skip);
void oe_psp_configure_scale(int scale);
int oe_psp_actual_scale(void);
int oe_psp_actual_mode(void);
uint64_t oe_psp_period(void);
uint64_t oe_psp_guest_time_us(void);
int oe_psp_attach(const char *library, const char *system_dir, const char *save_dir);
int oe_psp_open(const char *game_path);
int oe_psp_frame(uint16_t buttons, int16_t analog_x, int16_t analog_y);
int oe_psp_direct_frame(void);
#ifdef __ANDROID__
/* Transfers ownership of one acquired ANativeWindow reference to the bridge. */
void oe_psp_set_window(void *window);
void oe_psp_set_initial_window(void *window);
#endif
const uint32_t *oe_psp_pixels(void);
const int16_t *oe_psp_audio(void);
size_t oe_psp_audio_samples(void);
uint64_t oe_psp_video_frames(void);
void oe_psp_close(void);
#ifdef __cplusplus
}
#endif
