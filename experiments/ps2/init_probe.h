#pragma once
#include <stddef.h>

/* Diagnostic only. Runs attach, callback registration, init, deinit and close
 * synchronously on one thread. Never loads or runs guest content.
 * Returns zero on success and a human-readable report in result. */
int oe_ps2_init_probe(const char *library, const char *system, const char *save,
                      char *result, size_t result_size);

/* Android-only real content boot through offscreen EGL; neutral pad, discarded
 * audio. A pass establishes hardware-frame delivery, not playable UX. */
int oe_ps2_boot_probe(const char *library,const char *system,const char *save,
                      const char *game,unsigned budget,char *result,size_t size);

#ifdef __ANDROID__
#include <stdint.h>
#include <android/native_window.h>
int oe_play_boot_probe(const char *library,const char *private_root,const char *game,
                       unsigned budget,char *result,size_t size);
int oe_play_phase(uint64_t token);
int oe_play_session(const char *library,const char *private_root,const char *game,
                    ANativeWindow *window,uint64_t token,char *result,size_t size);
int oe_ps2_play(const char *library,const char *system,const char *save,const char *game,
                ANativeWindow *window,uint64_t token,char *result,size_t size);
int oe_ps2_request_state(uint64_t token,int command);
int oe_ps2_state_status(uint64_t token);
void oe_ps2_stop(uint64_t token);
void oe_ps2_input(uint64_t token,unsigned buttons,int lx,int ly,int rx,int ry);
#endif
