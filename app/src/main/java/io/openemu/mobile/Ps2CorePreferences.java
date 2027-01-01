package io.openemu.mobile;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Private per-disc override. Caller serializes operations on the PS2 worker.
 * Explicit unavailable choices never silently fall back to another engine. */
final class Ps2CorePreferences {
    private final File root;
    Ps2CorePreferences(File base)throws IOException{
        File parent=base.getCanonicalFile();
        root=new File(parent,"core-preferences");
        if(!root.equals(root.getCanonicalFile()))throw new IOException("Unexpected core preferences path");
        if(!root.isDirectory()&&!root.mkdirs()&&!root.isDirectory())throw new IOException("Cannot create core preferences");
    }
    private File path(String disc)throws IOException{
        if(disc==null||!disc.matches("[0-9a-f]{64}\\.(iso|chd)"))throw new IOException("Invalid disc identifier");
        File file=new File(root,disc+".core");
        if(!file.equals(file.getCanonicalFile()))throw new IOException("Unexpected core preference path");
        return file;
    }
    Ps2CoreManager.Choice get(String disc)throws IOException{
        File f=path(disc);
        if(!f.exists())return Ps2CoreManager.Choice.AUTO;
        if(!f.isFile()||f.length()<1||f.length()>16)throw new IOException("Invalid core preference");
        byte[] bytes=new byte[(int)f.length()];
        try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
            in.readFully(bytes);
            if(in.read()!=-1)throw new IOException("Core preference changed");
        }
        try{return Ps2CoreManager.Choice.valueOf(new String(bytes,StandardCharsets.US_ASCII));}
        catch(IllegalArgumentException ex){throw new IOException("Unknown core preference; reset it to Automatic",ex);}
    }
    void set(String disc,Ps2CoreManager.Choice choice)throws IOException{
        if(choice==null)throw new IOException("Missing core preference");
        File f=path(disc);
        if(choice==Ps2CoreManager.Choice.AUTO){
            if(f.exists()&&!f.delete())throw new IOException("Cannot reset core preference");
            return;
        }
        File tmp=File.createTempFile(".core-",".tmp",root);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(choice.name().getBytes(StandardCharsets.US_ASCII));out.getFD().sync();
            }
            if(!tmp.renameTo(f))throw new IOException("Cannot save core preference");
        }finally{if(tmp.exists())tmp.delete();}
    }
}
