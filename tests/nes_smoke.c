#include <assert.h>
#include <stdlib.h>
#include <stdio.h>
#include "stress_frames.h"
#include <string.h>
#include "../app/src/main/cpp/nes_adapter.h"
int main(void){
    uint8_t rom[16+16384+8192]={0};
    memcpy(rom,"NES\x1a",4);rom[4]=1;rom[5]=1;rom[6]=2;rom[8]=1;
    // NROM: write a sentinel to battery RAM and poll controller in a loop.
    const uint8_t code[]={0xa9,0x5a,0x8d,0x00,0x60,0xa9,1,0x8d,0x16,0x40,0xa9,0,0x8d,0x16,0x40,0xad,0x16,0x40,0x29,1,0x8d,1,0x60,0x4c,5,0x80};
    memcpy(rom+16,code,sizeof code);
    for(int i=0x3ffa;i<0x4000;i+=2){rom[16+i]=0;rom[16+i+1]=0x80;}
    assert(nes_open(rom,sizeof rom,NULL,0)==0);
    int samples=0;for(int i=0;i<5;i++){assert(nes_frame(1));samples+=nes_audio_count();}
    assert(samples>0);uint8_t* save=NULL;size_t n=nes_save(&save);
    assert(n==8192&&save[0]==0x5a&&save[1]==1);
    uint8_t* state=NULL;size_t size=nes_snapshot(&state);assert(state&&size>0);
    assert(nes_frame(0));assert(nes_restore(state,size));assert(!nes_restore(state,7));free(state);
    nes_close();assert(nes_open(rom,sizeof rom,save,n)==0);free(save);
    assert(nes_frame(0));
    int stress=oe_stress_frames();clock_t begin=clock();
    for(int i=0;i<stress;i++){assert(nes_frame(i%2?1:0));assert(nes_audio_count()>=0);}
    oe_stress_result(stress,begin);nes_close();puts("NES frame, audio, input, battery and state smoke passed");
}
