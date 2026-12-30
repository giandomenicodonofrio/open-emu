#pragma once
#include <stdint.h>
#include <stddef.h>
#include <string.h>
// SkyEmu's private framebuffer is RGBA, top screen followed by bottom.
// Android Bitmap RGBA_8888 uses byte RGBA; Java ARGB ints use 0xAARRGGBB.
#define OE_NDS_W 256u
#define OE_NDS_H 384u
static inline int oe_nds_rgba_copy(void *dst,size_t stride,const uint8_t *src){
    if(!dst||!src||stride<OE_NDS_W*4)return 0;
    for(unsigned y=0;y<OE_NDS_H;y++){
        uint8_t *out=(uint8_t*)dst+y*stride;
        const uint8_t *in=src+y*OE_NDS_W*4;
        memcpy(out,in,OE_NDS_W*4);
        for(unsigned x=0;x<OE_NDS_W;x++)out[x*4+3]=255;
    }
    return 1;
}
static inline void oe_nds_argb_copy(uint32_t *dst,const uint8_t *src){
    for(size_t i=0;i<OE_NDS_W*OE_NDS_H;i++,src+=4)
        dst[i]=0xff000000u|((uint32_t)src[0]<<16)|((uint32_t)src[1]<<8)|src[2];
}
