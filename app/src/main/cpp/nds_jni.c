#include <jni.h>
#include <android/bitmap.h>
#include "nds_adapter.h"
#define JNI_FN(name) Java_io_openemu_mobile_NdsCore_##name
JNIEXPORT jint JNICALL JNI_FN(nativeOpenFile)(JNIEnv* e,jclass c,jstring path,jbyteArray save){
    (void)c;if(!path)return -1;
    const char* p=(*e)->GetStringUTFChars(e,path,NULL);if(!p)return -2;
    jsize n=save?(*e)->GetArrayLength(e,save):0;
    jbyte* b=n?(*e)->GetByteArrayElements(e,save,NULL):NULL;
    int result=(!n||b)?nds_open_file(p,(const uint8_t*)b,n):-2;
    if(b)(*e)->ReleaseByteArrayElements(e,save,b,JNI_ABORT);
    (*e)->ReleaseStringUTFChars(e,path,p);return result;
}
JNIEXPORT jint JNICALL JNI_FN(nativeFrame)(JNIEnv* e,jclass c,jint keys,jintArray frame,jshortArray sound){
    (void)c;if(!frame||!sound||(*e)->GetArrayLength(e,frame)!=256*384||(*e)->GetArrayLength(e,sound)<8192||!nds_frame(keys))return -1;
    int n=nds_audio_count();
    (*e)->SetIntArrayRegion(e,frame,0,256*384,(const jint*)nds_video());
    (*e)->SetShortArrayRegion(e,sound,0,n,(const jshort*)nds_audio());return n;
}
JNIEXPORT jbyteArray JNICALL JNI_FN(nativeSave)(JNIEnv* e,jclass c){
    (void)c;size_t n=nds_battery_size();const uint8_t* p=nds_battery();
    if(n>8*1024*1024||!p)return NULL;
    jbyteArray b=(*e)->NewByteArray(e,(jsize)n);
    if(b&&n)(*e)->SetByteArrayRegion(e,b,0,(jsize)n,(const jbyte*)p);return b;
}
JNIEXPORT void JNICALL JNI_FN(nativeTouch)(JNIEnv* e,jclass c,jint x,jint y,jboolean down){(void)e;(void)c;nds_touch(x,y,down);}
JNIEXPORT void JNICALL JNI_FN(nativeClose)(JNIEnv* e,jclass c){(void)e;(void)c;nds_close();}

/* Advance the core once; pixel transfer is deferred until the last frame
 * of the display tick. Touch and audio are still consumed every guest frame. */
JNIEXPORT jint JNICALL JNI_FN(nativeStep)(JNIEnv* e,jclass c,jint keys,jshortArray sound){
    (void)c;if(!sound||(*e)->GetArrayLength(e,sound)<8192||!nds_frame(keys))return -1;
    int n=nds_audio_count();if(n>0)(*e)->SetShortArrayRegion(e,sound,0,n,(const jshort*)nds_audio());return n;
}
JNIEXPORT jboolean JNICALL JNI_FN(nativePresent)(JNIEnv* e,jclass c,jobject bitmap){
    (void)c;AndroidBitmapInfo info;void *pixels=NULL;
    if(!bitmap||AndroidBitmap_getInfo(e,bitmap,&info)!=ANDROID_BITMAP_RESULT_SUCCESS||
       info.width!=256||info.height!=384||info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888||info.stride<256*4)
        return JNI_FALSE;
    if(AndroidBitmap_lockPixels(e,bitmap,&pixels)!=ANDROID_BITMAP_RESULT_SUCCESS)return JNI_FALSE;
    int ok=nds_copy_rgba(pixels,info.stride);
    int result=AndroidBitmap_unlockPixels(e,bitmap);
    return ok&&result==ANDROID_BITMAP_RESULT_SUCCESS?JNI_TRUE:JNI_FALSE;
}
JNIEXPORT jboolean JNICALL JNI_FN(nativeCopyArgb)(JNIEnv* e,jclass c,jintArray frame){
    (void)c;if(!frame||(*e)->GetArrayLength(e,frame)!=256*384)return JNI_FALSE;
    (*e)->SetIntArrayRegion(e,frame,0,256*384,(const jint*)nds_video());
    return (*e)->ExceptionCheck(e)?JNI_FALSE:JNI_TRUE;
}
