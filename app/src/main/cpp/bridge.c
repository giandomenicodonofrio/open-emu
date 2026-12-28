#include <jni.h>
#include <setjmp.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "vendor/minigb_apu.h"
static struct minigb_apu_ctx apu;
uint8_t audio_read(uint16_t addr) { return minigb_apu_audio_read(&apu, addr); }
void audio_write(uint16_t addr, uint8_t val) { minigb_apu_audio_write(&apu, addr, val); }
#define ENABLE_SOUND 1
#define PEANUT_GB_12_COLOUR 0
#include "vendor/peanut_gb.h"

static struct gb_s gb;
static uint8_t *rom, *ram;
static size_t rom_size, ram_size;
static jint pixels[160*144];
static audio_sample_t samples[AUDIO_SAMPLES_TOTAL];
static jmp_buf bailout;
static int active;
static const jint palette[] = {0xffe6efba,0xffa7be78,0xff527b5a,0xff193b32};

static uint8_t read_rom(struct gb_s *g, uint_fast32_t a) {
    (void)g; return a < rom_size ? rom[a] : 0xff;
}
static uint8_t read_ram(struct gb_s *g, uint_fast32_t a) {
    (void)g; return a < ram_size ? ram[a] : 0xff;
}
static void write_ram(struct gb_s *g, uint_fast32_t a, uint8_t v) {
    (void)g; if(a < ram_size) ram[a] = v;
}
static void error_cb(struct gb_s *g, enum gb_error_e e, uint16_t a) {
    (void)g; (void)e; (void)a; longjmp(bailout, 1);
}
static void draw_line(struct gb_s *g,const uint8_t *p,uint_fast8_t y) {
    (void)g; if(y>=144) return;
    for(int x=0;x<160;x++) pixels[y*160+x]=palette[p[x]&3];
}
static void close_core(void) {
    active=0; free(rom); free(ram); rom=ram=NULL; rom_size=ram_size=0;
}
#define JNI_FN(name) Java_io_openemu_mobile_MainActivity_##name
JNIEXPORT jint JNICALL JNI_FN(coreOpen)(JNIEnv *env,jclass c,jbyteArray data,jbyteArray save) {
    (void)c; close_core();
    jsize n=(*env)->GetArrayLength(env,data);
    if(n<32768 || n>8*1024*1024 || n%16384) return -1;
    rom=malloc((size_t)n); if(!rom) return -2; rom_size=(size_t)n;
    (*env)->GetByteArrayRegion(env,data,0,n,(jbyte*)rom);
    if((*env)->ExceptionCheck(env)) { close_core(); return -2; }
    // This frontend supports DMG-compatible cartridges only.
    if(rom[0x143]==0xc0 || rom[0x148]>8 || rom_size!=((size_t)32768<<rom[0x148])) {
        close_core(); return -3;
    }
    memset(&gb,0,sizeof(gb)); memset(&apu,0,sizeof(apu));
    minigb_apu_audio_init(&apu);
    if(setjmp(bailout)) { close_core(); return -4; }
    if(gb_init(&gb,read_rom,read_ram,write_ram,error_cb,NULL)!=0 ||
       gb_get_save_size_s(&gb,&ram_size)!=0 || ram_size>131072) {
        close_core(); return -4;
    }
    if(ram_size) {
        ram=calloc(ram_size,1); if(!ram) { close_core(); return -2; }
        if(save && (size_t)(*env)->GetArrayLength(env,save)==ram_size)
            (*env)->GetByteArrayRegion(env,save,0,(jsize)ram_size,(jbyte*)ram);
        if((*env)->ExceptionCheck(env)) { close_core(); return -2; }
    }
    gb_init_lcd(&gb,draw_line);
    for(int i=0;i<160*144;i++) pixels[i]=palette[0];
    active=1; return 0;
}
JNIEXPORT jint JNICALL JNI_FN(coreAudioCount)(JNIEnv *env,jclass c) {
    (void)env; (void)c; return AUDIO_SAMPLES_TOTAL;
}
JNIEXPORT jboolean JNICALL JNI_FN(coreFrame)(JNIEnv *env,jclass c,jint keys,jintArray frame,jshortArray audio) {
    (void)c;
    if(!active || (*env)->GetArrayLength(env,frame)!=160*144 ||
       (*env)->GetArrayLength(env,audio)!=AUDIO_SAMPLES_TOTAL) return JNI_FALSE;
    if(setjmp(bailout)) { active=0; return JNI_FALSE; }
    gb.direct.joypad=(uint8_t)~keys;
    gb_run_frame(&gb);
    minigb_apu_audio_callback(&apu,samples);
    (*env)->SetIntArrayRegion(env,frame,0,160*144,pixels);
    (*env)->SetShortArrayRegion(env,audio,0,AUDIO_SAMPLES_TOTAL,(jshort*)samples);
    return JNI_TRUE;
}
JNIEXPORT jbyteArray JNICALL JNI_FN(coreSave)(JNIEnv *env,jclass c) {
    (void)c;
    jbyteArray out=(*env)->NewByteArray(env,(jsize)ram_size);
    if(out && ram_size) (*env)->SetByteArrayRegion(env,out,0,(jsize)ram_size,(jbyte*)ram);
    return out;
}
JNIEXPORT void JNICALL JNI_FN(coreClose)(JNIEnv *env,jclass c) {
    (void)env; (void)c; close_core();
}
