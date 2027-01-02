/* Experimental JNI diagnostic only. */
#include <jni.h>
#include <stdio.h>
#include "init_probe.h"
#include "core_loader.h"

JNIEXPORT jstring JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeInitialize(JNIEnv *env, jclass type,
        jstring library, jstring system, jstring save) {
    (void)type;
    if (!library || !system || !save) {
        jclass exception = (*env)->FindClass(env, "java/lang/IllegalArgumentException");
        if (exception) (*env)->ThrowNew(env, exception, "Missing PS2 diagnostic paths");
        return NULL;
    }
    const char *l = NULL, *s = NULL, *v = NULL;
    char report[512] = "Cannot read diagnostic paths";
    int status = 1;
    l = (*env)->GetStringUTFChars(env, library, NULL);
    if (!l) goto done;
    s = (*env)->GetStringUTFChars(env, system, NULL);
    if (!s) goto done;
    v = (*env)->GetStringUTFChars(env, save, NULL);
    if (!v) goto done;
    status = oe_ps2_init_probe(l, s, v, report, sizeof(report));
done:
    if (v) (*env)->ReleaseStringUTFChars(env, save, v);
    if (s) (*env)->ReleaseStringUTFChars(env, system, s);
    if (l) (*env)->ReleaseStringUTFChars(env, library, l);
    if ((*env)->ExceptionCheck(env)) return NULL;
    if (status) {
        jclass exception = (*env)->FindClass(env, "java/lang/IllegalStateException");
        if (exception) (*env)->ThrowNew(env, exception, report);
        return NULL;
    }
    return (*env)->NewStringUTF(env, report);
}

#include <android/native_window_jni.h>
JNIEXPORT jstring JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativePlay(JNIEnv *env,jclass type,jstring library,
        jstring system,jstring save,jstring game,jobject surface,jlong token) {
    (void)type;
    const char *l=NULL,*s=NULL,*v=NULL,*g=NULL;
    ANativeWindow *window=NULL;
    char report[512]="Invalid player arguments";
    int status=1;
    if(!library||!system||!save||!game||!surface||token<=0)goto done;
    l=(*env)->GetStringUTFChars(env,library,NULL);if(!l)goto done;
    s=(*env)->GetStringUTFChars(env,system,NULL);if(!s)goto done;
    v=(*env)->GetStringUTFChars(env,save,NULL);if(!v)goto done;
    g=(*env)->GetStringUTFChars(env,game,NULL);if(!g)goto done;
    window=ANativeWindow_fromSurface(env,surface);
    if(!window)goto done;
    status=oe_ps2_play(l,s,v,g,window,(uint64_t)token,report,sizeof(report));
done:
    if(window)ANativeWindow_release(window);
    if(g)(*env)->ReleaseStringUTFChars(env,game,g);
    if(v)(*env)->ReleaseStringUTFChars(env,save,v);
    if(s)(*env)->ReleaseStringUTFChars(env,system,s);
    if(l)(*env)->ReleaseStringUTFChars(env,library,l);
    if((*env)->ExceptionCheck(env))return NULL;
    if(status) {
        jclass exception=(*env)->FindClass(env,"java/lang/IllegalStateException");
        if(exception)(*env)->ThrowNew(env,exception,report);
        return NULL;
    }
    return (*env)->NewStringUTF(env,report);
}
JNIEXPORT void JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeStop(JNIEnv *env,jclass type,jlong token) {
    (void)env;(void)type;if(token>0)oe_ps2_stop((uint64_t)token);
}
JNIEXPORT void JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeInput(JNIEnv *env,jclass type,jlong token,
        jint mask,jint lx,jint ly,jint rx,jint ry) {
    (void)env;(void)type;
    if(token>0)oe_ps2_input((uint64_t)token,(unsigned)mask,lx,ly,rx,ry);
}

JNIEXPORT jboolean JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeRequestState(JNIEnv *env,jclass type,jlong token,jint command) {
    (void)env;(void)type;
    return token>0&&oe_ps2_request_state((uint64_t)token,command)?JNI_TRUE:JNI_FALSE;
}
JNIEXPORT jint JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeStateStatus(JNIEnv *env,jclass type,jlong token) {
    (void)env;(void)type;
    return token>0?oe_ps2_state_status((uint64_t)token):-2;
}

/* Explicit Play! identity inspection only; no init, no BIOS or disc access. */
JNIEXPORT jstring JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeInspectPlay(JNIEnv *env,jclass type,jstring library) {
    (void)type;
    if(!library)return NULL;
    const char *path=(*env)->GetStringUTFChars(env,library,NULL);
    if(!path)return NULL;
    struct oe_ps2_core core={0};
    char report[512]="Play! attach failed";
    int status=oe_ps2_open_kind(&core,path,OE_PS2_PLAY,report,sizeof(report));
    if(!status)snprintf(report,sizeof(report),"Play! ABI and identity verified: %s\nIdentity check only; no game initialized.",core.info.library_version);
    oe_ps2_close(&core);
    (*env)->ReleaseStringUTFChars(env,library,path);
    if(status){
        jclass exception=(*env)->FindClass(env,"java/lang/IllegalStateException");
        if(exception)(*env)->ThrowNew(env,exception,report);
        return NULL;
    }
    return (*env)->NewStringUTF(env,report);
}

JNIEXPORT jstring JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeBootPlay(JNIEnv *env,jclass type,jstring library,jstring root,jstring game) {
    (void)type;
    const char *l=NULL,*r=NULL,*g=NULL;
    char report[512]="Missing Play! boot paths";
    int status=1;
    if(!library||!root||!game)goto done;
    l=(*env)->GetStringUTFChars(env,library,NULL);if(!l)goto done;
    r=(*env)->GetStringUTFChars(env,root,NULL);if(!r)goto done;
    g=(*env)->GetStringUTFChars(env,game,NULL);if(!g)goto done;
    status=oe_play_boot_probe(l,r,g,180,report,sizeof(report));
done:
    if(g)(*env)->ReleaseStringUTFChars(env,game,g);
    if(r)(*env)->ReleaseStringUTFChars(env,root,r);
    if(l)(*env)->ReleaseStringUTFChars(env,library,l);
    if((*env)->ExceptionCheck(env))return NULL;
    if(status){
        jclass exception=(*env)->FindClass(env,"java/lang/IllegalStateException");
        if(exception)(*env)->ThrowNew(env,exception,report);
        return NULL;
    }
    return (*env)->NewStringUTF(env,report);
}

JNIEXPORT jstring JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativePlayHle(JNIEnv *env,jclass type,jstring library,
        jstring root,jstring game,jobject surface,jlong token) {
    (void)type;
    const char *l=NULL,*r=NULL,*g=NULL;
    ANativeWindow *window=NULL;
    char report[512]="Invalid Play! player arguments";
    int status=1;
    if(!library||!root||!game||!surface||token<=0)goto done;
    l=(*env)->GetStringUTFChars(env,library,NULL);if(!l)goto done;
    r=(*env)->GetStringUTFChars(env,root,NULL);if(!r)goto done;
    g=(*env)->GetStringUTFChars(env,game,NULL);if(!g)goto done;
    window=ANativeWindow_fromSurface(env,surface);if(!window)goto done;
    status=oe_play_session(l,r,g,window,(uint64_t)token,report,sizeof(report));
done:
    if(window)ANativeWindow_release(window);
    if(g)(*env)->ReleaseStringUTFChars(env,game,g);
    if(r)(*env)->ReleaseStringUTFChars(env,root,r);
    if(l)(*env)->ReleaseStringUTFChars(env,library,l);
    if((*env)->ExceptionCheck(env))return NULL;
    if(status){
        jclass exception=(*env)->FindClass(env,"java/lang/IllegalStateException");
        if(exception)(*env)->ThrowNew(env,exception,report);
        return NULL;
    }
    return (*env)->NewStringUTF(env,report);
}

JNIEXPORT jint JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativePlayPhase(JNIEnv *env,jclass type,jlong token){
    (void)env;(void)type;
    return token>0?oe_play_phase((uint64_t)token):0;
}
