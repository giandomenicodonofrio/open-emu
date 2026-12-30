// Test fixture only. Never packaged or used as an emulator.
#include "libretro/libretro.h"
#include "openemu_realtime.h"
#include <cassert>
#include <cstring>
#include <cstdlib>
static retro_environment_t env;
static retro_video_refresh_t video;
static retro_audio_sample_t sample;
static retro_audio_sample_batch_t batch;
static retro_input_poll_t poll;
static retro_input_state_t input;
static uint32_t pixels[480*272];
static unsigned calls=0;
extern "C" {
unsigned retro_api_version(){return RETRO_API_VERSION;}
void retro_set_environment(retro_environment_t cb){env=cb;}
void retro_set_video_refresh(retro_video_refresh_t cb){video=cb;}
void retro_set_audio_sample(retro_audio_sample_t cb){sample=cb;}
void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb){batch=cb;}
void retro_set_input_poll(retro_input_poll_t cb){poll=cb;}
void retro_set_input_state(retro_input_state_t cb){input=cb;}
void retro_get_system_info(retro_system_info *i){*i={};i->library_name="PPSSPP";i->need_fullpath=true;}
void retro_get_system_av_info(retro_system_av_info *i){*i={};i->geometry.base_width=480;i->geometry.base_height=272;i->timing.sample_rate=44100;i->timing.fps=60;}
void retro_init(){
    const char *dir=nullptr;assert(env(RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY,&dir)&&dir);
    retro_variable v={"ppsspp_backend",nullptr};assert(env(RETRO_ENVIRONMENT_GET_VARIABLE,&v)&&!strcmp(v.value,"none"));
    const char *test=getenv("OPENEMU_PSP_TEST_MODE");
    v.key="ppsspp_cpu_core";assert(env(RETRO_ENVIRONMENT_GET_VARIABLE,&v)&&!strcmp(v.value,test&&atoi(test)>0?"JIT":"Interpreter"));
    v.key="ppsspp_internal_resolution";assert(env(RETRO_ENVIRONMENT_GET_VARIABLE,&v)&&!strcmp(v.value,"480x272"));
    v.key="ppsspp_frameskip";assert(env(RETRO_ENVIRONMENT_GET_VARIABLE,&v)&&!strcmp(v.value,test?"1":"0"));
    v.key="ppsspp_analog_deadzone";assert(env(RETRO_ENVIRONMENT_GET_VARIABLE,&v)&&!strcmp(v.value,"0.0"));
    v.key="ppsspp_analog_sensitivity";assert(env(RETRO_ENVIRONMENT_GET_VARIABLE,&v)&&!strcmp(v.value,"1.0"));
    v.key="ppsspp_analog_is_circular";assert(env(RETRO_ENVIRONMENT_GET_VARIABLE,&v)&&!strcmp(v.value,"disabled"));
}
void retro_deinit(){}
bool retro_load_game(const retro_game_info *i){calls=0;return i&&i->path;}
void retro_unload_game(){}
void retro_run(){
    poll();
    assert(input(0,RETRO_DEVICE_ANALOG,RETRO_DEVICE_INDEX_ANALOG_LEFT,RETRO_DEVICE_ID_ANALOG_X)==1000);
    assert(input(0,RETRO_DEVICE_ANALOG,RETRO_DEVICE_INDEX_ANALOG_LEFT,RETRO_DEVICE_ID_ANALOG_Y)==-1000);
    assert(input(0,RETRO_DEVICE_JOYPAD,0,RETRO_DEVICE_ID_JOYPAD_B)==0);
    pixels[0]=0x123456;
    if((calls++&1)==0)video(pixels,480,272,480*4);else video(nullptr,480,272,0);
    if(calls==2){retro_system_av_info av={};retro_get_system_av_info(&av);av.timing.fps=30;assert(env(RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO,&av));}
    uint64_t elapsed=calls%2?16683:33366;assert(env(oe_realtime::GUEST_TIME,&elapsed));
    sample(1,2);int16_t a[]={3,4,5,6};assert(batch(a,2)==2);
}
}
