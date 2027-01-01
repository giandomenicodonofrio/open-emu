#pragma once
#include <stddef.h>
#include "libretro.h"

/* A single trusted local core; owned by the caller's emulation thread.
 * Zero-initialize before first use. System info strings live until close.
 * This loader intentionally never initializes or runs the guest. */
#define OE_PS2_EXPORTS(X) \
    X(retro_api_version) X(retro_get_system_info) X(retro_get_system_av_info) \
    X(retro_set_environment) X(retro_set_video_refresh) X(retro_set_audio_sample) \
    X(retro_set_audio_sample_batch) X(retro_set_input_poll) X(retro_set_input_state) \
    X(retro_init) X(retro_deinit) X(retro_load_game) X(retro_unload_game) \
    X(retro_run) X(retro_reset) X(retro_set_controller_port_device) \
    X(retro_serialize_size) X(retro_serialize) X(retro_unserialize) \
    X(retro_get_memory_data) X(retro_get_memory_size) X(retro_get_region)

struct oe_ps2_core {
    void *handle;
    struct retro_system_info info;
#define OE_PS2_DECLARE(name) __typeof__(&name) name;
    OE_PS2_EXPORTS(OE_PS2_DECLARE)
#undef OE_PS2_DECLARE
};

enum oe_ps2_status {
    OE_PS2_OK = 0, OE_PS2_ARGUMENT = 1, OE_PS2_ALREADY_OPEN = 2,
    OE_PS2_LIBRARY = 3, OE_PS2_SYMBOL = 4, OE_PS2_ABI = 5,
    OE_PS2_IDENTITY = 6
};
enum oe_ps2_kind { OE_PS2_ARMSX2 = 0, OE_PS2_PLAY = 1 };
/* Identity is selected explicitly; the original API remains ARMSX2-only. */
int oe_ps2_open_kind(struct oe_ps2_core *core, const char *path, enum oe_ps2_kind kind, char *error, size_t error_size);
int oe_ps2_open(struct oe_ps2_core *core, const char *path, char *error, size_t error_size);
void oe_ps2_close(struct oe_ps2_core *core);
