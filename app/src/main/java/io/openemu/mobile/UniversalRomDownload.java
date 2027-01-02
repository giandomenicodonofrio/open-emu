package io.openemu.mobile;

import java.io.*;
import java.net.URI;
import java.util.Locale;

/** Explicitly authorized direct files only, not a provider-specific download resolver. */
final class UniversalRomDownload {
    static ConsoleSystem cartridge(StorePlatform p){
        for(ConsoleSystem system:ConsoleSystem.values())if(system.id.equals(p.id))return system;
        return null;
    }
    static boolean accepts(StorePlatform p,String ext){
        ConsoleSystem system=cartridge(p);
        if(system!=null)return ext.equals(system.extension)||ext.equals("zip")||
            (p==StorePlatform.SNES&&ext.equals("smc"));
        if(p==StorePlatform.PSP)return ext.equals("iso")||ext.equals("cso")||ext.equals("pbp");
        return p==StorePlatform.PS2&&(ext.equals("iso")||ext.equals("chd"));
    }
    static boolean stored(StorePlatform p,String name){
        if(name==null||!name.matches("[0-9a-f]{64}\\.[a-z0-9]{2,4}"))return false;
        return accepts(p,PspFormat.extension(name));
    }
    static File folder(File root,StorePlatform p){
        // Keep all pre-existing PS2 downloads in their original directory.
        File legacy=new File(root,"verified-rom-downloads");
        return p==StorePlatform.PS2?legacy:new File(legacy,p.id);
    }
    static int count(File root){
        int count=0;
        for(StorePlatform p:StorePlatform.values()){
            File dir=folder(root,p);
            File[] files=dir.listFiles((d,n)->stored(p,n)&&new File(d,n).isFile());
            if(files!=null)count+=files.length;
        }
        return count;
    }
    static String validate(StorePlatform p,String url,String sha)throws IOException{
        URI u;
        try{u=URI.create(url);}catch(IllegalArgumentException ex){throw new IOException("Invalid URL",ex);}
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||
            u.getFragment()!=null||(u.getPort()!=-1&&u.getPort()!=443))throw new IOException("Direct HTTPS URL required");
        String ext=PspFormat.extension(u.getPath());
        if(!accepts(p,ext))throw new IOException("File format is not supported for "+p.label);
        if(sha==null||!sha.matches("[0-9a-fA-F]{64}"))throw new IOException("Trusted SHA-256 required");
        return ext;
    }
    static long limit(StorePlatform p,String ext){
        if(p==StorePlatform.PSP)return 4L*1024*1024*1024; // Existing PSP player staging ceiling.
        return cartridge(p)!=null?(ext.equals("zip")?StagedRom.ARCHIVE_LIMIT:StagedRom.ROM_LIMIT):AuthorizedRomDownload.LIMIT;
    }
    static void screen(StorePlatform p,File f,String ext)throws IOException{
        if(!accepts(p,ext)||!f.isFile()||f.length()<=0||f.length()>limit(p,ext))
            throw new IOException("Invalid or oversized "+p.label+" file");
        if(p==StorePlatform.PS2){AuthorizedRomDownload.verifyHeader(f,ext);if(ext.equals("iso"))IsoDiscIdentity.require(()->new FileInputStream(f),IsoDiscIdentity.Kind.PS2);return;}
        if(p==StorePlatform.PSP){
            try(InputStream in=new FileInputStream(f)){PspFormat.validate("game."+ext,in);}
            if(ext.equals("iso"))IsoDiscIdentity.require(()->new FileInputStream(f),IsoDiscIdentity.Kind.PSP);
            return;
        }
        if(ext.equals("zip")){
            File dir=f.getParentFile();
            if(dir==null||dir.getUsableSpace()<f.length()+StagedRom.ARCHIVE_LIMIT+AuthorizedRomDownload.RESERVE)
                throw new IOException("Insufficient space to safely validate ZIP");
            try(InputStream in=new FileInputStream(f);StagedRom staged=StagedRom.read(in,"game.zip",dir)){
                if(staged.system!=cartridge(p))throw new IOException("Archive belongs to a different console");
            }
        }else if(RomHeader.detectFile(f)!=cartridge(p))throw new IOException("ROM belongs to a different console");
    }
    static File download(StorePlatform p,String url,String sha,File dir,AuthorizedRomDownload.Progress progress)throws IOException{
        String ext=validate(p,url,sha);
        long limit=limit(p,ext);
        return AuthorizedRomDownload.transfer(url,sha,dir,ext,limit,f->screen(p,f,ext),progress);
    }
    static File libraryDir(File root,ConsoleSystem p){
        return p==ConsoleSystem.GAME_BOY?new File(root,"roms"):new File(root,"roms/"+p.id);
    }
    /** Returns the verified canonical cartridge; does not delete the download. */
    static File installCartridge(File root,StorePlatform p,File source)throws IOException{
        if(cartridge(p)==null||!stored(p,source.getName())||
            !AuthorizedRomDownload.hash(source).equals(source.getName().substring(0,64)))throw new IOException("Download integrity mismatch");
        String ext=PspFormat.extension(source.getName());
        if(!source.isFile()||source.length()<=0||source.length()>limit(p,ext))throw new IOException("Invalid or oversized cartridge file");
        long needed=source.length()+AuthorizedRomDownload.RESERVE+(ext.equals("zip")?StagedRom.ARCHIVE_LIMIT:0);
        if(root.getUsableSpace()<needed)throw new IOException("Insufficient space for safe cartridge staging");
        File staging=new File(root,"import-staging");
        try(InputStream in=new FileInputStream(source);StagedRom rom=StagedRom.read(in,source.getName(),staging)){
            if(rom.system!=cartridge(p))throw new IOException("ROM belongs to a different console");
            String id=AuthorizedRomDownload.hash(rom.file);
            File dir=libraryDir(root,rom.system);
            if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Cannot create library");
            File dest=new File(dir,id+"."+rom.system.extension);
            if(dest.exists()){
                if(!dest.isFile()||!AuthorizedRomDownload.hash(dest).equals(id))throw new IOException("Existing library ROM integrity mismatch");
            }else if(!rom.file.renameTo(dest))throw new IOException("Cannot install ROM");
            return dest;
        }
    }
}
