package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
public final class BackupSmoke {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void write(File root,String name,byte[] data)throws Exception{File f=new File(root,name);f.getParentFile().mkdirs();try(OutputStream out=new FileOutputStream(f)){out.write(data);}}
    static byte[] read(File root,String name)throws Exception{return Files.readAllBytes(new File(root,name).toPath());}
    static void delete(File f){File[] children=f.listFiles();if(children!=null)for(File c:children)delete(c);f.delete();}
    static byte[] zipOne(String path)throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(b)){z.putNextEntry(new ZipEntry(path));z.write(1);z.closeEntry();}return b.toByteArray();}
    static void reject(byte[] data,File stage)throws Exception{
        try(LibraryBackup.Staged ignored=LibraryBackup.stage(new ByteArrayInputStream(data),stage,null,null)){throw new AssertionError("Accepted invalid archive");}
        catch(IOException expected){}
        check(stage.list().length==0,"staging cleanup");
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("backup-source").toFile(),dst=Files.createTempDirectory("backup-target").toFile(),stage=Files.createTempDirectory("backup-stage").toFile();
        try{
            byte[] rom=new byte[16+16384+8192];rom[0]='N';rom[1]='E';rom[2]='S';rom[3]=26;rom[4]=1;rom[5]=1;
            String hash=LibraryBackup.hex(java.security.MessageDigest.getInstance("SHA-256").digest(rom));
            String path="roms/nes/"+hash+".nes",save="saves/nes/"+hash+".sav";
            write(root,path,rom);write(root,save,new byte[]{1,2,3});
            Map<String,Object> prefs=new HashMap<>();prefs.put("name_"+hash,"My game");prefs.put("played_nes_"+hash,123L);prefs.put("private_token","not exported");
            String layoutKey="layout_game_v1_nes_"+hash+"_landscape",snapKey="layout_game_snap_v1_nes_"+hash+"_landscape";
            prefs.put(layoutKey,"1;0,0.5,0.5,1.0");prefs.put(snapKey,false);prefs.put("layout_game_v1_nes_invalid_landscape","reject");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            check(LibraryBackup.exportArchive(root,prefs,true,out,null)==2,"export count");
            byte[] archive=out.toByteArray();
            write(dst,save,new byte[]{9});
            try(LibraryBackup.Staged data=LibraryBackup.stage(new ByteArrayInputStream(archive),stage,null,null)){
                check(data.count()==2&&data.preferences.size()==4,"metadata");
                check(prefs.get(layoutKey).equals(data.preferences.get(layoutKey))&&Boolean.FALSE.equals(data.preferences.get(snapKey)),"game layout backup");
                LibraryBackup.Result r=data.install(dst);
                check(r.restored==1&&r.skipped==1,"merge");
                check(Arrays.equals(read(dst,path),rom)&&read(dst,save)[0]==9,"no overwrite");
            }
            out.reset();LibraryBackup.exportArchive(root,prefs,false,out,null);
            try(LibraryBackup.Staged data=LibraryBackup.stage(new ByteArrayInputStream(out.toByteArray()),stage,null,null)){check(data.count()==1,"without ROM");}
            reject(zipOne("../evil"),stage);reject(zipOne("saves/nes/"+hash+".sav"),stage);
            // Change the data while keeping its original manifest and regenerate ZIP CRC.
            out.reset();try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(archive));ZipOutputStream z=new ZipOutputStream(out)){
                ZipEntry e;while((e=in.getNextEntry())!=null){z.putNextEntry(new ZipEntry(e.getName()));byte[] data=in.readAllBytes();if(e.getName().equals(save))data[0]^=1;z.write(data);z.closeEntry();}
            }
            reject(out.toByteArray(),stage);
            System.out.println("Backup round trip, selective export, no overwrite and integrity checks passed");
        }finally{delete(root);delete(dst);delete(stage);}
    }
}
