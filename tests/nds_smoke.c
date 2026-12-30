#include <assert.h>
#include <stdio.h>
#include "stress_frames.h"
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include "../app/src/main/cpp/nds_adapter.h"
static void put32(uint8_t* b,int pos,uint32_t v){for(int i=0;i<4;i++)b[pos+i]=(v>>(8*i))&255;}
int main(void){
    char path[]="/tmp/openemu-nds-XXXXXX";int fd=mkstemp(path);assert(fd>=0);
    uint8_t* r=calloc(1,1024*1024);assert(r);
    memcpy(r,"OPENEMU TEST",12);memcpy(r+12,"OETN",4);
    put32(r,0x20,0x4000);put32(r,0x24,0x02000000);put32(r,0x28,0x02000000);put32(r,0x2c,4);
    put32(r,0x30,0x4200);put32(r,0x34,0x03800000);put32(r,0x38,0x03800000);put32(r,0x3c,4);
    put32(r,0x4000,0xeafffffe);put32(r,0x4200,0xeafffffe);
    FILE* out=fdopen(fd,"wb");assert(out);assert(fwrite(r,1,1024*1024,out)==1024*1024);fclose(out);free(r);
    assert(nds_open_file(path,NULL,0)==0);
    for(int i=0;i<3;i++){nds_touch(128,96,i==1);assert(nds_frame(i==1?1|1024:0));}
    const uint32_t *argb=nds_video();assert(argb);assert(nds_audio_count()>=0&&nds_audio_count()%2==0);assert(nds_battery_size()<=8*1024*1024);
    const size_t stride=256*4+16;uint8_t *rgba=malloc(stride*384);assert(rgba);memset(rgba,0x5a,stride*384);
    assert(!nds_copy_rgba(rgba,256*4-1));assert(nds_copy_rgba(rgba,stride));
    for(int y=0;y<384;y++){
        for(int x=0;x<256;x++){const uint8_t *p=rgba+y*stride+x*4;uint32_t expected=0xff000000u|((uint32_t)p[0]<<16)|((uint32_t)p[1]<<8)|p[2];assert(p[3]==255&&argb[y*256+x]==expected);}
        for(size_t x=256*4;x<stride;x++)assert(rgba[y*stride+x]==0x5a);
    }
    int stress=oe_stress_frames();clock_t begin=clock();
    for(int i=0;i<stress;i++){
        nds_touch(i%256,i%192,i%3!=0);assert(nds_frame(i%2?1:0));
        assert(nds_audio_count()>=0&&nds_audio_count()<=8192&&nds_audio_count()%2==0);
        assert(nds_copy_rgba(rgba,stride));
    }
    oe_stress_result(stress,begin);
    nds_close();assert(!nds_frame(0));assert(!nds_copy_rgba(rgba,stride));
    assert(nds_open_file(path,NULL,0)==0);assert(nds_frame(0));assert(nds_copy_rgba(rgba,stride));
    nds_close();free(rgba);unlink(path);puts("DS native load/frame/touch smoke passed");
}
