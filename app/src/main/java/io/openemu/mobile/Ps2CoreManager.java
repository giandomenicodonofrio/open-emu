package io.openemu.mobile;

import java.io.*;

/** Pure policy and private paths. A core must be bundled AND runtime-enabled
 * before it is eligible for gameplay; static verification alone is insufficient. */
final class Ps2CoreManager {
    enum Core {
        ARMSX2("armsx2","ARMSX2","libarmsx2_libretro.so",true),
        PLAY("play","Play! (HLE)","libplay_libretro.so",false);
        final String id,label,library;
        final boolean requiresBios;
        Core(String id,String label,String library,boolean requiresBios){
            this.id=id;this.label=label;this.library=library;this.requiresBios=requiresBios;
        }
    }
    enum Choice { AUTO, ARMSX2, PLAY }
    static Core select(Choice choice,boolean armsx2,boolean bios,boolean playReady){
        if(choice==Choice.ARMSX2)return armsx2&&bios?Core.ARMSX2:null;
        if(choice==Choice.PLAY)return playReady?Core.PLAY:null;
        if(armsx2&&bios)return Core.ARMSX2;
        return playReady?Core.PLAY:null;
    }
    static String label(Choice choice){
        switch(choice){
            case ARMSX2:return "ARMSX2";
            case PLAY:return "Play! (HLE)";
            default:return "Automatic";
        }
    }
    static String unavailable(Choice choice,boolean armsx2,boolean bios,boolean playReady){
        if(select(choice,armsx2,bios,playReady)!=null)return "";
        if(choice==Choice.ARMSX2)return armsx2?"ARMSX2 requires a valid selected BIOS":"ARMSX2 is not bundled";
        if(choice==Choice.PLAY)return "Play! is not available in this build";
        return "No eligible PS2 core. Import a valid BIOS or install a Play! enabled build.";
    }
    static File coreLibrary(File nativeDir,Core core)throws IOException{
        File path=new File(nativeDir,core.library);
        if(!path.isFile())throw new IOException(core.label+" core is not bundled");
        return path;
    }
    static File playRoot(File files)throws IOException{
        File root=files.getCanonicalFile();
        File dir=new File(root,"ps2-play");
        if(!dir.getCanonicalFile().equals(dir))throw new IOException("Unexpected Play! storage path");
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Cannot create Play! storage");
        return dir;
    }
    static File playData(File files,String name)throws IOException{
        if(!name.equals("system")&&!name.equals("save")&&!name.equals("config"))throw new IOException("Unknown Play! storage scope");
        File dir=new File(playRoot(files),name);
        if(!dir.getCanonicalFile().equals(dir))throw new IOException("Unexpected Play! data path");
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Cannot create Play! data directory");
        return dir;
    }
}
