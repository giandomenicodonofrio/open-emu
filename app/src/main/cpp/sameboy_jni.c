#include <jni.h>
#include <stdlib.h>
#include "sameboy_adapter.h"
#define JNI_FN(name) Java_io_openemu_mobile_SameBoyCore_##name
JNIEXPORT jint JNICALL JNI_FN(nativeOpen)(JNIEnv *e,jclass c,jbyteArray rom,jbyteArray save){
    (void)c;if(!rom)return -1;
    jsize n=(*e)->GetArrayLength(e,rom),s=save?(*e)->GetArrayLength(e,save):0;
    jbyte *r=(*e)->GetByteArrayElements(e,rom,NULL),*b=s?(*e)->GetByteArrayElements(e,save,NULL):NULL;
    int result=r&&(!s||b)?cgb_open((uint8_t*)r,n,(uint8_t*)b,s):-2;
    if(r)(*e)->ReleaseByteArrayElements(e,rom,r,JNI_ABORT);
    if(b)(*e)->ReleaseByteArrayElements(e,save,b,JNI_ABORT);
    return result;
}
JNIEXPORT jint JNICALL JNI_FN(nativeFrame)(JNIEnv *e,jclass c,jint keys,jintArray frame,jshortArray sound){
    (void)c;if(!frame||!sound||(*e)->GetArrayLength(e,frame)!=160*144||(*e)->GetArrayLength(e,sound)<4096||!cgb_frame(keys))return -1;
    int n=cgb_audio_count();
    (*e)->SetIntArrayRegion(e,frame,0,160*144,(const jint*)cgb_video());
    (*e)->SetShortArrayRegion(e,sound,0,n,(const jshort*)cgb_audio());
    return n;
}
static jbyteArray dump(JNIEnv *e,int state){
    size_t size=state?cgb_state_size():cgb_battery_size();
    jbyteArray out=(*e)->NewByteArray(e,(jsize)size);
    if(!out||!size)return out;
    uint8_t *buf=malloc(size);if(!buf)return NULL;
    int ok=state?cgb_state(buf,size):cgb_battery(buf,size);
    if(ok)(*e)->SetByteArrayRegion(e,out,0,(jsize)size,(jbyte*)buf);
    free(buf);return ok?out:NULL;
}
JNIEXPORT jbyteArray JNICALL JNI_FN(nativeSave)(JNIEnv *e,jclass c){(void)c;return dump(e,0);}
JNIEXPORT jbyteArray JNICALL JNI_FN(nativeSnapshot)(JNIEnv *e,jclass c){(void)c;return dump(e,1);}
JNIEXPORT jboolean JNICALL JNI_FN(nativeRestore)(JNIEnv *e,jclass c,jbyteArray data,jintArray frame){
    (void)c;if(!data||!frame||(*e)->GetArrayLength(e,frame)!=160*144)return JNI_FALSE;
    jbyte *b=(*e)->GetByteArrayElements(e,data,NULL);if(!b)return JNI_FALSE;
    int ok=cgb_restore((uint8_t*)b,(*e)->GetArrayLength(e,data));
    (*e)->ReleaseByteArrayElements(e,data,b,JNI_ABORT);
    if(ok)(*e)->SetIntArrayRegion(e,frame,0,160*144,(const jint*)cgb_video());
    return ok?JNI_TRUE:JNI_FALSE;
}
JNIEXPORT void JNICALL JNI_FN(nativeClose)(JNIEnv *e,jclass c){(void)e;(void)c;cgb_close();}
