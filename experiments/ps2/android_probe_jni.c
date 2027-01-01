/* Experimental JNI diagnostic only. Not packaged in the production APK. */
#include <jni.h>
#include <stdio.h>
#include "core_loader.h"

JNIEXPORT jstring JNICALL
Java_io_openemu_mobile_Ps2NativeProbe_nativeInspect(JNIEnv *env, jclass type, jstring library) {
    (void)type;
    if (!library) {
        jclass exception = (*env)->FindClass(env, "java/lang/IllegalArgumentException");
        if (exception) (*env)->ThrowNew(env, exception, "Missing PS2 library path");
        return NULL;
    }
    const char *path = (*env)->GetStringUTFChars(env, library, NULL);
    if (!path) return NULL;
    struct oe_ps2_core core = {0};
    char error[512];
    int status = oe_ps2_open(&core, path, error, sizeof(error));
    (*env)->ReleaseStringUTFChars(env, library, path);
    if (status) {
        jclass exception = (*env)->FindClass(env, "java/lang/IllegalStateException");
        if (exception) (*env)->ThrowNew(env, exception, error);
        return NULL;
    }
    char info[512];
    snprintf(info, sizeof(info), "ARMSX2 %.160s | API %u | %.240s",
             core.info.library_version, core.retro_api_version(), core.info.valid_extensions);
    oe_ps2_close(&core);
    return (*env)->NewStringUTF(env, info);
}
