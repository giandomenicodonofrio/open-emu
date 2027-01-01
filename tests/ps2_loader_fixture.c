/* Synthetic ABI fixture, never a playable core. */
#include "libretro.h"
#include <stdlib.h>
#include <string.h>
#ifndef FIXTURE_API
#define FIXTURE_API RETRO_API_VERSION
#endif
#ifndef FIXTURE_NAME
#define FIXTURE_NAME "ARMSX2"
#endif
#ifndef FIXTURE_EXT
#define FIXTURE_EXT "elf|iso|chd"
#endif
#ifndef FIXTURE_FULLPATH
#define FIXTURE_FULLPATH true
#endif
unsigned retro_api_version(void) { return FIXTURE_API; }
void retro_get_system_info(struct retro_system_info *i) {
    memset(i, 0, sizeof(*i));
    i->library_name = FIXTURE_NAME; i->library_version = "fixture";
    i->valid_extensions = FIXTURE_EXT; i->need_fullpath = FIXTURE_FULLPATH;
    i->block_extract = true;
}
void retro_get_system_av_info(struct retro_system_av_info *i) { (void)i; abort(); }
void retro_set_environment(retro_environment_t cb) { (void)cb; abort(); }
void retro_set_video_refresh(retro_video_refresh_t cb) { (void)cb; abort(); }
void retro_set_audio_sample(retro_audio_sample_t cb) { (void)cb; abort(); }
void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb) { (void)cb; abort(); }
void retro_set_input_poll(retro_input_poll_t cb) { (void)cb; abort(); }
void retro_set_input_state(retro_input_state_t cb) { (void)cb; abort(); }
void retro_init(void) { abort(); }
void retro_deinit(void) { abort(); }
bool retro_load_game(const struct retro_game_info *g) { (void)g; abort(); }
void retro_unload_game(void) { abort(); }
#ifndef FIXTURE_MISSING_RUN
void retro_run(void) { abort(); }
#endif
void retro_reset(void) { abort(); }
void retro_set_controller_port_device(unsigned p, unsigned d) { (void)p; (void)d; abort(); }
size_t retro_serialize_size(void) { abort(); }
bool retro_serialize(void *d, size_t n) { (void)d; (void)n; abort(); }
bool retro_unserialize(const void *d, size_t n) { (void)d; (void)n; abort(); }
void *retro_get_memory_data(unsigned id) { (void)id; abort(); }
size_t retro_get_memory_size(unsigned id) { (void)id; abort(); }
unsigned retro_get_region(void) { abort(); }
