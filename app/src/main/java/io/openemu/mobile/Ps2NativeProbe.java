package io.openemu.mobile;

import android.content.Context;
import android.os.Build;
import android.os.Process;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;

/** Private diagnostic. All inputs are resolved internally, never from an Intent. */
final class Ps2NativeProbe {
    private Ps2NativeProbe() {}
    static String initialize(Context context) throws IOException {
        if (!BuildConfig.DEBUG || !BuildConfig.EXPERIMENTAL_PS2)
            throw new IllegalStateException("Experimental PS2 build required");
        if (Build.VERSION.SDK_INT < 28 || !Process.is64Bit()
                || !Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"))
            throw new IllegalStateException("PS2 requires ARM64 and Android 9+");
        File library = new File(context.getApplicationInfo().nativeLibraryDir,
                "libarmsx2_libretro.so");
        if (!library.isFile()) throw new IOException("Bundled ARMSX2 library missing");
        File base = base(context);
        File system = Ps2BiosStore.directory(new File(base, "system"));
        File save = Ps2BiosStore.directory(new File(base, "save"));
        Ps2Bios bios = new Ps2BiosStore(base).prepareActive();
        int resources;
        try (java.io.InputStream in = context.getAssets().open("ps2/armsx2-resources.zip")) {
            resources = Ps2Resources.install(in, system);
        }
        System.loadLibrary("openemu_ps2_probe_jni");
        return nativeInitialize(library.getAbsolutePath(), system.getAbsolutePath(), save.getAbsolutePath())
                + "\nResources: " + resources + "\nBIOS: " + (bios == null ? "not imported (init-only test)" : bios.label());
    }
    static File base(Context context) throws IOException {
        return Ps2BiosStore.directory(new File(context.getFilesDir(), "ps2-diagnostic"));
    }
    private static native String nativeInitialize(String library, String system, String save);
}
