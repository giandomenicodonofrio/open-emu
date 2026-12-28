#include <assert.h>
#include <stdio.h>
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
    assert(nds_video()!=NULL);assert(nds_audio_count()>=0);assert(nds_battery_size()<=8*1024*1024);
    nds_close();unlink(path);puts("DS native load/frame/touch smoke passed");
}
