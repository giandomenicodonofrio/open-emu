package io.openemu.mobile;

import java.io.*;
import java.security.*;
import java.util.*;

/** Private, disk-backed PS2 staging. No extraction and no external paths. */
final class Ps2DiscStore {
    private final File root;
    Ps2DiscStore(File base)throws IOException { root=Ps2BiosStore.directory(new File(base,"games")); }
    static int countExisting(File directory){
        String[] files=directory.list((dir,name)->name.matches("[0-9a-f]{64}\\.(iso|chd)")&&new File(dir,name).isFile());
        return files==null?0:files.length;
    }
    static String extension(String name)throws IOException {
        String n=name.toLowerCase(Locale.ROOT);
        if(n.endsWith(".iso"))return "iso";
        if(n.endsWith(".chd"))return "chd";
        throw new IOException("Select an uncompressed ISO or CHD v5 image");
    }
    interface Progress { void bytes(long count); }
    File importDisc(InputStream in,String name,long expected)throws IOException { return importDisc(in,name,expected,null); }
    File importDisc(InputStream in,String name,long expected,Progress progress)throws IOException {
        String ext=extension(name);
        long limit=AuthorizedRomDownload.LIMIT,reserve=AuthorizedRomDownload.RESERVE;
        if(in==null)throw new IOException("Cannot open disc");
        if(expected==0||expected>limit||expected>root.getUsableSpace()-reserve)
            throw new IOException("Disc exceeds limit or available storage");
        File tmp=File.createTempFile("disc-",".part",root);
        try {
            MessageDigest digest;
            try{digest=MessageDigest.getInstance("SHA-256");}
            catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
            long count=0,lastReport=0;
            byte[] buffer=new byte[128*1024];
            try(FileOutputStream out=new FileOutputStream(tmp)){
                int n;
                while((n=in.read(buffer))!=-1) {
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Import cancelled");
                    if(n==0)continue;
                    if(n>limit-count||root.getUsableSpace()<reserve+n)throw new IOException("Disc limit or storage reserve reached");
                    out.write(buffer,0,n);digest.update(buffer,0,n);count+=n;
                    if(progress!=null&&count-lastReport>=16L*1024*1024){progress.bytes(count);lastReport=count;}
                }
                out.getFD().sync();
                if(progress!=null)progress.bytes(count);
            }
            if(expected>=0&&count!=expected)throw new IOException("Disc size differs from provider metadata");
            AuthorizedRomDownload.verifyHeader(tmp,ext);
            if(ext.equals("iso"))IsoDiscIdentity.require(()->new FileInputStream(tmp),IsoDiscIdentity.Kind.PS2);
            StringBuilder id=new StringBuilder(64);
            for(byte b:digest.digest())id.append(String.format(Locale.ROOT,"%02x",b&255));
            File dest=new File(root,id+"."+ext);
            if(dest.exists()) {
                if(!AuthorizedRomDownload.hash(dest).equals(id.toString()))throw new IOException("Existing disc integrity mismatch");
            } else if(!tmp.renameTo(dest))throw new IOException("Cannot commit disc image");
            writeTitle(dest,name);
            return dest;
        }finally{if(tmp.exists())tmp.delete();}
    }
    /** Move a verified store download into the library without duplicating gigabytes.
     * Caller uses a private, content-addressed source; existing discs are never overwritten. */
    File adoptVerified(File source,String name)throws IOException {
        if(source==null||!source.isFile()||!source.getName().matches("[0-9a-f]{64}\\.(iso|chd)"))
            throw new IOException("Invalid verified image");
        String id=source.getName().substring(0,64),ext=extension(source.getName());
        if(!AuthorizedRomDownload.hash(source).equals(id))throw new IOException("Stored image integrity mismatch");
        AuthorizedRomDownload.verifyHeader(source,ext);
        if(ext.equals("iso"))IsoDiscIdentity.require(()->new FileInputStream(source),IsoDiscIdentity.Kind.PS2);
        File dest=new File(root,source.getName());
        if(dest.exists()){
            if(!AuthorizedRomDownload.hash(dest).equals(id))throw new IOException("Existing library image integrity mismatch");
            writeTitle(dest,name);
            // Keep the source if cleanup fails; the library already has the verified disc.
            source.delete();return dest;
        }
        // Both directories are in internal app storage. Fail closed if rename fails.
        writeTitle(dest,name);
        if(!source.renameTo(dest)){
            new File(root,dest.getName()+".title").delete();
            throw new IOException("Cannot move verified image into library");
        }
        return dest;
    }
    File resolve(String id)throws IOException {
        if(id==null||!id.matches("[0-9a-f]{64}\\.(iso|chd)"))throw new IOException("Invalid disc identifier");
        File f=new File(root,id);
        if(!f.isFile())throw new IOException("Disc not found");
        String ext=extension(id);AuthorizedRomDownload.verifyHeader(f,ext);
        if(ext.equals("iso"))IsoDiscIdentity.require(()->new FileInputStream(f),IsoDiscIdentity.Kind.PS2);
        return f;
    }
    List<File> list()throws IOException {
        File[] files=root.listFiles((d,n)->n.matches("[0-9a-f]{64}\\.(iso|chd)")&&new File(d,n).isFile());
        if(files==null)throw new IOException("Cannot list discs");
        Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        return Arrays.asList(files);
    }
    String title(File disc) {
        File f=new File(root,disc.getName()+".title");
        if(f.isFile()&&f.length()<=1024)try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
            byte[] bytes=new byte[(int)f.length()];in.readFully(bytes);
            String title=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
            if(!title.isEmpty())return title;
        }catch(IOException ignored){}
        return disc.getName();
    }
    private void writeTitle(File disc,String name)throws IOException {
        String title=name.replaceAll("[\\p{Cntrl}]"," ").trim();
        if(title.length()>180)title=title.substring(0,180);
        File tmp=File.createTempFile("title-",".tmp",root);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(title.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();
            }
            if(!tmp.renameTo(new File(root,disc.getName()+".title")))throw new IOException("Cannot save disc title");
        }finally{if(tmp.exists())tmp.delete();}
    }
}
