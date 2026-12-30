#include "psp_bridge.h"
#include "libretro/libretro.h"
#include <dlfcn.h>
#include <cstdio>
#include <cstdarg>
#include <cstring>
#include <string>
#include <algorithm>
#include <thread>
#include <mutex>
#include <atomic>
#include <cmath>
#include "psp_egl.h"
#include "openemu_realtime.h"
#include "psp_resolution.h"
#include "psp_vk_policy.h"
#include "psp_vulkan.h"

namespace {
constexpr unsigned W=480,H=272;
constexpr size_t AUDIO=16384;
struct Core {
    decltype(&retro_api_version) version=nullptr;
    decltype(&retro_set_environment) environment=nullptr;
    decltype(&retro_set_video_refresh) video=nullptr;
    decltype(&retro_set_audio_sample) sample=nullptr;
    decltype(&retro_set_audio_sample_batch) batch=nullptr;
    decltype(&retro_set_input_poll) poll=nullptr;
    decltype(&retro_set_input_state) input=nullptr;
    decltype(&retro_init) init=nullptr;
    decltype(&retro_deinit) deinit=nullptr;
    decltype(&retro_get_system_info) info=nullptr;
    decltype(&retro_get_system_av_info) av=nullptr;
    decltype(&retro_load_game) load=nullptr;
    decltype(&retro_unload_game) unload=nullptr;
    decltype(&retro_run) run=nullptr;
} core;
void *handle=nullptr;
bool initialized=false,attempted=false,loaded=false;
std::atomic<bool> shutdown_requested{false},video_started{false};
int requested_mode=0,actual_mode=0,frame_skip=0,requested_scale=1,actual_scale=1;
uint64_t period=16683333;
std::atomic<uint64_t> guest_elapsed{0};
const char *skip_value(){return frame_skip==2?"2":frame_skip==1?"1":"0";}
bool timing(const retro_system_av_info *av){
    if(!av||!oe_resolution::matches(av->geometry.base_width,av->geometry.base_height,actual_scale)||!std::isfinite(av->timing.fps)||av->timing.fps<15||av->timing.fps>120||std::abs(av->timing.sample_rate-44100.0)>1)return false;
    period=static_cast<uint64_t>(1e9/av->timing.fps);return true;
}
std::thread::id owner;
std::string sys,save,path;
uint32_t pixels[W*H];
int16_t audio[AUDIO];
size_t samples=0;
uint64_t frames=0;
bool direct_frame=false;
unsigned calls=0;
std::mutex trace_mutex;
std::string trace_path;
size_t trace_bytes=0;
constexpr size_t TRACE_LIMIT=128*1024;
void trace(const char *line){
    std::lock_guard<std::mutex> guard(trace_mutex);
    if(trace_path.empty()||trace_bytes>=TRACE_LIMIT||!line)return;
    FILE *f=fopen(trace_path.c_str(),"a");if(!f)return;
    size_t n=std::min(strlen(line),TRACE_LIMIT-trace_bytes);
    trace_bytes+=fwrite(line,1,n,f);if(trace_bytes<TRACE_LIMIT){fputc('\n',f);++trace_bytes;}
    fclose(f);
}
uint16_t keys=0;
int16_t ax=0,ay=0;
bool same_thread(){return handle&&owner==std::this_thread::get_id();}
template<class T> bool symbol(T &out,const char *name){
    out=reinterpret_cast<T>(dlsym(handle,name));return out!=nullptr;
}
void log_message(retro_log_level level,const char *fmt,...){
    if(video_started.load(std::memory_order_relaxed)&&level<RETRO_LOG_WARN)return;
    char buffer[2048];va_list ap;va_start(ap,fmt);vsnprintf(buffer,sizeof buffer,fmt,ap);va_end(ap);
    trace(buffer);fprintf(stderr,"%s",buffer);
}
bool env(unsigned cmd,void *data){
    switch(cmd){
    case oe_realtime::GUEST_TIME:
        if(data){uint64_t delta=*static_cast<const uint64_t*>(data);if(delta>0&&delta<=2000000){guest_elapsed.fetch_add(delta,std::memory_order_relaxed);return true;}}
        return false;
    case RETRO_ENVIRONMENT_SHUTDOWN:shutdown_requested=true;return true;
    case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:if(data){static_cast<retro_log_callback*>(data)->log=log_message;return true;}return false;
    case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:if(data){*static_cast<const char**>(data)=sys.c_str();return true;}return false;
    case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:if(data){*static_cast<const char**>(data)=save.c_str();return true;}return false;
    case RETRO_ENVIRONMENT_GET_PREFERRED_HW_RENDER:if(data){*static_cast<retro_hw_context_type*>(data)=actual_mode==3?RETRO_HW_CONTEXT_VULKAN:actual_mode==2?RETRO_HW_CONTEXT_OPENGLES3:RETRO_HW_CONTEXT_NONE;return true;}return false;
    case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO:return timing(static_cast<const retro_system_av_info*>(data));
    case RETRO_ENVIRONMENT_GET_FASTFORWARDING:if(data){*static_cast<bool*>(data)=false;return true;}return false;
    case RETRO_ENVIRONMENT_SET_HW_RENDER:
#ifdef __ANDROID__
        if(actual_mode==3)return oe_vk::session&&oe_vk::session->accept_hw(data);
        if(actual_mode==2&&oe_gl::negotiate(data))return true;
        if(actual_mode==2){actual_mode=1;actual_scale=1;}
#endif
        return false;
#ifdef __ANDROID__
    case RETRO_ENVIRONMENT_SET_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE:
        return actual_mode==3&&oe_vk::session&&oe_vk::session->accept_negotiation(data);
    case RETRO_ENVIRONMENT_GET_HW_RENDER_INTERFACE:
        if(actual_mode==3&&oe_vk::session&&oe_vk::session->iface.device&&data){
            *static_cast<const retro_hw_render_interface**>(data)=reinterpret_cast<const retro_hw_render_interface*>(&oe_vk::session->iface);return true;
        }
        return false;
#endif
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:return data&&*static_cast<retro_pixel_format*>(data)==RETRO_PIXEL_FORMAT_XRGB8888;
    case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:if(data){*static_cast<bool*>(data)=false;return true;}return false;
    case RETRO_ENVIRONMENT_GET_VARIABLE:{
        if(!data)return false;
        auto *v=static_cast<retro_variable*>(data);v->value=nullptr;
        if(!v->key)return false;
        if(!strcmp(v->key,"ppsspp_backend"))v->value=actual_mode==3?"vulkan":actual_mode==2?"opengl":"none";
        else if(!strcmp(v->key,"ppsspp_cpu_core"))v->value=actual_mode>0?"JIT":"Interpreter";
        else if(!strcmp(v->key,"ppsspp_internal_resolution"))v->value=oe_resolution::option(actual_scale);
        else if(!strcmp(v->key,"ppsspp_software_rendering"))v->value=actual_mode>=2?"disabled":"enabled";
        else if(!strcmp(v->key,"ppsspp_fast_memory"))v->value="disabled";
        else if(!strcmp(v->key,"ppsspp_locked_cpu_speed"))v->value="0";
        // Java maps the stick once, including radial dead zone and response.
        else if(!strcmp(v->key,"ppsspp_analog_deadzone"))v->value="0.0";
        else if(!strcmp(v->key,"ppsspp_analog_sensitivity"))v->value="1.0";
        else if(!strcmp(v->key,"ppsspp_analog_is_circular"))v->value="disabled";
        else if(!strcmp(v->key,"ppsspp_frameskip"))v->value=skip_value();
        else if(!strcmp(v->key,"ppsspp_frameskiptype"))v->value="Number of frames";
        else if(!strcmp(v->key,"ppsspp_auto_frameskip"))v->value="disabled";
        else if(!strcmp(v->key,"ppsspp_frame_duplication"))v->value="disabled";
        else if(!strcmp(v->key,"ppsspp_detect_vsync_swap_interval"))v->value="disabled";
        else if(!strcmp(v->key,"ppsspp_inflight_frames"))v->value="Up to 1";
        else if(!strcmp(v->key,"ppsspp_cropto16x9"))v->value="disabled";
        return v->value!=nullptr;
    }
    case RETRO_ENVIRONMENT_GET_CAN_DUPE:if(data){*static_cast<bool*>(data)=true;return true;}return false;
    case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS:return true;
    case RETRO_ENVIRONMENT_GET_LANGUAGE:if(data){*static_cast<unsigned*>(data)=RETRO_LANGUAGE_ENGLISH;return true;}return false;
    case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
    case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:return true;
    default:return false; // Never advertise GPU or VFS capabilities we do not implement.
    }
}
void video(const void *data,unsigned w,unsigned h,size_t pitch){
    if(!data)return;
    if(data==RETRO_HW_FRAME_BUFFER_VALID){if(!oe_resolution::matches(w,h,actual_scale))return;}
    else if(w!=W||h!=H)return;
    if(data==RETRO_HW_FRAME_BUFFER_VALID){
#ifdef __ANDROID__
        if(actual_mode==3){direct_frame=oe_vk::session&&oe_vk::session->present(w,h);if(!direct_frame)return;}
        else{direct_frame=oe_gl::present(w,h);if(!direct_frame&&!oe_gl::read(pixels,w,h))return;}
#else
        return;
#endif
    }else{
        direct_frame=false;
        if(pitch<W*4)return;
        for(unsigned y=0;y<H;y++){
            auto *row=static_cast<const uint8_t*>(data)+y*pitch;
            for(unsigned x=0;x<W;x++){uint32_t v;memcpy(&v,row+x*4,4);pixels[y*W+x]=v|0xff000000u;}
        }
    }
    if(frames==0){trace("First valid PSP video frame");video_started.store(true,std::memory_order_relaxed);}
    ++frames;
}
void sample(int16_t l,int16_t r){if(samples+2<=AUDIO){audio[samples++]=l;audio[samples++]=r;}}
size_t batch(const int16_t *data,size_t count){
    if(!data)return 0;
    size_t take=std::min(count,(AUDIO-samples)/2);
    memcpy(audio+samples,data,take*2*sizeof(int16_t));samples+=take*2;
    return count; // bounded queue: drop excess rather than stall the core.
}
void poll(){}
int16_t input(unsigned port,unsigned device,unsigned index,unsigned id){
    if(port)return 0;
    if(device==RETRO_DEVICE_ANALOG&&index==RETRO_DEVICE_INDEX_ANALOG_LEFT){
        if(id==RETRO_DEVICE_ID_ANALOG_X)return ax;
        if(id==RETRO_DEVICE_ID_ANALOG_Y)return ay;
    }
    if(device!=RETRO_DEVICE_JOYPAD||index)return 0;
    const unsigned mapping[]={RETRO_DEVICE_ID_JOYPAD_A,RETRO_DEVICE_ID_JOYPAD_B,RETRO_DEVICE_ID_JOYPAD_SELECT,
        RETRO_DEVICE_ID_JOYPAD_START,RETRO_DEVICE_ID_JOYPAD_RIGHT,RETRO_DEVICE_ID_JOYPAD_LEFT,
        RETRO_DEVICE_ID_JOYPAD_UP,RETRO_DEVICE_ID_JOYPAD_DOWN,RETRO_DEVICE_ID_JOYPAD_L,RETRO_DEVICE_ID_JOYPAD_R,
        RETRO_DEVICE_ID_JOYPAD_X,RETRO_DEVICE_ID_JOYPAD_Y};
    uint16_t mask=0;for(unsigned i=0;i<12;i++)if(keys&(1u<<i))mask|=1u<<mapping[i];
    if(id==RETRO_DEVICE_ID_JOYPAD_MASK)return static_cast<int16_t>(mask);
    return id<16&&((mask>>id)&1);
}
}
void oe_psp_set_trace(const char *path){
    std::lock_guard<std::mutex> guard(trace_mutex);trace_path=path?path:"";trace_bytes=0;
    if(!trace_path.empty()){FILE *f=fopen(trace_path.c_str(),"w");if(f)fclose(f);}
}
void oe_psp_configure(int mode,int skip){if(!handle){requested_mode=std::max(0,std::min(3,mode));frame_skip=std::max(0,std::min(2,skip));}}
void oe_psp_configure_scale(int scale){if(!handle)requested_scale=oe_resolution::clamp(scale);}
int oe_psp_actual_scale(){return actual_scale;}
int oe_psp_actual_mode(){return actual_mode;}
uint64_t oe_psp_period(){return period;}
uint64_t oe_psp_guest_time_us(){return guest_elapsed.load(std::memory_order_relaxed);}
int oe_psp_attach(const char *library,const char *system_dir,const char *save_dir){
    if(handle||!library||!system_dir||!save_dir)return -1;
    actual_mode=requested_mode;
#ifdef __ANDROID__
    if(actual_mode==3&&!oe_vk::begin()){trace("Vulkan preflight failed: OpenGL fallback");actual_mode=2;}
#else
    if(actual_mode==3)actual_mode=2;
#endif
    actual_scale=oe_resolution::effective(actual_mode,requested_scale);period=16683333;video_started=false;guest_elapsed=0;
    if(actual_mode==2){
#ifdef __ANDROID__
        if(!oe_gl::open(oe_resolution::width(actual_scale),oe_resolution::height(actual_scale))){
            if(actual_scale>1){actual_scale=1;trace("High-resolution EGL allocation failed: retrying 1x");}
            else actual_mode=1;
            if(actual_mode==2&&!oe_gl::open(W,H))actual_mode=1;
            if(actual_mode==1){actual_scale=1;trace("GLES3 unavailable: software + JIT");}
        }
#else
        actual_mode=1;actual_scale=1;
#endif
    }
    trace(actual_mode==3?"Vulkan + JIT (experimental)":actual_mode==2?"OpenGL ES + JIT":actual_mode==1?"Software + JIT":"Software + Interpreter");
    trace(oe_resolution::option(actual_scale));
    trace("dlopen PPSSPP");owner=std::this_thread::get_id();handle=dlopen(library,RTLD_NOW|RTLD_LOCAL);
    if(!handle){const char *err=dlerror();trace(err?err:"dlopen failed");
#ifdef __ANDROID__
        oe_gl::close();oe_vk::close();
#endif
        return -2;
    }
#define LOAD(member,name) if(!symbol(core.member,#name)){oe_psp_close();return -3;}
    LOAD(version,retro_api_version);LOAD(environment,retro_set_environment);LOAD(video,retro_set_video_refresh);
    LOAD(sample,retro_set_audio_sample);LOAD(batch,retro_set_audio_sample_batch);LOAD(poll,retro_set_input_poll);
    LOAD(input,retro_set_input_state);LOAD(init,retro_init);LOAD(deinit,retro_deinit);
    LOAD(info,retro_get_system_info);LOAD(av,retro_get_system_av_info);LOAD(load,retro_load_game);LOAD(unload,retro_unload_game);LOAD(run,retro_run);
#undef LOAD
    if(core.version()!=RETRO_API_VERSION){oe_psp_close();return -4;}
    retro_system_info info={};core.info(&info);
    if(!info.library_name||strcmp(info.library_name,"PPSSPP")||!info.need_fullpath){oe_psp_close();return -5;}
    sys=system_dir;save=save_dir;shutdown_requested=false;
    trace("Registering libretro callbacks");core.environment(env);core.video(video);core.sample(sample);core.batch(batch);core.poll(poll);core.input(input);
    trace("retro_init begin");core.init();initialized=true;trace("retro_init complete");
    return 0;
}
int oe_psp_open(const char *game_path){
    if(!same_thread()||!initialized||attempted||!game_path||!*game_path)return -1;
    path=game_path;retro_game_info info={};info.path=path.c_str();
    std::fill(pixels,pixels+W*H,0xff000000u);frames=0;keys=0;ax=ay=0;
    calls=0;guest_elapsed=0;direct_frame=false;trace("retro_load_game begin");attempted=true;loaded=core.load(&info);trace(loaded?"retro_load_game accepted":"retro_load_game failed");
    if(loaded){
        retro_system_av_info av={};core.av(&av);if(!timing(&av))return -6;
#ifdef __ANDROID__
        if(actual_mode==3){
            trace("Negotiating PPSSPP Vulkan device and swapchain");
            if(!oe_vk::session||!oe_vk::session->initialize()){if(oe_vk::session)trace(oe_vk::session->error);return -9;}
            trace("Vulkan v5 interface and context reset completed");
        }
        if(actual_mode==2){
            if(!oe_gl::accepted){actual_mode=1;actual_scale=1;trace("Core did not negotiate hardware rendering");}
            else{trace("Initializing GLES context");if(!oe_gl::reset())return -7;trace("GLES context ready");}
        }
#endif
    }
    return loaded?0:-2;
}
int oe_psp_frame(uint16_t buttons,int16_t analog_x,int16_t analog_y){
    if(!same_thread()||!loaded||shutdown_requested)return -1;
    keys=buttons&4095;ax=std::max<int>(-32767,analog_x);ay=std::max<int>(-32767,analog_y);samples=0;
    if(calls<3){trace("retro_run begin");}
    core.run();
#ifdef __ANDROID__
    if(oe_gl::context_lost)return -8;
    if(actual_mode==3&&(!oe_vk::session||oe_vk::session->failed)){if(oe_vk::session)trace(oe_vk::session->error);return -9;}
#endif
    if(calls<3){trace("retro_run complete");++calls;}
    return shutdown_requested?-2:0;
}
int oe_psp_direct_frame(){return direct_frame?1:0;}
#ifdef __ANDROID__
void oe_psp_set_window(void *window){oe_gl::set_window(static_cast<ANativeWindow*>(window));}
void oe_psp_set_initial_window(void *window){oe_vk::set_window(static_cast<ANativeWindow*>(window));}
#endif
const uint32_t *oe_psp_pixels(){return pixels;}
const int16_t *oe_psp_audio(){return audio;}
size_t oe_psp_audio_samples(){return samples;}
uint64_t oe_psp_video_frames(){return frames;}
void oe_psp_close(){
    if(!same_thread())return;
    trace("Closing PSP core");if(loaded)core.unload();
    if(initialized)core.deinit();
    #ifdef __ANDROID__
    oe_vk::close();oe_gl::close();
#endif
    dlclose(handle);handle=nullptr;core=Core{};initialized=attempted=loaded=false;shutdown_requested=false;
    samples=0;frames=0;keys=0;ax=ay=0;sys.clear();save.clear();path.clear();trace("Core closed");
}
