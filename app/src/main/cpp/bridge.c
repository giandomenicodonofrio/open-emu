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
/* Private, versioned snapshots. Never accept these from external files.
 * The layout is native-ABI-specific; bump magic if core/layout changes.
 * Function and data pointers are removed on write and rebuilt on read. */
#define STATE_MAGIC 0x4f455301u
struct state_header {
    uint32_t magic, gb_size, apu_size, ram_size, pointer_size, fast_size;
};
static size_t state_size(void) {
    return sizeof(struct state_header)+sizeof(gb)+sizeof(apu)+sizeof(pixels)+ram_size;
}
static void state_write(uint8_t *out) {
    struct state_header h={STATE_MAGIC,sizeof(gb),sizeof(apu),(uint32_t)ram_size,sizeof(void*),sizeof(uint_fast32_t)};
    struct gb_s snapshot=gb;
    snapshot.gb_rom_read=NULL; snapshot.gb_cart_ram_read=NULL;
    snapshot.gb_cart_ram_write=NULL; snapshot.gb_error=NULL;
    snapshot.gb_serial_tx=NULL; snapshot.gb_serial_rx=NULL;
    snapshot.gb_bootrom_read=NULL; snapshot.display.lcd_draw_line=NULL;
    snapshot.direct.priv=NULL; snapshot.direct.joypad=0xff;
    memcpy(out,&h,sizeof(h)); out+=sizeof(h);
    memcpy(out,&snapshot,sizeof(snapshot)); out+=sizeof(snapshot);
    memcpy(out,&apu,sizeof(apu)); out+=sizeof(apu);
    memcpy(out,pixels,sizeof(pixels)); out+=sizeof(pixels);
    if(ram_size) memcpy(out,ram,ram_size);
}
static int state_read(const uint8_t *in,size_t size) {
    if(!active || size!=state_size())return 0;
    struct state_header h; memcpy(&h,in,sizeof(h)); in+=sizeof(h);
    if(h.magic!=STATE_MAGIC || h.gb_size!=sizeof(gb) || h.apu_size!=sizeof(apu) ||
       h.ram_size!=ram_size || h.pointer_size!=sizeof(void*) || h.fast_size!=sizeof(uint_fast32_t))return 0;
    struct gb_s snapshot; memcpy(&snapshot,in,sizeof(snapshot)); in+=sizeof(snapshot);
    if(snapshot.mbc!=gb.mbc || snapshot.cart_ram!=gb.cart_ram ||
       snapshot.cart_is_mbc3O!=gb.cart_is_mbc3O ||
       snapshot.num_rom_banks_mask!=gb.num_rom_banks_mask ||
       snapshot.num_ram_banks!=gb.num_ram_banks ||
       snapshot.hram_io[IO_BOOT]!=1)return 0;
    snapshot.gb_rom_read=read_rom; snapshot.gb_cart_ram_read=read_ram;
    snapshot.gb_cart_ram_write=write_ram; snapshot.gb_error=error_cb;
    snapshot.gb_serial_tx=NULL; snapshot.gb_serial_rx=NULL;
    snapshot.gb_bootrom_read=NULL; snapshot.display.lcd_draw_line=draw_line;
    snapshot.direct.priv=NULL; snapshot.direct.joypad=0xff;
    gb=snapshot;
    memcpy(&apu,in,sizeof(apu)); in+=sizeof(apu);
    memcpy(pixels,in,sizeof(pixels)); in+=sizeof(pixels);
    if(ram_size)memcpy(ram,in,ram_size);
    return 1;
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

JNIEXPORT jbyteArray JNICALL JNI_FN(coreSnapshot)(JNIEnv *env,jclass c) {
    (void)c; if(!active)return NULL;
    size_t size=state_size(); uint8_t *buf=malloc(size);
    if(!buf)return NULL;
    state_write(buf);
    jbyteArray out=(*env)->NewByteArray(env,(jsize)size);
    if(out)(*env)->SetByteArrayRegion(env,out,0,(jsize)size,(jbyte*)buf);
    free(buf); return out;
}
JNIEXPORT jboolean JNICALL JNI_FN(coreRestore)(JNIEnv *env,jclass c,jbyteArray data,jintArray frame) {
    (void)c;
    if(!active || !data || !frame || (*env)->GetArrayLength(env,frame)!=160*144 ||
       (size_t)(*env)->GetArrayLength(env,data)!=state_size())return JNI_FALSE;
    size_t size=state_size(); uint8_t *buf=malloc(size);
    if(!buf)return JNI_FALSE;
    (*env)->GetByteArrayRegion(env,data,0,(jsize)size,(jbyte*)buf);
    int ok=!(*env)->ExceptionCheck(env) && state_read(buf,size);
    free(buf);
    if(ok)(*env)->SetIntArrayRegion(env,frame,0,160*144,pixels);
    return ok?JNI_TRUE:JNI_FALSE;
}
