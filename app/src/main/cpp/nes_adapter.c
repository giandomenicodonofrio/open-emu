#include "nes_adapter.h"
#include "emulator.h"
#include <stdlib.h>
#include <string.h>
#define PIXELS (256*240)
#define AUDIO_CAP 4096
static Emulator* game;
static uint8_t* rom_copy;
static RGBAFrameBuffer rgba;
static uint32_t video[PIXELS];
static int16_t audio[AUDIO_CAP];
static int produced,keys;
static void joy(SystemInput* in,void* user,bool strobe){
    (void)user;(void)strobe;
    memset(in,0,sizeof(*in));
    in->port[0].type=CONTROLLER_JOYPAD;
    JoypadInput* j=&in->port[0].joyp;
    j->A=!!(keys&1);j->B=!!(keys&2);j->select=!!(keys&4);j->start=!!(keys&8);
    j->right=!!(keys&16);j->left=!!(keys&32);j->up=!!(keys&64);j->down=!!(keys&128);
}
void nes_close(void){
    if(game){free(game->audio_buffer.data);emulator_delete(game);game=NULL;}
    free(rom_copy);rom_copy=NULL;produced=keys=0;
}
static int valid(const uint8_t* r,size_t n){
    if(!r||n<16||memcmp(r,"NES\x1a",4)||!r[4]||(r[6]&4)||(r[7]&15)||r[8]>8)return 0;
    unsigned mapper=(r[6]>>4)|(r[7]&0xf0);
    if(mapper!=0&&mapper!=1&&mapper!=2&&mapper!=3&&mapper!=4&&mapper!=7)return 0;
    return n==16+(size_t)r[4]*16384+(size_t)r[5]*8192;
}
int nes_open(const uint8_t* r,size_t n,const uint8_t* save,size_t sn){
    nes_close();if(!valid(r,n)||(!save&&sn))return -1;
    rom_copy=malloc(n);if(!rom_copy)return -2;
    memcpy(rom_copy,r,n);
    // iNES zero PRG-RAM field conventionally means 8 KiB.
    if(!rom_copy[8])rom_copy[8]=1;
    EmulatorInit init={.rom={rom_copy,n},.audio_frequency=32768,.audio_frames=1024,.ram_init=RAM_INIT_ZERO};
    game=emulator_new(&init);
    if(!game){nes_close();return -3;}
    if(game->ci.prgram_bytes>sizeof game->s.c.prg_ram||
       (sn&&(!game->ci.has_bat_ram||sn!=game->ci.prgram_bytes))){nes_close();return -4;}
    if(sn){FileData d={(uint8_t*)save,sn};if(emulator_read_prg_ram(game,&d)!=OK){nes_close();return -4;}}
    emulator_set_joypad_callback(game,joy,NULL);
    memset(video,0,sizeof video);return 0;
}
int nes_frame(int mask){
    if(!game)return 0;
    keys=mask&255;produced=0;
    Ticks until=emulator_get_ticks(game)+game->master_ticks_per_frame*2;
    for(int i=0;i<32;i++){
        EmulatorEvent ev=emulator_run_until(game,until);
        AudioBuffer* a=emulator_get_audio_buffer(game);
        unsigned n=audio_buffer_get_frames(a);
        for(unsigned j=0;j<n&&produced<=AUDIO_CAP-2;j++){
            float v=a->data[j];if(v>1)v=1;if(v< -1)v=-1;
            int16_t p=(int16_t)(v*32767);audio[produced++]=p;audio[produced++]=p;
        }
        a->position=a->data;
        if(ev&(EMULATOR_EVENT_INVALID_OPCODE|EMULATOR_EVENT_BREAKPOINT))return 0;
        if(ev&EMULATOR_EVENT_NEW_FRAME){
            emulator_convert_frame_buffer(game,rgba);
            for(size_t j=0;j<PIXELS;j++){uint32_t p=rgba[j];video[j]=0xff000000u|((p&255)<<16)|(p&0xff00)|((p>>16)&255);}
            return 1;
        }
        if(ev&EMULATOR_EVENT_UNTIL_TICKS)break;
    }
    return 0;
}
const uint32_t* nes_video(void){return video;}
const int16_t* nes_audio(void){return audio;}
int nes_audio_count(void){return produced;}
uint64_t nes_period(void){return game?(uint64_t)game->master_ticks_per_frame*1000000000ULL/game->master_ticks_per_second:16639264ULL;}
size_t nes_save(uint8_t** out){
    *out=NULL;if(!game||!game->ci.has_bat_ram)return 0;
    size_t n=game->ci.prgram_bytes;if(!n||n>sizeof game->s.c.prg_ram)return 0;
    *out=malloc(n);if(!*out)return 0;
    FileData d={*out,n};if(emulator_write_prg_ram(game,&d)!=OK){free(*out);*out=NULL;return 0;}return n;
}
size_t nes_snapshot(uint8_t** out){
    *out=NULL;if(!game)return 0;
    FileData d;emulator_init_state_file_data(&d);if(!d.data)return 0;
    if(emulator_write_state(game,&d)!=OK){free(d.data);return 0;}
    size_t n=8+sizeof video+d.size;uint8_t* p=malloc(n);
    if(!p){free(d.data);return 0;}
    memcpy(p,"OENES01",8);memcpy(p+8,video,sizeof video);memcpy(p+8+sizeof video,d.data,d.size);
    free(d.data);*out=p;return n;
}
int nes_restore(const uint8_t* p,size_t n){
    if(!game||!p||n!=8+sizeof video+sizeof(S)||memcmp(p,"OENES01",8))return 0;
    // Align the serialized state before the core interprets it.
    FileData d;emulator_init_state_file_data(&d);if(!d.data)return 0;
    memcpy(d.data,p+8+sizeof video,d.size);
    int ok=emulator_read_state(game,&d)==OK;free(d.data);
    if(ok){memcpy(video,p+8,sizeof video);game->audio_buffer.position=game->audio_buffer.data;game->audio_buffer.freq_counter=0;keys=produced=0;}
    return ok;
}
