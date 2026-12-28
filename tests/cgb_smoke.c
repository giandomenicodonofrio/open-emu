#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "../app/src/main/cpp/sameboy_adapter.h"
int main(void){
    unsigned char rom[32768]={0};
    rom[0x100]=0xc3;rom[0x101]=0x50;rom[0x102]=1;
    rom[0x143]=0xc0;rom[0x147]=0x10;rom[0x149]=3;
    rom[0x150]=0x18;rom[0x151]=0xfe;
    for(int i=0x134;i<=0x14c;i++)rom[0x14d]-=rom[i]+1;
    assert(cgb_open(rom,sizeof(rom),NULL,0)==0);
    int samples=0;for(int i=0;i<180;i++){assert(cgb_frame(i%2?1:0));samples+=cgb_audio_count();}
    assert(samples>0);
    size_t n=cgb_battery_size();assert(n>32768&&n<256*1024);
    uint8_t *save=malloc(n);assert(save&&cgb_battery(save,n));
    size_t s=cgb_state_size();assert(s>0);uint8_t *state=malloc(s);assert(state&&cgb_state(state,s));
    assert(cgb_frame(0));assert(cgb_restore(state,s));assert(!cgb_restore(state,7));
    cgb_close();assert(cgb_open(rom,sizeof(rom),save,n)==0);assert(cgb_frame(0));
    cgb_close();free(save);free(state);puts("SameBoy CGB/RTC battery/state smoke passed");
}
