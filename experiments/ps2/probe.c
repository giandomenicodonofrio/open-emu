/* Runtime loader probe only: never initializes or runs the core. */
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "libretro.h"

int main(int argc, char **argv) {
    if (argc != 2) {
        fprintf(stderr, "Usage: %s /absolute/path/libarmsx2_libretro.so\n", argv[0]);
        return 2;
    }
    void *handle = dlopen(argv[1], RTLD_NOW | RTLD_LOCAL);
    if (!handle) {
        fprintf(stderr, "dlopen failed: %s\n", dlerror());
        return 1;
    }
    unsigned (*version)(void) = (unsigned (*)(void))dlsym(handle, "retro_api_version");
    void (*info)(struct retro_system_info *) =
        (void (*)(struct retro_system_info *))dlsym(handle, "retro_get_system_info");
    int rc = 1;
    if (version && info && version() == RETRO_API_VERSION) {
        struct retro_system_info sys = {0};
        info(&sys);
        if (sys.library_name && !strcmp(sys.library_name, "ARMSX2") &&
            sys.library_version && sys.valid_extensions && sys.need_fullpath) {
            printf("name=%s version=%s api=%u extensions=%s fullpath=%d\n",
                   sys.library_name, sys.library_version, version(),
                   sys.valid_extensions, (int)sys.need_fullpath);
            rc = 0;
        } else {
            fprintf(stderr, "Unexpected core identity or content contract\n");
        }
    } else {
        fprintf(stderr, "Missing or incompatible Libretro API\n");
    }
    dlclose(handle);
    return rc;
}
