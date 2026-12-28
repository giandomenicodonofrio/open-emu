#include "sfc_adapter.h"
#include "snes.h"
#include <stdlib.h>
#include <string.h>
#define PIXELS (512*480)
#define STATE_LIMIT (2*1024*1024)
static Snes* game;
static uint32_t video[PIXELS];
static int16_t audio[4096];
static int produced;
static uint64_t audio_phase;
static unsigned le16(const uint8_t* p){return p[0]|((unsigned)p[1]<<8);}
static int header(const uint8_t* p,size_t n,size_t at,int type){
    if(at+64>n)return 0;
    const uint8_t* h=p+at;
    int mode=h[21],cart=h[22];
    return (type==1?(mode==0x20||mode==0x30):type==2?(mode==0x21||mode==0x31):(mode==0x25||mode==0x35))
        &&cart<=2&&h[23]<=13&&h[24]<=7&&h[25]<=0x14
        &&le16(h+28)+le16(h+30)==0xffff&&le16(h+60)>=0x8000;
}
void sfc_close(void){if(game)snes_free(game);game=NULL;produced=0;audio_phase=0;}
int sfc_open(const uint8_t* rom,size_t n,const uint8_t* save,size_t sn){
    sfc_close();if(!rom||n<32768||n>8*1024*1024+512||(!save&&sn))return -1;
    if(n%32768==512){rom+=512;n-=512;}
    if(n%32768)return -1;
    const size_t offsets[]={0x7fc0,0xffc0,0x40ffc0};
    int type=0;size_t at=0;
    for(int t=3;t>=1;t--)if(header(rom,n,offsets[t-1],t)){type=t;at=offsets[t-1];break;}
    if(!type)return -1;
    const uint8_t* h=rom+at;
    unsigned ram=h[22]&&h[24]?(1024u<<h[24]):0;
    if(sn&&sn!=ram)return -4;
    // Mirror non-power-of-two cartridges to the mask-based LakeSnes bus size.
    size_t padded=32768;while(padded<n)padded*=2;
    uint8_t* data=malloc(padded);if(!data)return -2;
    memcpy(data,rom,n);
    size_t filled=n,block=1;
    while(filled<padded){
        if(filled&block){memcpy(data+filled,data+filled-block,block);filled+=block;}
        block*=2;
    }
    game=snes_init();if(!game){free(data);return -2;}
    cart_load(game->cart,type,data,(int)padded,(int)ram);free(data);
    snes_reset(game,true);
    game->palTiming=(h[25]>=2&&h[25]<=12)||h[25]==0x11;
    snes_setPixelFormat(game,pixelFormatXRGB);
    if(sn&&!snes_loadBattery(game,(uint8_t*)save,(int)sn)){sfc_close();return -4;}
    memset(video,0,sizeof video);return 0;
}
uint64_t sfc_period(void){return game&&game->palTiming?19997000ULL:16639264ULL;}
int sfc_frame(int keys){
    if(!game)return 0;
    const int bits[]={2,2048,4,8,64,128,32,16,1,1024,256,512};
    for(int i=0;i<12;i++)snes_setButtonState(game,1,i,!!(keys&bits[i]));
    snes_runFrame(game);
    snes_setPixels(game,(uint8_t*)video);
    for(size_t i=0;i<PIXELS;i++)video[i]|=0xff000000u;
    audio_phase+=48000ULL*sfc_period();
    int samples=(int)(audio_phase/1000000000ULL);audio_phase%=1000000000ULL;
    snes_setSamples(game,audio,samples);produced=samples*2;return 1;
}
const uint32_t* sfc_video(void){return video;}
const int16_t* sfc_audio(void){return audio;}
int sfc_audio_count(void){return produced;}
size_t sfc_save(uint8_t** out){
    *out=NULL;if(!game)return 0;
    int n=snes_saveBattery(game,NULL);if(n<=0||n>128*1024)return 0;
    *out=malloc(n);if(!*out)return 0;
    snes_saveBattery(game,*out);return (size_t)n;
}
size_t sfc_snapshot(uint8_t** out){
    *out=NULL;if(!game)return 0;
    int n=snes_saveState(game,NULL);size_t prefix=8+sizeof video;
    if(n<=0||(size_t)n>STATE_LIMIT-prefix)return 0;
    uint8_t* p=malloc(prefix+n);if(!p)return 0;
    memcpy(p,"OESFC01",8);memcpy(p+8,video,sizeof video);
    if(snes_saveState(game,p+prefix)!=n){free(p);return 0;}
    *out=p;return prefix+n;
}
int sfc_restore(const uint8_t* p,size_t n){
    size_t prefix=8+sizeof video;
    if(!game||!p||n<=prefix||n>STATE_LIMIT||memcmp(p,"OESFC01",8)||n-prefix!=(size_t)snes_saveState(game,NULL))return 0;
    if(!snes_loadState(game,(uint8_t*)p+prefix,(int)(n-prefix)))return 0;
    memcpy(video,p+8,sizeof video);game->input1->currentState=0;produced=0;audio_phase=0;return 1;
}
#ifdef OPENEMU_TEST
uint16_t sfc_test_keys(void){
    input_latch(game->input1,true);input_latch(game->input1,false);
    uint16_t v=0;for(int i=0;i<12;i++)v|=(input_read(game->input1)&1)<<i;return v;
}
void sfc_test_write(uint32_t a,uint8_t b){snes_write(game,a,b);}
#endif
