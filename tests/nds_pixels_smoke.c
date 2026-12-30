#include "../app/src/main/cpp/nds_pixels.h"
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
int main(void){
    const size_t stride=OE_NDS_W*4+32,bytes=OE_NDS_W*OE_NDS_H*4;
    uint8_t *src=malloc(bytes),*out=malloc(stride*OE_NDS_H);
    uint32_t *argb=malloc(bytes);assert(src&&out&&argb);
    for(unsigned y=0;y<OE_NDS_H;y++)for(unsigned x=0;x<OE_NDS_W;x++){
        uint8_t *p=src+(y*OE_NDS_W+x)*4;
        p[0]=(uint8_t)x;p[1]=(uint8_t)y;p[2]=y<192?31:219;p[3]=0;
    }
    memset(out,0xa5,stride*OE_NDS_H);
    assert(!oe_nds_rgba_copy(out,OE_NDS_W*4-1,src));
    assert(oe_nds_rgba_copy(out,stride,src));oe_nds_argb_copy(argb,src);
    for(unsigned y=0;y<OE_NDS_H;y++){
        for(unsigned x=0;x<OE_NDS_W;x++){
            const uint8_t *p=out+y*stride+x*4;assert(p[0]==x&&p[1]==(uint8_t)y&&p[2]==(y<192?31:219)&&p[3]==255);
            assert(argb[y*OE_NDS_W+x]==(0xff000000u|((uint32_t)p[0]<<16)|((uint32_t)p[1]<<8)|p[2]));
        }
        for(size_t x=OE_NDS_W*4;x<stride;x++)assert(out[y*stride+x]==0xa5);
    }
    free(src);free(out);free(argb);puts("DS raw RGBA, Java ARGB, two-screen order and row stride passed");
}
