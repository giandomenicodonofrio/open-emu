package io.openemu.mobile;

import java.io.*;
import java.util.Locale;
import java.util.zip.*;

/** Import a raw ROM or one ROM from an archive; never extract archive paths to disk. */
final class RomImport {
    static final int ROM_LIMIT=32*1024*1024;
    private static final int ZIP_LIMIT=48*1024*1024;
    private static final int MAX_ENTRIES=128;

    static final class Result {
        final String name;
        final byte[] bytes;
        final ConsoleSystem system;
        Result(String name,byte[] bytes,ConsoleSystem system){
            this.name=name;this.bytes=bytes;this.system=system;
        }
    }

    static Result read(InputStream input,String name)throws IOException{
        if(input==null)throw new IOException("Cannot open file");
        byte[] file=bounded(input,ZIP_LIMIT);
        boolean signature=file.length>=4&&file[0]==0x50&&file[1]==0x4b&&
            ((file[2]==3&&file[3]==4)||(file[2]==5&&file[3]==6)||(file[2]==7&&file[3]==8));
        if(signature||name.toLowerCase(Locale.ROOT).endsWith(".zip"))return archive(file);
        if(file.length>ROM_LIMIT)throw new IOException("ROM exceeds 32 MB");
        return new Result(name,file,RomHeader.detect(file));
    }

    private static Result archive(byte[] file)throws IOException{
        Result result=null;
        IOException invalid=null;
        int entries=0,total=0;
        byte[] buffer=new byte[8192];
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(file))){
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null){
                if(++entries>MAX_ENTRIES)throw new IOException("ZIP contains too many entries");
                String path=entry.getName().replace('\\','/');
                String name=path.substring(path.lastIndexOf('/')+1);
                String lower=name.toLowerCase(Locale.ROOT);
                boolean candidate=!entry.isDirectory()&&!path.startsWith("__MACOSX/")&&!name.startsWith(".")&&
                    (lower.endsWith(".gb")||lower.endsWith(".gbc")||lower.endsWith(".gba")||lower.endsWith(".nes")||lower.endsWith(".sfc")||lower.endsWith(".smc"));
                ByteArrayOutputStream out=candidate?new ByteArrayOutputStream():null;
                int n;
                while((n=zip.read(buffer))!=-1){
                    if(n==0)continue;
                    total+=n;
                    if(total>ZIP_LIMIT)throw new IOException("ZIP expands beyond 48 MB");
                    if(out!=null){
                        if(out.size()+n>ROM_LIMIT)throw new IOException("ROM exceeds 32 MB");
                        out.write(buffer,0,n);
                    }
                }
                zip.closeEntry();
                if(out!=null){
                    byte[] bytes=out.toByteArray();
                    ConsoleSystem system;
                    try{system=RomHeader.detect(bytes);}catch(IOException e){invalid=e;continue;}
                    if(result!=null)throw new IOException("ZIP contains multiple compatible ROMs. Extract and import each game separately.");
                    result=new Result(name,bytes,system);
                }
            }
        }
        if(result==null)throw new IOException(invalid==null?"ZIP contains no supported .gb, .gbc or .gba ROM":"Invalid ROM in ZIP: "+invalid.getMessage());
        return result;
    }

    private static byte[] bounded(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
        while((n=in.read(buffer))!=-1){
            if(n==0)continue;
            if(out.size()+n>max)throw new IOException("File exceeds 48 MB");
            out.write(buffer,0,n);
        }
        return out.toByteArray();
    }
}
