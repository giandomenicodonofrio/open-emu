#include "init_probe.h"
#include "core_loader.h"
#include <pthread.h>
#include <stdarg.h>
#include <stdatomic.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#ifdef __ANDROID__
#include <android/log.h>
#endif

#define OPTION_LIMIT 256
#define VALUE_LIMIT 256
struct option {
    const char *key;
    char value[VALUE_LIMIT];
};
struct frontend {
    const char *system;
    const char *save;
    struct option options[OPTION_LIMIT];
    unsigned count;
    atomic_uint calls;
    atomic_uint rejected;
};
static struct frontend fe;
static pthread_mutex_t gate = PTHREAD_MUTEX_INITIALIZER;

static void logger(enum retro_log_level level, const char *format, ...) {
    va_list ap;
    va_start(ap, format);
#ifdef __ANDROID__
    const int priority = level == RETRO_LOG_ERROR ? ANDROID_LOG_ERROR :
        level == RETRO_LOG_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_INFO;
    __android_log_vprint(priority, "OpenEmuPS2", format, ap);
#else
    (void)level;
    vfprintf(stderr, format, ap);
#endif
    va_end(ap);
}

/* Legacy option declarations are core-owned for its loaded lifetime. Only
 * default values are exposed in this diagnostic; no persistent settings. */
static bool options(const struct retro_variable *vars) {
    if (!vars) return false;
    fe.count = 0;
    for (unsigned i = 0; i < OPTION_LIMIT; ++i) {
        if (!vars[i].key) return true;
        if (!vars[i].value) break;
        const char *value = strchr(vars[i].value, ';');
        if (!value) break;
        ++value;
        while (*value == ' ') ++value;
        const size_t n = strcspn(value, "|");
        if (!n || n >= VALUE_LIMIT) break;
        fe.options[i].key = vars[i].key;
        memcpy(fe.options[i].value, value, n);
        fe.options[i].value[n] = 0;
        ++fe.count;
    }
    fe.count = 0;
    return false;
}

static bool environment(unsigned cmd, void *data) {
    atomic_fetch_add_explicit(&fe.calls, 1, memory_order_relaxed);
    if (data) switch (cmd) {
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
            *(const char **)data = fe.system; return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
            *(const char **)data = fe.save; return true;
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            ((struct retro_log_callback *)data)->log = logger; return true;
        case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
            *(unsigned *)data = 0; return true;
        case RETRO_ENVIRONMENT_SET_VARIABLES:
            if (options(data)) return true;
            break;
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            struct retro_variable *v = data;
            v->value = NULL;
            for (unsigned i = 0; v->key && i < fe.count; ++i) {
                if (!strcmp(v->key, fe.options[i].key)) {
                    v->value = fe.options[i].value;
                    return true;
                }
            }
            break;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
            *(bool *)data = false; return true;
        case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
            return true;
        default: break;
    }
    /* No hardware rendering, VFS, camera, rumble, or other unsupported
     * capabilities are claimed. Guest execution is prohibited at this stage. */
    atomic_fetch_add_explicit(&fe.rejected, 1, memory_order_relaxed);
    return false;
}
static void video(const void *p, unsigned w, unsigned h, size_t pitch) {
    (void)p; (void)w; (void)h; (void)pitch;
}
static void audio(int16_t l, int16_t r) { (void)l; (void)r; }
static size_t audio_batch(const int16_t *p, size_t frames) { (void)p; return frames; }
static void poll(void) {}
static int16_t input(unsigned port, unsigned device, unsigned index, unsigned id) {
    (void)port; (void)device; (void)index; (void)id; return 0;
}
static bool directory(const char *path) {
    struct stat st;
    return path && path[0] == '/' && !stat(path, &st) && S_ISDIR(st.st_mode);
}
int oe_ps2_init_probe(const char *library, const char *system, const char *save,
                      char *result, size_t size) {
    if (!result || !size) return 1;
    if (!directory(system) || !directory(save)) {
        snprintf(result, size, "System/save paths must be existing absolute directories");
        return 1;
    }
    if (pthread_mutex_trylock(&gate)) {
        snprintf(result, size, "PS2 diagnostic already running");
        return 1;
    }
    struct oe_ps2_core core = {0};
    int status = oe_ps2_open(&core, library, result, size);
    if (status) goto done;
    fe.system = system;
    fe.save = save;
    fe.count = 0;
    atomic_store(&fe.calls, 0);
    atomic_store(&fe.rejected, 0);
    core.retro_set_environment(environment);
    core.retro_set_video_refresh(video);
    core.retro_set_audio_sample(audio);
    core.retro_set_audio_sample_batch(audio_batch);
    core.retro_set_input_poll(poll);
    core.retro_set_input_state(input);
    core.retro_init();
    core.retro_deinit();
    snprintf(result, size,
             "ARMSX2 %.100s | API %u | init/deinit returned | options=%u | environment=%u | declined=%u | no guest execution",
             core.info.library_version, core.retro_api_version(), fe.count,
             atomic_load(&fe.calls), atomic_load(&fe.rejected));
    oe_ps2_close(&core);
    fe.system = NULL;
    fe.save = NULL;
    fe.count = 0;
    memset(fe.options, 0, sizeof(fe.options));
done:
    pthread_mutex_unlock(&gate);
    return status;
}
