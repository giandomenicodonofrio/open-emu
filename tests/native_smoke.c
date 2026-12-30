#include <assert.h>
#include <stdio.h>
#include "stress_frames.h"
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
    active=1;
    size_t len=state_size();
    uint8_t *snapshot=malloc(len),*again=malloc(len);
    assert(snapshot&&again);
    gb.cpu_reg.a=0x42; pixels[10]=0xff123456;
    state_write(snapshot);
    gb.cpu_reg.a=0x99; pixels[10]=0;
    assert(!state_read(snapshot,len-1));
    assert(gb.cpu_reg.a==0x99);
    assert(state_read(snapshot,len));
    assert(gb.cpu_reg.a==0x42 && pixels[10]==(jint)0xff123456);
    assert(gb.gb_rom_read==read_rom && gb.display.lcd_draw_line==draw_line);
    state_write(again); assert(memcmp(snapshot,again,len)==0);
    snapshot[0]^=1; assert(!state_read(snapshot,len));
    for(int i=0;i<5;i++)gb_run_frame(&gb);
    free(snapshot);free(again);
    // Verify cartridge RAM also round-trips.
    ram_size=8192;ram=calloc(ram_size,1);assert(ram);
    len=state_size();snapshot=malloc(len);assert(snapshot);
    ram[123]=0xab;state_write(snapshot);ram[123]=0;
    assert(state_read(snapshot,len)&&ram[123]==0xab);
    free(snapshot);
    int stress=oe_stress_frames();clock_t begin=clock();
    for(int i=0;i<stress;i++){gb.direct.joypad=(uint8_t)(i%2?0xfe:0xff);gb_run_frame(&gb);minigb_apu_audio_callback(&apu,samples);assert(gb.cpu_reg.pc.reg==0x150);}
    oe_stress_result(stress,begin);
    close_core();
    puts("Native core smoke test passed");
    return 0;
}
