package io.openemu.mobile;

/** Developer-only JNI contract. The caller must pass the bundled native library,
 * never an imported file. Invoke only from a future dedicated PS2 process. */
final class Ps2NativeProbe {
    private Ps2NativeProbe() {}
    static String inspectBundledCore(String absoluteNativeLibraryPath) {
        System.loadLibrary("openemu_ps2_probe_jni");
        return nativeInspect(absoluteNativeLibraryPath);
    }
    private static native String nativeInspect(String absoluteNativeLibraryPath);
}
