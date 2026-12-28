#include "gba_adapter.h"
#include <mgba/core/core.h>
#include <mgba/core/blip_buf.h>
#include <mgba/core/serialize.h>
#include <mgba-util/vfs.h>
#include <stdlib.h>
#include <string.h>
#define PIXELS (240*160)
#define AUDIO_CAP 4096
#define STATE_MAX (2*1024*1024)
#define SAVE_CAP (128*1024)
static struct mCore* game;
static uint8_t *rom_buffer;
static color_t raw_video[PIXELS];
static uint32_t video[PIXELS];
static int16_t audio[AUDIO_CAP];
static int produced;
static void convert_video(void){
    for(size_t i=0;i<PIXELS;i++){
        uint32_t p=raw_video[i];
        video[i]=0xff000000u|((p&0xff)<<16)|(p&0xff00)|((p>>16)&0xff);
    }
}
void gba_close(void){
    if(game){mCoreConfigDeinit(&game->config);game->deinit(game);game=NULL;}
    free(rom_buffer);rom_buffer=NULL;produced=0;
}
int gba_open(const uint8_t* rom,size_t size,const uint8_t* save,size_t n){
    gba_close();
    if(!rom||size<192||size>32u*1024*1024||rom[0xb2]!=0x96||n>SAVE_CAP||(!save&&n))return -1;
    unsigned checksum=0;for(size_t i=0xa0;i<=0xbc;i++)checksum-=rom[i];
    if(((checksum-0x19)&255)!=rom[0xbd])return -1;
    rom_buffer=malloc(size);if(!rom_buffer)return -2;
    memcpy(rom_buffer,rom,size);
    game=mCoreCreate(mPLATFORM_GBA);
    if(!game){gba_close();return -2;}
    mCoreInitConfig(game,NULL);
    if(!game->init(game)){mCoreConfigDeinit(&game->config);free(game);game=NULL;gba_close();return -2;}
    game->opts.useBios=false;game->opts.skipBios=true;game->opts.volume=0x100;
    game->loadConfig(game,&game->config);
    game->setVideoBuffer(game,raw_video,240);
    game->setAudioBufferSize(game,2048);
    blip_set_rates(game->getAudioChannel(game,0),game->frequency(game),32768);
    blip_set_rates(game->getAudioChannel(game,1),game->frequency(game),32768);
    struct VFile* vf=VFileFromMemory(rom_buffer,size);
    if(!vf){gba_close();return -3;}
    if(!game->loadROM(game,vf)){vf->close(vf);gba_close();return -3;}
    game->reset(game);
    uint8_t* initial=malloc(SAVE_CAP);
    if(!initial){gba_close();return -2;}
    memset(initial,0xff,SAVE_CAP);if(n)memcpy(initial,save,n);
    struct VFile* sf=VFileMemChunk(initial,SAVE_CAP);free(initial);
    if(!sf){gba_close();return -4;}
    if(!game->loadSave(game,sf)){sf->close(sf);gba_close();return -4;}
    memset(raw_video,0xff,sizeof(raw_video));convert_video();
    return 0;
}
int gba_frame(int keys){
    if(!game)return 0;
    game->setKeys(game,(keys&255)|((keys&256)<<1)|((keys&512)>>1));
    game->runFrame(game);convert_video();
    struct blip_t *l=game->getAudioChannel(game,0),*r=game->getAudioChannel(game,1);
    int n=blip_samples_avail(l),right=blip_samples_avail(r);
    if(right<n)n=right;if(n>AUDIO_CAP/2)n=AUDIO_CAP/2;
    int a=blip_read_samples(l,audio,n,true),b=blip_read_samples(r,audio+1,n,true);
    produced=2*(a<b?a:b);return 1;
}
const uint32_t* gba_video(void){return video;}
const int16_t* gba_audio(void){return audio;}
int gba_audio_count(void){return produced;}
size_t gba_save(uint8_t** output){
    *output=NULL;if(!game)return 0;
    void* buffer=NULL;size_t n=game->savedataClone(game,&buffer);
    if(n>SAVE_CAP){free(buffer);return 0;}
    *output=buffer;return n;
}
size_t gba_snapshot(uint8_t** output){
    *output=NULL;if(!game)return 0;
    struct VFile* vf=VFileMemChunk(NULL,0);if(!vf)return 0;
    if(!mCoreSaveStateNamed(game,vf,SAVESTATE_SAVEDATA|SAVESTATE_RTC)){vf->close(vf);return 0;}
    ssize_t n=vf->size(vf);size_t prefix=8+sizeof(video);
    if(n<=0||(size_t)n>STATE_MAX-prefix){vf->close(vf);return 0;}
    uint8_t* p=malloc(prefix+n);if(!p){vf->close(vf);return 0;}
    memcpy(p,"OEGBA01",8);memcpy(p+8,video,sizeof(video));
    vf->seek(vf,0,SEEK_SET);ssize_t got=vf->read(vf,p+prefix,n);vf->close(vf);
    if(got!=n){free(p);return 0;}*output=p;return prefix+n;
}
int gba_restore(const uint8_t* state,size_t size){
    size_t prefix=8+sizeof(video);
    if(!game||!state||size<=prefix||size>STATE_MAX||memcmp(state,"OEGBA01",8))return 0;
    struct VFile* vf=VFileFromConstMemory(state+prefix,size-prefix);if(!vf)return 0;
    int ok=mCoreLoadStateNamed(game,vf,SAVESTATE_SAVEDATA|SAVESTATE_RTC);vf->close(vf);
    if(ok){
        memcpy(video,state+8,sizeof(video));game->setKeys(game,0);
        blip_clear(game->getAudioChannel(game,0));blip_clear(game->getAudioChannel(game,1));produced=0;
    }
    return ok;
}
#ifdef OPENEMU_TEST
uint32_t gba_test_read(uint32_t a){return game->busRead16(game,a);}
void gba_test_write(uint32_t a,uint8_t v){game->busWrite8(game,a,v);}
#endif
