#include <assert.h>
#include <stdio.h>
#include "stress_frames.h"
#include <stdlib.h>
#include <string.h>
#include "../app/src/main/cpp/sameboy_adapter.h"
extern uint8_t cgb_test_read(uint16_t address);
int main(void){
    unsigned char rom[32768]={0};
    rom[0x100]=0xc3;rom[0x101]=0x50;rom[0x102]=1;
    rom[0x143]=0xc0;rom[0x147]=0x10;rom[0x149]=3;
    // Original test program: poll hardware JOYP rows into WRAM continuously.
    const uint8_t code[]={
        0x3e,0x20,0xe0,0x00,0x00,0x00,0x00,0x00,0xf0,0x00,0xe6,0x0f,0xea,0x00,0xc0,
        0x3e,0x10,0xe0,0x00,0x00,0x00,0x00,0x00,0xf0,0x00,0xe6,0x0f,0xea,0x01,0xc0,
        0x3e,0x5a,0xea,0x02,0xc0,0xc3,0x50,0x01
    };
    memcpy(rom+0x150,code,sizeof(code));
    for(int i=0x134;i<=0x14c;i++)rom[0x14d]-=rom[i]+1;
    assert(cgb_open(rom,sizeof(rom),NULL,0)==0);
    int samples=0;for(int i=0;i<180;i++){assert(cgb_frame(i%2?1:0));samples+=cgb_audio_count();}
    assert(samples>0);
    for(int i=0;i<600&&cgb_test_read(0xc002)!=0x5a;i++)assert(cgb_frame(0));
    assert(cgb_test_read(0xc002)==0x5a);
    const int masks[]={0,1,2,4,8,16,32,64,128,1|64,2|16,4|8,32|64,0};
    for(size_t i=0;i<sizeof(masks)/sizeof(masks[0]);i++){
        assert(cgb_frame(masks[i]));assert(cgb_frame(masks[i]));
        assert(cgb_test_read(0xc000)==(15^((masks[i]>>4)&15)));
        assert(cgb_test_read(0xc001)==(15^(masks[i]&15)));
    }
    size_t n=cgb_battery_size();assert(n>32768&&n<256*1024);
    uint8_t *save=malloc(n);assert(save&&cgb_battery(save,n));
    size_t s=cgb_state_size();assert(s>0);uint8_t *state=malloc(s);assert(state&&cgb_state(state,s));
    assert(cgb_frame(0));assert(cgb_restore(state,s));assert(!cgb_restore(state,7));
    cgb_close();assert(cgb_open(rom,sizeof(rom),save,n)==0);assert(cgb_frame(0));
    int stress=oe_stress_frames();clock_t begin=clock();
    for(int i=0;i<stress;i++){assert(cgb_frame(i%2?1:0));assert(cgb_audio_count()>=0);}
    oe_stress_result(stress,begin);
    cgb_close();free(save);free(state);puts("SameBoy CGB/RTC battery/state smoke passed");
}
