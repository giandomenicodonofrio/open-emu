package io.openemu.mobile;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Play! default directory-backed cards, not ARMSX2 raw images.
 * All access is serialized on the PS2 worker, while the VM is unloaded. */
final class PlayMemoryCards {
    private static final long MAX_BYTES=32L*1024*1024;
    private static final int MAX_ENTRIES=2048,MAX_DEPTH=8;
    private final File vfs;
    PlayMemoryCards(File files)throws IOException{
        vfs=directory(directory(Ps2CoreManager.playRoot(files),"Play Data Files"),"vfs");
    }
    private static File child(File dir,String name)throws IOException{
        File f=new File(dir,name);
        if(!f.getAbsoluteFile().equals(f.getCanonicalFile()))throw new IOException("Unexpected card path");
        return f;
    }
    private static File directory(File dir,String name)throws IOException{
        File f=child(dir,name);
        if(!f.isDirectory()&&!f.mkdirs()&&!f.isDirectory())throw new IOException("Cannot create card directory");
        return f;
    }
    private File slot(int n,boolean previous)throws IOException{
        if(n<0||n>1)throw new IOException("Unknown Play! slot");
        return child(vfs,"mc"+n+(previous?".previous":""));
    }
    private String prefix(int n){return "openemu-play-card-v1/mc"+n+"/";}
    /** A crash between the two restore renames must not create an empty
     * replacement card. Recover the previous directory before VM init. */
    void recover()throws IOException{
        for(int n=0;n<2;n++){
            File current=slot(n,false),previous=slot(n,true);
            if(previous.exists()&&!previous.isDirectory())throw new IOException("Invalid previous card");
            if(current.exists()&&!current.isDirectory())throw new IOException("Invalid current card");
            if(!current.exists()&&previous.isDirectory()&&!previous.renameTo(current))
                throw new IOException("Cannot recover previous Play! card");
        }
    }
    String summary()throws IOException{
        recover();StringBuilder s=new StringBuilder("Play! virtual cards:");
        for(int n=0;n<2;n++)s.append("\nSlot ").append(n+1).append(": ")
            .append(slot(n,false).isDirectory()?"directory present":"not yet created")
            .append(slot(n,true).isDirectory()?" · previous backup available":"");
        return s.toString();
    }
    private static String[] parts(String name)throws IOException{
        if(name.isEmpty()||name.length()>512||name.indexOf('\\')>=0)throw new IOException("Invalid archive path");
        String[] parts=name.split("/",-1);
        if(parts.length>MAX_DEPTH)throw new IOException("Card path too deep");
        for(String part:parts){
            if(part.isEmpty()||part.equals(".")||part.equals("..")||part.length()>128||part.indexOf(':')>=0)
                throw new IOException("Invalid card filename");
            for(int i=0;i<part.length();i++)if(Character.isISOControl(part.charAt(i)))throw new IOException("Invalid card filename");
        }
        return parts;
    }
    private static final class Budget{
        int entries;long bytes;
        void entry()throws IOException{if(++entries>MAX_ENTRIES)throw new IOException("Too many card entries");}
        void add(int n)throws IOException{if(n>MAX_BYTES-bytes)throw new IOException("Card exceeds backup limit");bytes+=n;}
    }
    private static void copy(InputStream in,OutputStream out,Budget budget)throws IOException{
        byte[] buffer=new byte[32768];int n;
        while((n=in.read(buffer))!=-1){if(n==0)continue;budget.add(n);out.write(buffer,0,n);}
    }
    void exportCard(int n,boolean previous,OutputStream out)throws IOException{
        if(out==null)throw new IOException("Cannot open destination");
        recover();
        File root=slot(n,previous);
        if(!root.isDirectory())throw new IOException("Card directory not available");
        try(ZipOutputStream zip=new ZipOutputStream(out)){
            zip.putNextEntry(new ZipEntry(prefix(n)));zip.closeEntry();
            exportTree(root,"",prefix(n),zip,new Budget());
            zip.finish();
        }
    }
    private static void exportTree(File dir,String relative,String prefix,ZipOutputStream zip,Budget budget)throws IOException{
        File[] children=dir.listFiles();
        if(children==null)throw new IOException("Cannot list card");
        Arrays.sort(children,Comparator.comparing(File::getName));
        for(File listed:children){
            File f=child(dir,listed.getName());
            String name=relative+f.getName();parts(name);budget.entry();
            if(f.isDirectory()){
                zip.putNextEntry(new ZipEntry(prefix+name+"/"));zip.closeEntry();
                exportTree(f,name+"/",prefix,zip,budget);
            }else if(f.isFile()){
                zip.putNextEntry(new ZipEntry(prefix+name));
                try(InputStream in=new FileInputStream(f)){copy(in,zip,budget);}
                zip.closeEntry();
            }else throw new IOException("Unsupported card entry");
        }
    }
    void restoreCard(int n,InputStream in)throws IOException{
        if(in==null)throw new IOException("Cannot open card archive");
        recover();
        File current=slot(n,false),previous=slot(n,true);
        if(previous.exists())throw new IOException("Export and clear the previous backup before another restore");
        File stage=File.createTempFile(".play-card-",".stage",vfs);
        if(!stage.delete()||!stage.mkdir())throw new IOException("Cannot stage card");
        boolean committed=false;
        try{
            extract(n,in,stage);
            if(current.exists()&&!current.renameTo(previous))throw new IOException("Cannot preserve previous card");
            if(!stage.renameTo(current)){
                if(previous.exists()&&!previous.renameTo(current))throw new IOException("Restore failed; previous card retained for recovery");
                throw new IOException("Cannot commit card restore");
            }
            committed=true;
        }finally{if(!committed)deleteTree(stage);}
    }
    private void extract(int n,InputStream in,File stage)throws IOException{
        // Spool a bounded archive and require a readable central directory.
        // Streaming ZipInputStream alone can accept a truncated archive.
        File archive=File.createTempFile(".play-archive-",".zip",vfs);
        try{
            try(FileOutputStream out=new FileOutputStream(archive)){
                long size=0;byte[] buffer=new byte[32768];int count;
                while((count=in.read(buffer))!=-1){
                    if(count==0)continue;
                    if(count>40L*1024*1024-size)throw new IOException("Compressed card backup exceeds limit");
                    out.write(buffer,0,count);size+=count;
                }
            }
            try(ZipFile zip=new ZipFile(archive)){
                if(zip.size()<1||zip.size()>MAX_ENTRIES+1)throw new IOException("Invalid card archive entry count");
                String prefix=prefix(n);
                Enumeration<? extends ZipEntry> entries=zip.entries();
                ZipEntry first=entries.nextElement();
                if(!first.isDirectory()||!prefix.equals(first.getName())||first.getSize()!=0||first.getCrc()!=0)
                    throw new IOException("Expected Open Emu Play! backup for selected slot");
                Budget budget=new Budget();Set<String> seen=new HashSet<>();
                while(entries.hasMoreElements()){
                    ZipEntry entry=entries.nextElement();
                    budget.entry();String name=entry.getName();
                    if(!name.startsWith(prefix))throw new IOException("Foreign card archive entry");
                    String relative=name.substring(prefix.length());
                    if(entry.isDirectory())relative=relative.substring(0,relative.length()-1);
                    String[] parts=parts(relative);
                    if(!seen.add(relative))throw new IOException("Duplicate card archive entry");
                    File dir=stage;
                    for(int i=0;i<parts.length-1;i++)dir=directory(dir,parts[i]);
                    File target=child(dir,parts[parts.length-1]);
                    if(entry.isDirectory()){
                        if(entry.getSize()!=0||entry.getCrc()!=0)throw new IOException("Invalid directory entry");
                        directory(dir,parts[parts.length-1]);
                    }else{
                        if(entry.getSize()<0||entry.getSize()>MAX_BYTES-budget.bytes||entry.getCrc()<0)
                            throw new IOException("Invalid card entry size or checksum");
                        if(!target.createNewFile())throw new IOException("Conflicting card archive entry");
                        long before=budget.bytes;CRC32 crc=new CRC32();
                        try(InputStream checked=new CheckedInputStream(zip.getInputStream(entry),crc);
                            FileOutputStream out=new FileOutputStream(target)){
                            copy(checked,out,budget);out.getFD().sync();
                        }
                        if(budget.bytes-before!=entry.getSize()||crc.getValue()!=entry.getCrc())
                            throw new IOException("Card entry size or checksum mismatch");
                    }
                }
            }
        }finally{archive.delete();}
    }
    void clearPrevious(int n)throws IOException{
        recover();
        File previous=slot(n,true);
        if(previous.exists())deleteTree(previous);
    }
    private static void deleteTree(File f)throws IOException{
        if(!f.exists())return;
        if(!f.getAbsoluteFile().equals(f.getCanonicalFile()))throw new IOException("Unexpected backup path");
        if(f.isDirectory()){
            File[] files=f.listFiles();if(files==null)throw new IOException("Cannot list backup");
            for(File entry:files)deleteTree(entry);
        }
        if(!f.delete())throw new IOException("Cannot remove backup");
    }
}
