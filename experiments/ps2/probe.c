/* Explicit loader, init or Android EGL content boot probe. */
#include <stdio.h>
#include <string.h>
#include "core_loader.h"
#include "init_probe.h"

int main(int argc, char **argv) {
    if (argc == 6 && !strcmp(argv[1], "--boot")) {
        char report[512];
        int status=oe_ps2_boot_probe(argv[2],argv[3],argv[4],argv[5],600,report,sizeof(report));
        fprintf(status?stderr:stdout,"%s\n",report);
        return status?1:0;
    }
    if (argc == 5 && !strcmp(argv[1], "--init")) {
        char report[512];
        int status = oe_ps2_init_probe(argv[2], argv[3], argv[4], report, sizeof(report));
        fprintf(status ? stderr : stdout, "%s\n", report);
        return status ? 1 : 0;
    }
    if (argc != 2) {
        fprintf(stderr, "Usage: %s /absolute/core.so OR --init /absolute/core.so /system /save OR --boot /absolute/core.so /system /save /game.iso\n", argv[0]);
        return 2;
    }
    struct oe_ps2_core core = {0};
    char error[512];
    int status = oe_ps2_open(&core, argv[1], error, sizeof(error));
    if (status) {
        fprintf(stderr, "PS2 loader error %d: %s\n", status, error);
        return 1;
    }
    printf("name=%s version=%s api=%u extensions=%s fullpath=%d\n",
           core.info.library_name, core.info.library_version,
           core.retro_api_version(), core.info.valid_extensions,
           (int)core.info.need_fullpath);
    oe_ps2_close(&core);
    return 0;
}
