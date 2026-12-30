#include <assert.h>
#include <stdlib.h>
#include <stdio.h>
#include "stress_frames.h"
#include <string.h>
#include "../app/src/main/cpp/sfc_adapter.h"
int main(void){
    uint8_t rom[32768]={0};
    rom[0]=0x78;rom[1]=0x4c;rom[2]=0;rom[3]=0x80;
    uint8_t* h=rom+0x7fc0;
    memcpy(h,"OPENEMU SYNTHETIC    ",21);
    h[21]=0x20;h[22]=2;h[23]=5;h[24]=3;h[25]=1;
    h[28]=0xff;h[29]=0xff;h[60]=0;h[61]=0x80;
    assert(sfc_open(rom,sizeof rom,NULL,0)==0);
    int masks[]={2,2048,4,8,64,128,32,16,1,1024,256,512};
    for(int i=0;i<12;i++){assert(sfc_frame(masks[i]));assert(sfc_test_keys()==(1<<i));assert(sfc_audio_count()>0);}
    sfc_test_write(0x700000,0x5a);
    uint8_t* save=NULL;size_t n=sfc_save(&save);assert(n==8192&&save[0]==0x5a);
    uint8_t* state=NULL;size_t z=sfc_snapshot(&state);assert(state&&z>0);
    sfc_test_write(0x700000,0);assert(sfc_restore(state,z));free(state);
    uint8_t* restored=NULL;assert(sfc_save(&restored)==n&&restored[0]==0x5a);free(restored);
    sfc_close();assert(sfc_open(rom,sizeof rom,save,n)==0);free(save);
    assert(sfc_frame(0));
    int stress=oe_stress_frames();clock_t begin=clock();
    for(int i=0;i<stress;i++){assert(sfc_frame(i%2?1:0));assert(sfc_audio_count()>0);}
    oe_stress_result(stress,begin);sfc_close();puts("SNES frame/audio/controller/battery/state smoke passed");
}
