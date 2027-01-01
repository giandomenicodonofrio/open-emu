/* Experimental JNI diagnostic only. */
#include <jni.h>
#include <stdio.h>
#include "init_probe.h"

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
