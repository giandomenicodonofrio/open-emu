/* SkyEmu's pinned libretro frontend is built with a private raw RGBA callback.
 * Access its cartridge size helper to avoid writing padded 8 MiB save files.
 * Keep this library isolated from the other three emulator libraries.
 */
#include "nds_adapter.h"
#include <sys/mman.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <unistd.h>
#include <stdarg.h>
#include "nds_pixels.h"
#define OPENEMU_NDS_RAW_VIDEO 1
#include "libretro.c"
#define OE_PIXELS (256*384)
#define OE_AUDIO_CAP 8192
static uint32_t oe_video[OE_PIXELS];
static int16_t oe_audio[OE_AUDIO_CAP];
static int oe_produced,oe_keys,oe_x,oe_y,oe_down;
static bool oe_open,oe_frame_ok;
static const uint8_t *oe_raw;
static void oe_log(enum retro_log_level level,const char* fmt,...){(void)level;(void)fmt;}
static bool oe_env(unsigned cmd,void* data){
    switch(cmd){
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE: ((struct retro_log_callback*)data)->log=oe_log;return true;
        case RETRO_ENVIRONMENT_GET_LANGUAGE: *(unsigned*)data=RETRO_LANGUAGE_ENGLISH;return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE:{
            struct retro_variable* v=data;
            v->value=!strcmp(v->key,"system_core_override")?"Automatic":"OFF";return true;
        }
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY: *(const char**)data=NULL;return true;
        case RETRO_ENVIRONMENT_GET_AUDIO_VIDEO_ENABLE: *(int*)data=3;return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:return *(enum retro_pixel_format*)data==RETRO_PIXEL_FORMAT_XRGB8888;
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
        case RETRO_ENVIRONMENT_SET_MEMORY_MAPS:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL:return true;
        default:return false;
    }
}
static void oe_poll(void){}
static int16_t oe_input(unsigned port,unsigned device,unsigned index,unsigned id){
    if(port||index)return 0;
    if(device==RETRO_DEVICE_POINTER){
        if(id==RETRO_DEVICE_ID_POINTER_PRESSED)return oe_down;
        if(id==RETRO_DEVICE_ID_POINTER_X)return (int16_t)(oe_x*65535/255-32768);
        // SkyEmu v5 expects bottom screen y normalized to the positive half.
        if(id==RETRO_DEVICE_ID_POINTER_Y)return (int16_t)(1+oe_y*32766/191);
        return 0;
    }
    if(device!=RETRO_DEVICE_JOYPAD)return 0;
    switch(id){
        case RETRO_DEVICE_ID_JOYPAD_A:return !!(oe_keys&1);
        case RETRO_DEVICE_ID_JOYPAD_B:return !!(oe_keys&2);
        case RETRO_DEVICE_ID_JOYPAD_SELECT:return !!(oe_keys&4);
        case RETRO_DEVICE_ID_JOYPAD_START:return !!(oe_keys&8);
        case RETRO_DEVICE_ID_JOYPAD_RIGHT:return !!(oe_keys&16);
        case RETRO_DEVICE_ID_JOYPAD_LEFT:return !!(oe_keys&32);
        case RETRO_DEVICE_ID_JOYPAD_UP:return !!(oe_keys&64);
        case RETRO_DEVICE_ID_JOYPAD_DOWN:return !!(oe_keys&128);
        case RETRO_DEVICE_ID_JOYPAD_L:return !!(oe_keys&256);
        case RETRO_DEVICE_ID_JOYPAD_R:return !!(oe_keys&512);
        case RETRO_DEVICE_ID_JOYPAD_X:return !!(oe_keys&1024);
        case RETRO_DEVICE_ID_JOYPAD_Y:return !!(oe_keys&2048);
        default:return 0;
    }
}
static void oe_frame(const void* data,unsigned w,unsigned h,size_t pitch){
    // Only the pinned DS callback can provide this exact contiguous buffer.
    if(data!=scratch.nds.framebuffer_full||w!=256||h!=384||pitch!=w*4)return;
    oe_raw=(const uint8_t*)data;oe_frame_ok=true;
}
static size_t oe_batch(const int16_t* data,size_t frames){
    size_t take=frames>(size_t)(OE_AUDIO_CAP-oe_produced)/2?(size_t)(OE_AUDIO_CAP-oe_produced)/2:frames;
    if(data&&take){memcpy(oe_audio+oe_produced,data,take*2*sizeof(int16_t));oe_produced+=(int)(take*2);}
    return frames;
}
void nds_close(void){
    if(oe_open){retro_unload_game();retro_deinit();}
    oe_open=false;oe_frame_ok=false;oe_raw=NULL;oe_down=oe_keys=oe_produced=0;
}
int nds_open_file(const char* path,const uint8_t* save,size_t n){
    nds_close();
    if(!path||n>sizeof scratch.nds.save_data||(!save&&n))return -1;
    int fd=open(path,O_RDONLY);if(fd<0)return -2;
    struct stat st;if(fstat(fd,&st)||st.st_size<1024||st.st_size>128LL*1024*1024){close(fd);return -2;}
    size_t size=st.st_size;void* data=mmap(NULL,size,PROT_READ,MAP_PRIVATE,fd,0);close(fd);
    if(data==MAP_FAILED)return -2;
    memset(&emu_state,0,sizeof emu_state);
    memset(&scratch.nds,0,sizeof scratch.nds);
    retro_set_environment(oe_env);retro_set_video_refresh(oe_frame);
    retro_set_audio_sample_batch(oe_batch);retro_set_input_poll(oe_poll);retro_set_input_state(oe_input);
    retro_init();
    struct retro_game_info info={.path="game.nds",.data=data,.size=size,.meta=""};
    bool ok=retro_load_game(&info);munmap(data,size);
    if(!ok){retro_unload_game();retro_deinit();return -3;}
    oe_open=true;
    size_t expected=nds_get_save_size(&cores.nds);
    if(expected>sizeof scratch.nds.save_data|| (n&&n!=expected)){nds_close();return -4;}
    if(n)memcpy(scratch.nds.save_data,save,n);
    for(size_t i=0;i<OE_PIXELS;i++)oe_video[i]=0xff000000u;
    return 0;
}
void nds_touch(int x,int y,int down){
    oe_x=x<0?0:x>255?255:x;oe_y=y<0?0:y>191?191:y;oe_down=!!down;
}
int nds_frame(int keys){
    if(!oe_open)return 0;
    oe_keys=keys&4095;oe_produced=0;oe_frame_ok=false;oe_raw=NULL;retro_run();return oe_frame_ok;
}
const uint32_t* nds_video(void){if(oe_raw)oe_nds_argb_copy(oe_video,oe_raw);return oe_video;}
int nds_copy_rgba(void *dst,size_t stride){return oe_open&&oe_frame_ok&&oe_raw&&oe_nds_rgba_copy(dst,stride,oe_raw);}
const int16_t* nds_audio(void){return oe_audio;}
int nds_audio_count(void){return oe_produced;}
size_t nds_battery_size(void){return oe_open?nds_get_save_size(&cores.nds):0;}
const uint8_t* nds_battery(void){return oe_open?scratch.nds.save_data:NULL;}
