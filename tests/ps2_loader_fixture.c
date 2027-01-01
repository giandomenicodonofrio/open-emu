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
#ifndef FIXTURE_BLOCK_EXTRACT
#define FIXTURE_BLOCK_EXTRACT true
#endif
unsigned retro_api_version(void) { return FIXTURE_API; }
void retro_get_system_info(struct retro_system_info *i) {
    memset(i, 0, sizeof(*i));
    i->library_name = FIXTURE_NAME; i->library_version = "fixture";
    i->valid_extensions = FIXTURE_EXT; i->need_fullpath = FIXTURE_FULLPATH;
    i->block_extract = FIXTURE_BLOCK_EXTRACT;
}
void retro_get_system_av_info(struct retro_system_av_info *i) { (void)i; abort(); }
#ifdef FIXTURE_LIFECYCLE
#include <assert.h>
static retro_environment_t env;
static unsigned callbacks;
static bool initialized;
static const struct retro_variable opts[] = {
    {"armsx2_test", "Test; default|other"},
    {"armsx2_bios", "BIOS; auto|example.bin"},
    {NULL, NULL}
};
void retro_set_environment(retro_environment_t cb) {
    env = cb;
    callbacks = 0;
    assert(!initialized);
    const char *dir = NULL;
    assert(env(RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY, &dir) && dir && dir[0] == '/');
    assert(env(RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY, &dir) && dir && dir[0] == '/');
    unsigned version = 99;
    assert(env(RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION, &version) && version == 0);
    assert(env(RETRO_ENVIRONMENT_SET_VARIABLES, (void *)opts));
    struct retro_log_callback logger;
    assert(env(RETRO_ENVIRONMENT_GET_LOG_INTERFACE, &logger) && logger.log);
}
void retro_set_video_refresh(retro_video_refresh_t cb) { assert(cb); callbacks |= 1; }
void retro_set_audio_sample(retro_audio_sample_t cb) { assert(cb); callbacks |= 2; }
void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb) { assert(cb); callbacks |= 4; }
void retro_set_input_poll(retro_input_poll_t cb) { assert(cb); callbacks |= 8; }
void retro_set_input_state(retro_input_state_t cb) { assert(cb); callbacks |= 16; }
void retro_init(void) {
    assert(env && callbacks == 31 && !initialized);
    struct retro_variable v = {"armsx2_test", NULL};
    assert(env(RETRO_ENVIRONMENT_GET_VARIABLE, &v) && !strcmp(v.value, "default"));
    v.key = "missing";
    assert(!env(RETRO_ENVIRONMENT_GET_VARIABLE, &v) && !v.value);
    bool changed = true;
    assert(env(RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE, &changed) && !changed);
    struct retro_hw_render_callback hw = {0};
    assert(!env(RETRO_ENVIRONMENT_SET_HW_RENDER, &hw));
    initialized = true;
}
void retro_deinit(void) { assert(initialized); initialized = false; }
#else
void retro_set_environment(retro_environment_t cb) { (void)cb; abort(); }
void retro_set_video_refresh(retro_video_refresh_t cb) { (void)cb; abort(); }
void retro_set_audio_sample(retro_audio_sample_t cb) { (void)cb; abort(); }
void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb) { (void)cb; abort(); }
void retro_set_input_poll(retro_input_poll_t cb) { (void)cb; abort(); }
void retro_set_input_state(retro_input_state_t cb) { (void)cb; abort(); }
void retro_init(void) { abort(); }
void retro_deinit(void) { abort(); }
#endif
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
