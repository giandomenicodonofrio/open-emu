#include "core_loader.h"
#include <dlfcn.h>
#include <stdio.h>
#include <string.h>

static int fail(int status, char *error, size_t size, const char *detail) {
    if (error && size) snprintf(error, size, "%s", detail ? detail : "Unknown loader error");
    return status;
}

static int has_extension(const char *list, const char *extension) {
    const size_t n = strlen(extension);
    while (*list) {
        const char *end = strchr(list, '|');
        size_t length = end ? (size_t)(end - list) : strlen(list);
        if (length == n && !memcmp(list, extension, n)) return 1;
        if (!end) break;
        list = end + 1;
    }
    return 0;
}

void oe_ps2_close(struct oe_ps2_core *core) {
    if (!core) return;
    if (core->handle) dlclose(core->handle);
    memset(core, 0, sizeof(*core));
}

int oe_ps2_open(struct oe_ps2_core *core, const char *path, char *error, size_t size) {
    return oe_ps2_open_kind(core, path, OE_PS2_ARMSX2, error, size);
}

int oe_ps2_open_kind(struct oe_ps2_core *core, const char *path, enum oe_ps2_kind kind, char *error, size_t size) {
    if (error && size) error[0] = 0;
    if (!core || !path || path[0] != '/' || path[1] == 0)
        return fail(OE_PS2_ARGUMENT, error, size, "Expected an absolute trusted library path");
    if (kind != OE_PS2_ARMSX2 && kind != OE_PS2_PLAY)
        return fail(OE_PS2_ARGUMENT, error, size, "Unsupported PS2 core selection");
    if (core->handle)
        return fail(OE_PS2_ALREADY_OPEN, error, size, "Core already attached");
    struct oe_ps2_core candidate = {0};
    candidate.handle = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    if (!candidate.handle)
        return fail(OE_PS2_LIBRARY, error, size, dlerror());
    int status = OE_PS2_OK;
#define OE_PS2_BIND(name) \
    do { \
        dlerror(); \
        candidate.name = (__typeof__(candidate.name))dlsym(candidate.handle, #name); \
        if (dlerror() || !candidate.name) { \
            status = fail(OE_PS2_SYMBOL, error, size, "Missing Libretro export: " #name); \
            goto rejected; \
        } \
    } while (0);
    OE_PS2_EXPORTS(OE_PS2_BIND)
#undef OE_PS2_BIND
    if (candidate.retro_api_version() != RETRO_API_VERSION) {
        status = fail(OE_PS2_ABI, error, size, "Unsupported Libretro API version");
        goto rejected;
    }
    candidate.retro_get_system_info(&candidate.info);
    const struct retro_system_info *info = &candidate.info;
    const char *expected = kind == OE_PS2_PLAY ? "Play!" : "ARMSX2";
    if (!info->library_name || strcmp(info->library_name, expected) ||
        !info->library_version || !info->library_version[0] ||
        !info->valid_extensions || !has_extension(info->valid_extensions, "iso") ||
        !has_extension(info->valid_extensions, "chd") ||
        !info->need_fullpath || (kind == OE_PS2_ARMSX2 && !info->block_extract) ||
        (kind == OE_PS2_PLAY && info->block_extract)) {
        status = fail(OE_PS2_IDENTITY, error, size, "Unexpected selected PS2 core identity or content contract");
        goto rejected;
    }
    *core = candidate;
    return OE_PS2_OK;
rejected:
    oe_ps2_close(&candidate);
    return status;
}
