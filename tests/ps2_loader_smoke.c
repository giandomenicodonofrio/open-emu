#include "../experiments/ps2/core_loader.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>

int main(int argc, char **argv) {
    assert(argc == 9);
    struct oe_ps2_core core = {0};
    char error[512];
    assert(oe_ps2_open(&core, "relative.so", error, sizeof(error)) == OE_PS2_ARGUMENT);
    assert(oe_ps2_open(&core, "/nonexistent/openemu-ps2.so", error, sizeof(error)) == OE_PS2_LIBRARY);
    const int codes[] = {OE_PS2_SYMBOL, OE_PS2_ABI, OE_PS2_IDENTITY, OE_PS2_IDENTITY, OE_PS2_IDENTITY};
    for (int i = 0; i < 5; i++) {
        assert(oe_ps2_open(&core, argv[i+2], error, sizeof(error)) == codes[i]);
        assert(error[0] && !core.handle && !core.retro_run);
    }
    for (int i = 0; i < 3; i++) {
        assert(oe_ps2_open(&core, argv[1], error, sizeof(error)) == OE_PS2_OK);
        assert(!error[0] && core.handle && core.retro_run);
        assert(!strcmp(core.info.library_name, "ARMSX2"));
        assert(oe_ps2_open(&core, argv[1], error, sizeof(error)) == OE_PS2_ALREADY_OPEN);
        assert(core.handle && core.retro_run);
        oe_ps2_close(&core);
        assert(!core.handle && !core.retro_run && !core.info.library_name);
        oe_ps2_close(&core);
    }
    assert(oe_ps2_open(&core, argv[7], error, sizeof(error)) == OE_PS2_IDENTITY);
    assert(!core.handle);
    assert(oe_ps2_open_kind(&core, argv[1], OE_PS2_PLAY, error, sizeof(error)) == OE_PS2_IDENTITY);
    assert(oe_ps2_open_kind(&core, argv[8], OE_PS2_PLAY, error, sizeof(error)) == OE_PS2_IDENTITY);
    assert(oe_ps2_open_kind(&core, argv[7], OE_PS2_PLAY, error, sizeof(error)) == OE_PS2_OK);
    assert(!strcmp(core.info.library_name, "Play!") && !core.info.block_extract);
    oe_ps2_close(&core);
    assert(oe_ps2_open_kind(&core, argv[7], (enum oe_ps2_kind)99, error, sizeof(error)) == OE_PS2_ARGUMENT);
    puts("PS2 dual-core loader fixture: passed");
    return 0;
}
