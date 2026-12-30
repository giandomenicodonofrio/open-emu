#include "psp_bridge.h"
#include <jni.h>
#include <android/native_window_jni.h>
#include <string>
namespace {
std::string str(JNIEnv *env,jstring value){
    if(!value)return {};
    const char *p=env->GetStringUTFChars(value,nullptr);
    if(!p)return {};
    std::string s(p);env->ReleaseStringUTFChars(value,p);return s;
}
}
extern "C" JNIEXPORT jint JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativeOpen(JNIEnv *e,jclass,jstring library,jstring sys,jstring saves,jstring game,jstring trace,jint mode,jint skip,jint scale,jobject surface){
    auto l=str(e,library),s=str(e,sys),v=str(e,saves),g=str(e,game);
    if(l.empty()||s.empty()||v.empty()||g.empty())return -10;
    auto t=str(e,trace);oe_psp_set_trace(t.c_str());
    oe_psp_configure(mode,skip);oe_psp_configure_scale(scale);
    if(mode==3)oe_psp_set_initial_window(surface?ANativeWindow_fromSurface(e,surface):nullptr);
    int r=oe_psp_attach(l.c_str(),s.c_str(),v.c_str());
    if(!r)r=oe_psp_open(g.c_str());
    if(r)oe_psp_close();
    return r;
}
extern "C" JNIEXPORT jint JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativeFrame(JNIEnv *e,jclass,jint keys,jint x,jint y,jintArray pixels,jshortArray audio){
    if(!pixels||!audio||e->GetArrayLength(pixels)<480*272||e->GetArrayLength(audio)<16384)return -10;
    uint64_t before=oe_psp_video_frames();
    int r=oe_psp_frame(static_cast<uint16_t>(keys),static_cast<int16_t>(x),static_cast<int16_t>(y));
    if(r)return r;
    bool fresh=oe_psp_video_frames()!=before;
    bool direct=fresh&&oe_psp_direct_frame();
    if(fresh&&!direct)e->SetIntArrayRegion(pixels,0,480*272,reinterpret_cast<const jint*>(oe_psp_pixels()));
    size_t count=oe_psp_audio_samples();
    if(count)e->SetShortArrayRegion(audio,0,static_cast<jsize>(count),reinterpret_cast<const jshort*>(oe_psp_audio()));
    return static_cast<jint>(count)|(fresh?65536:0)|(direct?131072:0);
}
extern "C" JNIEXPORT void JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativeClose(JNIEnv*,jclass){oe_psp_close();}
extern "C" JNIEXPORT jint JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativeMode(JNIEnv*,jclass){return oe_psp_actual_mode();}
extern "C" JNIEXPORT jlong JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativePeriod(JNIEnv*,jclass){return static_cast<jlong>(oe_psp_period());}

extern "C" JNIEXPORT jlong JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativeGuestTime(JNIEnv*,jclass){return static_cast<jlong>(oe_psp_guest_time_us());}

extern "C" JNIEXPORT void JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativeSurface(JNIEnv *env,jclass,jobject surface){
    oe_psp_set_window(surface?ANativeWindow_fromSurface(env,surface):nullptr);
}

extern "C" JNIEXPORT jint JNICALL Java_io_openemu_mobile_PspPlayerActivity_nativeScale(JNIEnv*,jclass){return oe_psp_actual_scale();}
