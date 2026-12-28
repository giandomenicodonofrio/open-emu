#include "sameboy_adapter.h"
#include "vendor/sameboy/Core/gb.h"
#include "vendor/sameboy/openemu_boot.h"
#include <stdlib.h>
#include <string.h>
#define PIXELS (160*144)
#define AUDIO_CAP 4096
#define STATE_MAX (1024*1024)
static GB_gameboy_t *game;
static uint32_t video[PIXELS];
static int16_t audio[AUDIO_CAP];
static int audio_count;
static uint32_t rgb(GB_gameboy_t *gb,uint8_t r,uint8_t g,uint8_t b){
    (void)gb;return 0xff000000u|((uint32_t)r<<16)|((uint32_t)g<<8)|b;
}
static void sample(GB_gameboy_t *gb,GB_sample_t *s){
    (void)gb;if(audio_count<=AUDIO_CAP-2){audio[audio_count++]=s->left;audio[audio_count++]=s->right;}
}
static void boot(GB_gameboy_t *gb,GB_boot_rom_t type){
    (void)type;GB_load_boot_rom_from_buffer(gb,openemu_cgb_boot,sizeof(openemu_cgb_boot));
}
void cgb_close(void){if(game){GB_dealloc(game);game=NULL;}audio_count=0;}
int cgb_open(const uint8_t *rom,size_t size,const uint8_t *save,size_t save_size){
    cgb_close();
    if(!rom||size<32768||size>8*1024*1024||size%16384||!(rom[0x143]&0x80))return -1;
    game=GB_alloc();if(!game)return -2;
    GB_init(game,GB_MODEL_CGB_E);
    GB_set_boot_rom_load_callback(game,boot);
    GB_load_rom_from_buffer(game,rom,size);
    GB_set_border_mode(game,GB_BORDER_NEVER);
    GB_set_rgb_encode_callback(game,rgb);
    GB_set_pixels_output(game,video);
    GB_set_sample_rate(game,32768);
    GB_apu_set_sample_callback(game,sample);
    GB_set_turbo_mode(game,true,true);
    GB_set_turbo_cap(game,0);
    GB_set_rtc_mode(game,GB_RTC_MODE_SYNC_TO_HOST);
    // Virtual controls do not have physical contact bounce.
    GB_set_emulate_joypad_bouncing(game,false);
    if(save_size){
        if(!save||save_size!=(size_t)GB_save_battery_size(game)){cgb_close();return -3;}
        GB_load_battery_from_buffer(game,save,save_size);
    }
    for(size_t i=0;i<PIXELS;i++)video[i]=0xffffffffu;
    return 0;
}
int cgb_frame(int keys){
    if(!game)return 0;
    audio_count=0;
    GB_key_mask_t mask=(GB_key_mask_t)(
        ((keys&1)?GB_KEY_A_MASK:0)|((keys&2)?GB_KEY_B_MASK:0)|
        ((keys&4)?GB_KEY_SELECT_MASK:0)|((keys&8)?GB_KEY_START_MASK:0)|
        ((keys&16)?GB_KEY_RIGHT_MASK:0)|((keys&32)?GB_KEY_LEFT_MASK:0)|
        ((keys&64)?GB_KEY_UP_MASK:0)|((keys&128)?GB_KEY_DOWN_MASK:0));
    GB_set_key_mask(game,mask);
    GB_run_frame(game);return 1;
}
const uint32_t *cgb_video(void){return video;}
const int16_t *cgb_audio(void){return audio;}
int cgb_audio_count(void){return audio_count;}
size_t cgb_battery_size(void){return game?(size_t)GB_save_battery_size(game):0;}
int cgb_battery(uint8_t *buffer,size_t size){return game&&size==cgb_battery_size()&&(!size||GB_save_battery_to_buffer(game,buffer,size)==0);}
size_t cgb_state_size(void){
    if(!game)return 0;
    size_t s=GB_get_save_state_size(game);
    return s<=STATE_MAX-sizeof(video)-8?s+sizeof(video)+8:0;
}
int cgb_state(uint8_t *buffer,size_t size){
    if(!buffer||!size||size!=cgb_state_size())return 0;
    memcpy(buffer,"OECGB01",8);
    memcpy(buffer+8,video,sizeof(video));
    GB_save_state_to_buffer(game,buffer+8+sizeof(video));return 1;
}
int cgb_restore(const uint8_t *buffer,size_t size){
    if(!game||!buffer||size<=8+sizeof(video)||size>STATE_MAX||memcmp(buffer,"OECGB01",8))return 0;
    if(GB_load_state_from_buffer(game,buffer+8+sizeof(video),size-8-sizeof(video)))return 0;
    memcpy(video,buffer+8,sizeof(video));audio_count=0;
    GB_set_emulate_joypad_bouncing(game,false);
    GB_set_key_mask(game,0);return 1;
}

#ifdef OPENEMU_TEST
uint8_t cgb_test_read(uint16_t address){return GB_safe_read_memory(game,address);}
#endif
