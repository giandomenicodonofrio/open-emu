#include "../experiments/ps2/init_probe.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>
int main(int argc, char **argv) {
    assert(argc == 4);
    char report[512];
    assert(oe_ps2_init_probe(argv[1], "relative", argv[3], report, sizeof(report)) != 0);
    assert(strstr(report, "directories"));
    assert(oe_ps2_init_probe("/nonexistent/openemu-core.so", argv[2], argv[3], report, sizeof(report)) != 0);
    for (int i = 0; i < 3; ++i) {
        assert(oe_ps2_init_probe(argv[1], argv[2], argv[3], report, sizeof(report)) == 0);
        assert(strstr(report, "init/deinit returned"));
        assert(strstr(report, "options=2"));
        assert(strstr(report, "no guest execution"));
    }
    puts("PS2 init/deinit fixture: passed");
    return 0;
}
