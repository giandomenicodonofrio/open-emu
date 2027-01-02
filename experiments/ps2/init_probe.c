#ifdef __ANDROID__
#ifndef _POSIX_C_SOURCE
#define _POSIX_C_SOURCE 200809L
#endif
#endif
#include "init_probe.h"
#include "core_loader.h"
#include <pthread.h>
#include <stdarg.h>
#include <stdatomic.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <stdint.h>
#include <stdlib.h>
#include <time.h>
#include <errno.h>
#ifdef __ANDROID__
#include <android/log.h>
#include "gles_boot.h"
#include <aaudio/AAudio.h>
#include "state_store.h"
#endif

#define OPTION_LIMIT 256
#define VALUE_LIMIT 256
struct option {
    const char *key;
    char value[VALUE_LIMIT];
};
struct frontend {
    const char *system;
    const char *save;
    struct option options[OPTION_LIMIT];
    unsigned count;
    bool boot;
    bool play_hle;
    atomic_bool shutdown;
    unsigned long long audio_frames;
    atomic_uint calls;
    atomic_uint rejected;
};
static struct frontend fe;
static pthread_mutex_t gate = PTHREAD_MUTEX_INITIALIZER;
#ifdef __ANDROID__
static atomic_uint_fast64_t stopped_token,active_token;
static atomic_uint_fast64_t play_phase_token;
static atomic_int play_phase;
int oe_play_phase(uint64_t token){
    return token&&atomic_load(&play_phase_token)==token?atomic_load(&play_phase):0;
}
/* 0 idle, 1 save pending, 2 load pending, 3 busy, 4 saved, 5 loaded, -1 failed.
 * No frontend thread calls the core while retro_run is active. */
static atomic_int state_command;
static atomic_bool state_ready;
int oe_ps2_request_state(uint64_t token,int command) {
    if(!token||atomic_load(&active_token)!=token||!atomic_load(&state_ready)||
       (command!=1&&command!=2))return 0;
    int old=atomic_load(&state_command);
    while(old==0||old==4||old==5||old==-1) {
        if(atomic_compare_exchange_weak(&state_command,&old,command))return 1;
    }
    return 0;
}
int oe_ps2_state_status(uint64_t token) {
    return token&&atomic_load(&active_token)==token?atomic_load(&state_command):-2;
}
static void state_step(struct oe_ps2_core *core,const char *dir) {
    int command=atomic_load(&state_command);
    if(command!=1&&command!=2)return;
    if(!atomic_compare_exchange_strong(&state_command,&command,3))return;
    int ok=command==1?oe_ps2_state_save(core,dir):oe_ps2_state_load(core,dir);
    atomic_store(&state_command,ok?(command==1?4:5):-1);
}
static atomic_uint pad_buttons;
static atomic_int axes[4];
static AAudioStream *audio_stream;
static unsigned long long audio_written;
void oe_ps2_stop(uint64_t token) {
    uint_fast64_t seen=atomic_load(&stopped_token);
    while(seen<token&&!atomic_compare_exchange_weak(&stopped_token,&seen,token)) {}
}
void oe_ps2_input(uint64_t token,unsigned buttons,int lx,int ly,int rx,int ry) {
    if(!token||atomic_load(&active_token)!=token) return;
    atomic_store(&pad_buttons,buttons&0xffffu);
    atomic_store(&axes[0],lx);atomic_store(&axes[1],ly);
    atomic_store(&axes[2],rx);atomic_store(&axes[3],ry);
}
static bool stopped(uint64_t token) { return token&&atomic_load(&stopped_token)>=token; }
static void audio_close(void) {
    if(audio_stream) { AAudioStream_requestStop(audio_stream); AAudioStream_close(audio_stream); audio_stream=NULL; }
}
static void audio_open(int sample_rate) {
    AAudioStreamBuilder *builder=NULL;
    audio_written=0;
    if(AAudio_createStreamBuilder(&builder)!=AAUDIO_OK) return;
    AAudioStreamBuilder_setDirection(builder,AAUDIO_DIRECTION_OUTPUT);
    AAudioStreamBuilder_setFormat(builder,AAUDIO_FORMAT_PCM_I16);
    AAudioStreamBuilder_setChannelCount(builder,2);
    AAudioStreamBuilder_setSampleRate(builder,sample_rate);
    AAudioStreamBuilder_setPerformanceMode(builder,AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    aaudio_result_t result=AAudioStreamBuilder_openStream(builder,&audio_stream);
    AAudioStreamBuilder_delete(builder);
    if(result!=AAUDIO_OK||!audio_stream) { audio_stream=NULL; return; }
    if(AAudioStream_getSampleRate(audio_stream)!=sample_rate||
       AAudioStream_getChannelCount(audio_stream)!=2||
       AAudioStream_getFormat(audio_stream)!=AAUDIO_FORMAT_PCM_I16||
       AAudioStream_requestStart(audio_stream)!=AAUDIO_OK) audio_close();
}
static void audio_push(const int16_t *p,size_t frames) {
    if(!audio_stream||!p||!frames||frames>INT32_MAX) return;
    aaudio_result_t n=AAudioStream_write(audio_stream,p,(int32_t)frames,0);
    if(n>0) audio_written+=(unsigned)n;
}
#endif

static void logger(enum retro_log_level level, const char *format, ...) {
    va_list ap;
    va_start(ap, format);
#ifdef __ANDROID__
    const int priority = level == RETRO_LOG_ERROR ? ANDROID_LOG_ERROR :
        level == RETRO_LOG_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_INFO;
    __android_log_vprint(priority, "OpenEmuPS2", format, ap);
#else
    (void)level;
    vfprintf(stderr, format, ap);
#endif
    va_end(ap);
}

/* Legacy option declarations are core-owned for its loaded lifetime. Only
 * default values are exposed in this diagnostic; no persistent settings. */
static bool options(const struct retro_variable *vars) {
    if (!vars) return false;
    fe.count = 0;
    for (unsigned i = 0; i < OPTION_LIMIT; ++i) {
        if (!vars[i].key) return true;
        if (!vars[i].value) break;
        const char *value = strchr(vars[i].value, ';');
        if (!value) break;
        ++value;
        while (*value == ' ') ++value;
        const size_t n = strcspn(value, "|");
        if (!n || n >= VALUE_LIMIT) break;
        fe.options[i].key = vars[i].key;
        memcpy(fe.options[i].value, value, n);
        fe.options[i].value[n] = 0;
        ++fe.count;
    }
    fe.count = 0;
    return false;
}

static bool environment(unsigned cmd, void *data) {
    atomic_fetch_add_explicit(&fe.calls, 1, memory_order_relaxed);
#ifdef __ANDROID__
    if (fe.boot) {
        switch(cmd) {
            case RETRO_ENVIRONMENT_SHUTDOWN: atomic_store(&fe.shutdown,true); return true;
            case RETRO_ENVIRONMENT_SET_HW_SHARED_CONTEXT: return true;
            case RETRO_ENVIRONMENT_SET_HW_RENDER: return oe_ps2_gl_negotiate(data);
            case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
                return data && *(const enum retro_pixel_format *)data == RETRO_PIXEL_FORMAT_XRGB8888;
            case RETRO_ENVIRONMENT_SET_GEOMETRY:
            case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO: return data != NULL;
            case RETRO_ENVIRONMENT_SET_MESSAGE:
                if(data && ((const struct retro_message *)data)->msg)
                    logger(RETRO_LOG_INFO,"%s",((const struct retro_message *)data)->msg);
                return data != NULL;
            default: break;
        }
    }
#endif
    if (data) switch (cmd) {
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
            *(const char **)data = fe.system; return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
            *(const char **)data = fe.save; return true;
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            ((struct retro_log_callback *)data)->log = logger; return true;
        case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
            *(unsigned *)data = 0; return true;
        case RETRO_ENVIRONMENT_SET_VARIABLES:
            if (options(data)) return true;
            break;
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            struct retro_variable *v = data;
            v->value = NULL;
            for (unsigned i = 0; v->key && i < fe.count; ++i) {
                if (!strcmp(v->key, fe.options[i].key)) {
                    v->value = fe.options[i].value;
                    if(fe.boot && !strcmp(v->key,"armsx2_renderer")) v->value="OpenGL";
                    if(fe.boot && !strcmp(v->key,"armsx2_upscale")) v->value="1x";
                    if(fe.play_hle && !strcmp(v->key,"play_res_multi")) v->value="1x";
                    return true;
                }
            }
            break;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
            *(bool *)data = false; return true;
        case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
            return true;
        default: break;
    }
    /* Unsupported capabilities are refused rather than pretending to implement them. */
    atomic_fetch_add_explicit(&fe.rejected, 1, memory_order_relaxed);
    return false;
}
static void video(const void *p, unsigned w, unsigned h, size_t pitch) {
    (void)p; (void)w; (void)h; (void)pitch;
#ifdef __ANDROID__
    if(fe.boot) oe_ps2_gl_video(p,w,h);
#endif
}
static void audio(int16_t l,int16_t r) {
    (void)l;(void)r;
    if(fe.boot) ++fe.audio_frames;
#ifdef __ANDROID__
    const int16_t pair[2]={l,r};
    audio_push(pair,1);
#endif
}
static size_t audio_batch(const int16_t *p,size_t frames) {
    (void)p;
    if(fe.boot) fe.audio_frames+=frames;
#ifdef __ANDROID__
    audio_push(p,frames);
#endif
    return frames;
}
static void poll(void) {}
static int16_t input(unsigned port, unsigned device, unsigned index, unsigned id) {
    (void)port; (void)device; (void)index; (void)id;
#ifdef __ANDROID__
    if(port==0 && atomic_load(&active_token)) {
        if(device==RETRO_DEVICE_JOYPAD && id<16) return (atomic_load(&pad_buttons)&(1u<<id))?1:0;
        if(device==RETRO_DEVICE_ANALOG && index<2 && id<2) return (int16_t)atomic_load(&axes[index*2+id]);
    }
#endif
    return 0;
}
static bool directory(const char *path) {
    struct stat st;
    return path && path[0] == '/' && !stat(path, &st) && S_ISDIR(st.st_mode);
}
static int run_probe(const char *library, const char *system, const char *save,
                     const char *game, unsigned budget, void *window, uint64_t token, char *result, size_t size) {
    if (!result || !size) return 1;
    if (!directory(system) || !directory(save)) {
        snprintf(result, size, "System/save paths must be existing absolute directories");
        return 1;
    }
    if (pthread_mutex_trylock(&gate)) {
        snprintf(result, size, "PS2 diagnostic already running");
        return 1;
    }
    struct oe_ps2_core core = {0};
    int status = oe_ps2_open(&core, library, result, size);
    if (status) goto done;
    fe.boot = game != NULL;
#ifndef __ANDROID__
    (void)budget;(void)window;(void)token;
    if(fe.boot) { snprintf(result,size,"Boot probe requires Android"); status=1; goto close; }
#else
    if(stopped(token)){snprintf(result,size,"Session cancelled");goto close;}
    if(fe.boot && !oe_ps2_gl_open(window,result,size)) { status=1; goto close; }
    if(token) {
        atomic_store(&pad_buttons,0);
        for(unsigned i=0;i<4;i++)atomic_store(&axes[i],0);
        atomic_store(&state_ready,false);
        atomic_store(&state_command,0);
        atomic_store(&active_token,token);
    }
#endif
    fe.system = system;
    fe.save = save;
    fe.count = 0;
    atomic_store(&fe.shutdown,false);
    fe.audio_frames=0;
    atomic_store(&fe.calls, 0);
    atomic_store(&fe.rejected, 0);
    core.retro_set_environment(environment);
    core.retro_set_video_refresh(video);
    core.retro_set_audio_sample(audio);
    core.retro_set_audio_sample_batch(audio_batch);
    core.retro_set_input_poll(poll);
    core.retro_set_input_state(input);
    core.retro_init();
#ifdef __ANDROID__
    if(fe.boot) {
        struct retro_game_info info={0};
        info.path=game;
        bool loaded=core.retro_load_game(&info);
        if(!loaded) { snprintf(result,size,"retro_load_game failed; see OpenEmuPS2 log"); status=1; }
        else if(!oe_ps2_gl_accepted()) {
            snprintf(result,size,"No compatible GLES hardware context negotiated"); status=1;
        } else {
            oe_ps2_gl_reset();
            core.retro_set_controller_port_device(0,RETRO_DEVICE_JOYPAD);
            if(token) audio_open(48000);
            unsigned runs=0;
            while((token||runs<budget)&&!stopped(token)&&!atomic_load(&fe.shutdown)&&!oe_ps2_gl_failed()) {
                core.retro_run(); ++runs;
                if(token&&oe_ps2_gl_frames()&&!atomic_load(&fe.shutdown)&&!stopped(token)) {
                    atomic_store(&state_ready,true);
                    state_step(&core,save);
                }
                if(token&&runs>=600&&!oe_ps2_gl_frames())break;
            }
            unsigned frames=oe_ps2_gl_frames();
            status=stopped(token)?0:((frames==0||oe_ps2_gl_failed()||atomic_load(&fe.shutdown))?1:0);
            snprintf(result,size,"GLES %s | retro_run=%u | hardware frames=%u | audio received=%llu | audio played=%llu | shutdown=%d",
                stopped(token)?"STOPPED":(status?"FAILED":"PASS"),runs,frames,fe.audio_frames,token?audio_written:0ULL,(int)atomic_load(&fe.shutdown));
            atomic_store(&state_ready,false);
            audio_close();
        }
        if(loaded) {
            core.retro_unload_game();
            oe_ps2_gl_destroy();
        }
        core.retro_deinit();
        goto close;
    }
#endif
    core.retro_deinit();
    snprintf(result, size,
             "ARMSX2 %.100s | API %u | init/deinit returned | options=%u | environment=%u | declined=%u | no guest execution",
             core.info.library_version, core.retro_api_version(), fe.count,
             atomic_load(&fe.calls), atomic_load(&fe.rejected));
close:
    oe_ps2_close(&core);
#ifdef __ANDROID__
    if(fe.boot) oe_ps2_gl_close();
    if(token){atomic_store(&state_ready,false);atomic_store(&active_token,0);}
#endif
    fe.boot=false;
    fe.system = NULL;
    fe.save = NULL;
    fe.count = 0;
    memset(fe.options, 0, sizeof(fe.options));
done:
    pthread_mutex_unlock(&gate);
    return status;
}

int oe_ps2_init_probe(const char *library,const char *system,const char *save,char *result,size_t size) {
    return run_probe(library,system,save,NULL,0,NULL,0,result,size);
}
int oe_ps2_boot_probe(const char *library,const char *system,const char *save,const char *game,
                      unsigned budget,char *result,size_t size) {
    if(!result||!size) return 1;
    struct stat st;
    if(!game||game[0]!='/'||stat(game,&st)||!S_ISREG(st.st_mode)||!budget||budget>1800) {
        snprintf(result,size,"Expected absolute readable disc path and 1–1800 frames"); return 1;
    }
    const char *ext=strrchr(game,'.');
    if(!ext||(strcmp(ext,".iso")&&strcmp(ext,".chd"))) {
        snprintf(result,size,"Expected .iso or .chd disc image"); return 1;
    }
    return run_probe(library,system,save,game,budget,NULL,0,result,size);
}

#ifdef __ANDROID__
int oe_ps2_play(const char *library,const char *system,const char *save,const char *game,
                ANativeWindow *window,uint64_t token,char *result,size_t size) {
    if(!window||!token||!game||game[0]!='/') {
        if(result&&size)snprintf(result,size,"Invalid Android player arguments");
        return 1;
    }
    return run_probe(library,system,save,game,0,window,token,result,size);
}
#endif

#ifdef __ANDROID__
/* Isolated, bounded-call HLE boot gate. Never use ARMSX2 firmware/resources,
 * state or memory cards. Play! obtains Android personal data via EXTERNAL_STORAGE
 * at retro_init; scope the environment override to this serialized PS2 process.
 * A blocking upstream retro_run/deinit is not a wall-clock bounded operation. */
/* Monotonic nominal frame deadlines. Drop accumulated debt after a stall,
 * rather than running a burst of frames. Stop is sampled while waiting. */
static int64_t play_now_ns(void){
    struct timespec ts;
    if(clock_gettime(CLOCK_MONOTONIC,&ts))return -1;
    return (int64_t)ts.tv_sec*1000000000LL+ts.tv_nsec;
}
static void play_pace(int64_t *deadline,int64_t period,uint64_t token){
    int64_t now=play_now_ns();
    if(now<0){*deadline=0;return;}
    if(*deadline<=0)*deadline=now;
    *deadline+=period;
    if(now>*deadline+period){*deadline=now;return;}
    while(now<*deadline&&!stopped(token)){
        int64_t delay=*deadline-now;
        if(delay>5000000LL)delay=5000000LL;
        struct timespec wait={.tv_sec=0,.tv_nsec=(long)delay};
        if(nanosleep(&wait,NULL)&&errno!=EINTR)break;
        now=play_now_ns();if(now<0)break;
    }
}
static int run_play(const char *library,const char *private_root,const char *game,
                    unsigned budget,ANativeWindow *window,uint64_t token,char *result,size_t size) {
    if(!result||!size)return 1;
    struct stat st;
    const char *ext=game?strrchr(game,'.'):NULL;
    if(!directory(private_root)||!game||game[0]!='/'||stat(game,&st)||!S_ISREG(st.st_mode)||
       !ext||(strcmp(ext,".iso")&&strcmp(ext,".chd"))||
       (token?(!window||budget!=0):(window||budget<1||budget>600))){
        snprintf(result,size,"Expected private Play! directory, ISO/CHD and bounded boot budget");return 1;
    }
    if(pthread_mutex_trylock(&gate)){snprintf(result,size,"PS2 diagnostic already running");return 1;}
    atomic_store(&play_phase,1);atomic_store(&play_phase_token,token);
    struct oe_ps2_core core={0};
    int status=1;
    const char *previous=getenv("EXTERNAL_STORAGE");
    char *old=previous?strdup(previous):NULL;
    bool changed=false,initialized=false,loaded=false;
    unsigned runs=0,frames=0;
    bool started_audio=false;
    if(stopped(token)){snprintf(result,size,"Play! session cancelled");status=0;goto done_play;}
    if(previous&&!old){snprintf(result,size,"Cannot preserve storage environment");goto done_play;}
    if(setenv("EXTERNAL_STORAGE",private_root,1)){snprintf(result,size,"Cannot configure Play! storage");goto done_play;}
    changed=true;
    if(oe_ps2_open_kind(&core,library,OE_PS2_PLAY,result,size))goto done_play;
    atomic_store(&play_phase,2);
    if(!oe_ps2_gl_open_play(window,result,size))goto done_play;
    fe.boot=true;fe.play_hle=true;fe.system=private_root;fe.save=private_root;fe.count=0;fe.audio_frames=0;
    atomic_store(&fe.shutdown,false);atomic_store(&fe.calls,0);atomic_store(&fe.rejected,0);
    atomic_store(&state_ready,false);atomic_store(&state_command,0);
    atomic_store(&pad_buttons,0);
    for(unsigned i=0;i<4;i++)atomic_store(&axes[i],0);
    atomic_store(&active_token,token);
    audio_written=0;
    core.retro_set_environment(environment);
    core.retro_set_video_refresh(video);
    core.retro_set_audio_sample(audio);
    core.retro_set_audio_sample_batch(audio_batch);
    core.retro_set_input_poll(poll);
    core.retro_set_input_state(input);
    atomic_store(&play_phase,3);
    core.retro_init();initialized=true;
    atomic_store(&play_phase,4);
    struct retro_game_info info={0};info.path=game;
    loaded=core.retro_load_game(&info);
    if(!loaded){snprintf(result,size,"Play! rejected disc");goto done_play;}
    if(!oe_ps2_gl_accepted()){snprintf(result,size,"Play! GLES 3.2 depth context not accepted");goto done_play;}
    atomic_store(&play_phase,5);
    oe_ps2_gl_reset();
    core.retro_set_controller_port_device(0,RETRO_DEVICE_JOYPAD);
    struct retro_system_av_info av={0};
    core.retro_get_system_av_info(&av);
    if(!(av.timing.fps>=30.0&&av.timing.fps<=120.0)||av.timing.sample_rate!=44100.0){
        snprintf(result,size,"Unexpected Play! AV contract");goto done_play;
    }
    int64_t period=(int64_t)(1000000000.0/av.timing.fps),deadline=play_now_ns();
    if(token&&deadline<0){snprintf(result,size,"Play! monotonic clock unavailable");goto done_play;}
    if(token&&!stopped(token)){audio_open(44100);started_audio=audio_stream!=NULL;}
    atomic_store(&play_phase,6);
    while((token||(runs<budget&&oe_ps2_gl_frames()<3))&&!stopped(token)&&
          !atomic_load(&fe.shutdown)&&!oe_ps2_gl_failed()){
        core.retro_run();++runs;
        if(oe_ps2_gl_frames())atomic_store(&play_phase,7);
        if(token&&runs>=600&&!oe_ps2_gl_frames())break;
        if(token)play_pace(&deadline,period,token);
    }
    frames=oe_ps2_gl_frames();
    status=stopped(token)?0:((frames<(token?1u:3u)||oe_ps2_gl_failed()||atomic_load(&fe.shutdown))?1:0);
    snprintf(result,size,"Play! HLE %s | BIOS not loaded | retro_run=%u | hardware frames=%u | audio received=%llu | audio played=%llu | audio=%s",
        stopped(token)?"STOPPED":status?"FAILED":"PASS",runs,frames,fe.audio_frames,audio_written,
        token?(started_audio?"44.1 kHz":"unavailable"):"discarded");
done_play:
    atomic_store(&play_phase,8);
    atomic_store(&active_token,0);atomic_store(&state_ready,false);
    audio_close();
    if(loaded){core.retro_unload_game();oe_ps2_gl_destroy();}
    // Upstream Play! destroys its GS from retro_deinit; keep EGL current until it returns.
    if(initialized)core.retro_deinit();
    oe_ps2_close(&core);
    oe_ps2_gl_close();
    fe.boot=false;fe.play_hle=false;fe.system=NULL;fe.save=NULL;fe.count=0;
    memset(fe.options,0,sizeof(fe.options));
    if(changed){
        int restored=old?setenv("EXTERNAL_STORAGE",old,1):unsetenv("EXTERNAL_STORAGE");
        if(restored){snprintf(result,size,"Failed to restore storage environment; restart PS2 process");status=1;}
    }
    free(old);
    atomic_store(&play_phase_token,0);
    pthread_mutex_unlock(&gate);
    return status;
}
int oe_play_boot_probe(const char *library,const char *private_root,const char *game,
                       unsigned budget,char *result,size_t size) {
    return run_play(library,private_root,game,budget,NULL,0,result,size);
}
int oe_play_session(const char *library,const char *private_root,const char *game,
                    ANativeWindow *window,uint64_t token,char *result,size_t size) {
    if(!token||!window){if(result&&size)snprintf(result,size,"Missing Play! surface or token");return 1;}
    return run_play(library,private_root,game,0,window,token,result,size);
}
#endif
