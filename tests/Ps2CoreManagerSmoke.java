package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
public final class Ps2CoreManagerSmoke {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Ps2CoreManager.Choice a=Ps2CoreManager.Choice.AUTO;
        check(Ps2CoreManager.select(a,true,false,false)==null);
        check(Ps2CoreManager.select(a,true,false,true)==Ps2CoreManager.Core.PLAY);
        check(Ps2CoreManager.select(a,true,true,true)==Ps2CoreManager.Core.ARMSX2);
        check(Ps2CoreManager.select(Ps2CoreManager.Choice.PLAY,true,true,false)==null);
        check(Ps2CoreManager.select(Ps2CoreManager.Choice.ARMSX2,true,false,true)==null);
        File root=Files.createTempDirectory("ps2-cores").toFile();
        try{
            File play=Ps2CoreManager.playRoot(root);
            check(play.getName().equals("ps2-play"));
            for(String scope:new String[]{"system","save","config"})check(Ps2CoreManager.playData(root,scope).getParentFile().equals(play));
            try{Ps2CoreManager.playData(root,"../ps2-diagnostic");throw new AssertionError();}catch(IOException expected){}
            try{Ps2CoreManager.coreLibrary(root,Ps2CoreManager.Core.PLAY);throw new AssertionError();}catch(IOException expected){}
        }finally{
            File play=new File(root,"ps2-play");File[] dirs=play.listFiles();if(dirs!=null)for(File d:dirs)d.delete();play.delete();root.delete();
        }
        System.out.println("PS2 core policy fixture passed");
    }
}
