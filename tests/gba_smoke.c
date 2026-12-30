#include <assert.h>
#include <stdlib.h>
#include <stdio.h>
#include "stress_frames.h"
#include <string.h>
#include "../app/src/main/cpp/gba_adapter.h"
int main(void){
    size_t n=2*1024*1024;uint8_t* rom=calloc(n,1);assert(rom);
    rom[0]=0x2e;rom[3]=0xea;rom[0xb2]=0x96;rom[0xc0]=0xfe;rom[0xc1]=0xff;rom[0xc2]=0xff;rom[0xc3]=0xea;
    memcpy(rom+0xa0,"OPENEMU TEST",12);memcpy(rom+0xac,"OET1",4);
    unsigned sum=0;for(size_t i=0xa0;i<=0xbc;i++)sum-=rom[i];rom[0xbd]=(sum-0x19)&255;
    assert(gba_open(rom,n,NULL,0)==0);
    int samples=0;for(int i=0;i<12;i++){assert(gba_frame(0));samples+=gba_audio_count();}
    assert(samples>0);
    const int keys[]={1,2,4,8,16,32,64,128,256,512,0,1|256|64};
    for(size_t i=0;i<sizeof(keys)/sizeof(keys[0]);i++){
        assert(gba_frame(keys[i]));
        unsigned expected=(keys[i]&255)|((keys[i]&256)<<1)|((keys[i]&512)>>1);
        assert((gba_test_read(0x04000130)&1023)==(1023^expected));
    }
    uint8_t* state=NULL;size_t len=gba_snapshot(&state);assert(state&&len);
    assert(gba_frame(0));assert(gba_restore(state,len));assert(!gba_restore(state,7));free(state);
    uint8_t* save=NULL;size_t size=gba_save(&save);assert(size<=131072);
    gba_close();assert(gba_open(rom,n,save,size)==0);assert(gba_frame(0));
    int stress=oe_stress_frames();clock_t begin=clock();
    for(int i=0;i<stress;i++){assert(gba_frame(i%2?1:0));assert(gba_audio_count()>=0);}
    oe_stress_result(stress,begin);
    gba_close();free(save);free(rom);puts("GBA frame/audio/keys/state/battery smoke passed");
}
