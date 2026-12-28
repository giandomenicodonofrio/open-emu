#include <jni.h>
#include <stdlib.h>
#include "nes_adapter.h"
#define JNI_FN(name) Java_io_openemu_mobile_NesCore_##name
JNIEXPORT jint JNICALL JNI_FN(nativeOpen)(JNIEnv *e,jclass c,jbyteArray rom,jbyteArray save){
    (void)c;if(!rom)return -1;
    jsize n=(*e)->GetArrayLength(e,rom),s=save?(*e)->GetArrayLength(e,save):0;
    jbyte *r=(*e)->GetByteArrayElements(e,rom,NULL),*b=s?(*e)->GetByteArrayElements(e,save,NULL):NULL;
    int result=r&&(!s||b)?nes_open((uint8_t*)r,n,(uint8_t*)b,s):-2;
    if(r)(*e)->ReleaseByteArrayElements(e,rom,r,JNI_ABORT);
    if(b)(*e)->ReleaseByteArrayElements(e,save,b,JNI_ABORT);
    return result;
}
JNIEXPORT jint JNICALL JNI_FN(nativeFrame)(JNIEnv *e,jclass c,jint keys,jintArray frame,jshortArray sound){
    (void)c;if(!frame||!sound||(*e)->GetArrayLength(e,frame)!=256*240||(*e)->GetArrayLength(e,sound)<4096||!nes_frame(keys))return -1;
    int n=nes_audio_count();
    (*e)->SetIntArrayRegion(e,frame,0,256*240,(const jint*)nes_video());
    (*e)->SetShortArrayRegion(e,sound,0,n,(const jshort*)nes_audio());return n;
}
static jbyteArray dump(JNIEnv *e,int state){
    uint8_t* p=NULL;size_t n=state?nes_snapshot(&p):nes_save(&p);
    if(state&&!n)return NULL;
    jbyteArray out=(*e)->NewByteArray(e,(jsize)n);
    if(out&&n)(*e)->SetByteArrayRegion(e,out,0,(jsize)n,(jbyte*)p);
    free(p);return out;
}
JNIEXPORT jbyteArray JNICALL JNI_FN(nativeSave)(JNIEnv *e,jclass c){(void)c;return dump(e,0);}
JNIEXPORT jbyteArray JNICALL JNI_FN(nativeSnapshot)(JNIEnv *e,jclass c){(void)c;return dump(e,1);}
JNIEXPORT jboolean JNICALL JNI_FN(nativeRestore)(JNIEnv *e,jclass c,jbyteArray data,jintArray frame){
    (void)c;if(!data||!frame||(*e)->GetArrayLength(e,frame)!=256*240)return JNI_FALSE;
    jbyte* b=(*e)->GetByteArrayElements(e,data,NULL);if(!b)return JNI_FALSE;
    int ok=nes_restore((uint8_t*)b,(*e)->GetArrayLength(e,data));
    (*e)->ReleaseByteArrayElements(e,data,b,JNI_ABORT);
    if(ok)(*e)->SetIntArrayRegion(e,frame,0,256*240,(const jint*)nes_video());return ok?JNI_TRUE:JNI_FALSE;
}
JNIEXPORT void JNICALL JNI_FN(nativeClose)(JNIEnv *e,jclass c){(void)e;(void)c;nes_close();}

JNIEXPORT jlong JNICALL JNI_FN(nativePeriod)(JNIEnv* e,jclass c){(void)e;(void)c;return (jlong)nes_period();}
