package io.openemu.mobile;

import android.content.Context;
import android.os.Build;
import android.os.Process;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;

/** Private diagnostic. All inputs are resolved internally, never from an Intent. */
final class Ps2NativeProbe {
    static final java.util.concurrent.ExecutorService WORKER=java.util.concurrent.Executors.newSingleThreadExecutor();
    private Ps2NativeProbe() {}
    static boolean armsx2Bundled(Context context){
        return BuildConfig.DEBUG&&BuildConfig.EXPERIMENTAL_PS2&&
            new File(context.getApplicationInfo().nativeLibraryDir,Ps2CoreManager.Core.ARMSX2.library).isFile();
    }
    static boolean selectedBiosAvailable(Context context)throws IOException{
        Ps2BiosStore store=new Ps2BiosStore(base(context));
        String selected=store.selected();
        for(Ps2Bios b:store.list())if(selected.equals("auto")||selected.equals(b.hash))return true;
        return false;
    }
    static boolean playBundled(Context context){
        return BuildConfig.DEBUG&&BuildConfig.EXPERIMENTAL_PLAY&&
            new File(context.getApplicationInfo().nativeLibraryDir,Ps2CoreManager.Core.PLAY.library).isFile();
    }
    static String inspectPlay(Context context)throws IOException{
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2||!playBundled(context))throw new IOException("Play! diagnostic bundle not installed");
        if(Build.VERSION.SDK_INT<28||!Process.is64Bit()||!Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"))
            throw new IOException("Play! requires ARM64 and Android 9+");
        File library=Ps2CoreManager.coreLibrary(new File(context.getApplicationInfo().nativeLibraryDir),Ps2CoreManager.Core.PLAY);
        for(String scope:new String[]{"system","save","config"})Ps2CoreManager.playData(context.getFilesDir(),scope);
        System.loadLibrary("openemu_ps2_probe_jni");
        return nativeInspectPlay(library.getAbsolutePath());
    }
    private static native String nativeInspectPlay(String library);
    private static native String nativeBootPlay(String library,String root,String game);
    static String bootPlay(Context context,String disc)throws IOException{
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2||!playBundled(context))throw new IOException("Play! diagnostic bundle not installed");
        if(Build.VERSION.SDK_INT<28||!Process.is64Bit()||!Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"))
            throw new IOException("Play! requires ARM64 and Android 9+");
        File library=Ps2CoreManager.coreLibrary(new File(context.getApplicationInfo().nativeLibraryDir),Ps2CoreManager.Core.PLAY);
        File game=new Ps2DiscStore(base(context)).resolve(disc);
        File root=Ps2CoreManager.playRoot(context.getFilesDir());
        new PlayMemoryCards(context.getFilesDir()).recover();
        System.loadLibrary("openemu_ps2_probe_jni");
        return nativeBootPlay(library.getAbsolutePath(),root.getAbsolutePath(),game.getAbsolutePath());
    }
    private static native String nativePlayHle(String library,String root,String game,android.view.Surface surface,long token);
    static String playHle(Context context,String disc,android.view.Surface surface,long token)throws IOException{
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2||!playBundled(context))throw new IOException("Play! experimental bundle not installed");
        if(Build.VERSION.SDK_INT<28||!Process.is64Bit()||!Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"))
            throw new IOException("Play! requires ARM64 and Android 9+");
        if(surface==null||!surface.isValid()||token<=0)throw new IOException("Play! surface unavailable");
        File library=Ps2CoreManager.coreLibrary(new File(context.getApplicationInfo().nativeLibraryDir),Ps2CoreManager.Core.PLAY);
        File game=new Ps2DiscStore(base(context)).resolve(disc);
        File root=Ps2CoreManager.playRoot(context.getFilesDir());
        new PlayMemoryCards(context.getFilesDir()).recover();
        System.loadLibrary("openemu_ps2_probe_jni");
        return nativePlayHle(library.getAbsolutePath(),root.getAbsolutePath(),game.getAbsolutePath(),surface,token);
    }
    static String initialize(Context context) throws IOException { return prepare(context,null,null,0); }
    static String play(Context context,File game,android.view.Surface surface,long token)throws IOException {
        return prepare(context,game,surface,token);
    }
    private static String prepare(Context context,File game,android.view.Surface surface,long token)throws IOException {
        if (!BuildConfig.DEBUG || !BuildConfig.EXPERIMENTAL_PS2)
            throw new IllegalStateException("Experimental PS2 build required");
        if (Build.VERSION.SDK_INT < 28 || !Process.is64Bit()
                || !Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"))
            throw new IllegalStateException("PS2 requires ARM64 and Android 9+");
        File library = Ps2CoreManager.coreLibrary(new File(context.getApplicationInfo().nativeLibraryDir),Ps2CoreManager.Core.ARMSX2);
        File base = base(context);
        File system = Ps2BiosStore.directory(new File(base, "system"));
        File save = Ps2BiosStore.directory(new File(base, "save"));
        Ps2Bios bios = new Ps2BiosStore(base).prepareActive();
        if(game!=null&&bios==null)throw new IOException("Import and select a PS2 BIOS first");
        Ps2BiosStore.directory(new File(system,"pcsx2/memcards"));
        if(game!=null){
            // Exact disc, BIOS and pinned core identity prevent cross-title loads.
            save=Ps2BiosStore.directory(new File(save,"states/"+game.getName()+"/"+bios.hash+"/"+BuildConfig.PS2_REVISION));
        }
        int resources;
        try (java.io.InputStream in = context.getAssets().open("ps2/armsx2-resources.zip")) {
            resources = Ps2Resources.install(in, system);
        }
        System.loadLibrary("openemu_ps2_probe_jni");
        if(game!=null)return nativePlay(library.getAbsolutePath(),system.getAbsolutePath(),save.getAbsolutePath(),game.getAbsolutePath(),surface,token);
        return nativeInitialize(library.getAbsolutePath(), system.getAbsolutePath(), save.getAbsolutePath())
                + "\nResources: " + resources + "\nBIOS: " + (bios == null ? "not imported (init-only test)" : bios.label());
    }
    static File base(Context context) throws IOException {
        return Ps2BiosStore.directory(new File(context.getFilesDir(), "ps2-diagnostic"));
    }
    static int playPhase(long token){
        if(token<=0)return 0;
        try{return nativePlayPhase(token);}catch(LinkageError e){return 0;}
    }
    private static native int nativePlayPhase(long token);
    static void stop(long token) {
        if(token<=0)return;
        try{System.loadLibrary("openemu_ps2_probe_jni");nativeStop(token);}catch(LinkageError ignored){}
    }
    static void input(long token,int mask,int lx,int ly,int rx,int ry) {
        if(token<=0)return;
        try{nativeInput(token,mask,lx,ly,rx,ry);}catch(LinkageError ignored){}
    }
    static boolean requestState(long token,boolean load) {
        if(token<=0)return false;
        try{return nativeRequestState(token,load?2:1);}catch(LinkageError e){return false;}
    }
    static int stateStatus(long token) {
        if(token<=0)return -2;
        try{return nativeStateStatus(token);}catch(LinkageError e){return -2;}
    }
    private static native boolean nativeRequestState(long token,int command);
    private static native int nativeStateStatus(long token);
    private static native String nativePlay(String library,String system,String save,String game,android.view.Surface surface,long token);
    private static native void nativeStop(long token);
    private static native void nativeInput(long token,int mask,int lx,int ly,int rx,int ry);
    private static native String nativeInitialize(String library, String system, String save);
}
