#include <assert.h>
#include <stdio.h>
#include "../app/src/main/cpp/bridge.c"
int main(void) {
    rom_size=32768; rom=calloc(rom_size,1); assert(rom);
    // Original synthetic ROM, no Nintendo assets. Jump over header, loop.
    rom[0x100]=0xc3;rom[0x101]=0x50;rom[0x102]=0x01;
    rom[0x150]=0x18;rom[0x151]=0xfe;
    uint8_t sum=0;for(int i=0x134;i<=0x14c;i++)sum=(uint8_t)(sum-rom[i]-1);
    rom[0x14d]=sum;
    assert(setjmp(bailout)==0);
    minigb_apu_audio_init(&apu);
    assert(gb_init(&gb,read_rom,read_ram,write_ram,error_cb,NULL)==0);
    assert(gb_get_save_size_s(&gb,&ram_size)==0 && ram_size==0);
    gb_init_lcd(&gb,draw_line);
    for(int i=0;i<120;i++){gb.direct.joypad=0xff;gb_run_frame(&gb);minigb_apu_audio_callback(&apu,samples);}
    assert(gb.cpu_reg.pc.reg==0x150);
    close_core();
    puts("Native core smoke test passed");
    return 0;
}
