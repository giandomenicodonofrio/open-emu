package io.openemu.mobile;

import java.io.*;
import java.util.Locale;
import java.util.zip.*;

/** Disk-backed importer. A ZIP entry is never interpreted as an output filesystem path. */
final class StagedRom implements Closeable {
    static final long ROM_LIMIT=128L*1024*1024, ARCHIVE_LIMIT=160L*1024*1024;
    final File file;final String name;final ConsoleSystem system;
    private StagedRom(File file,String name,ConsoleSystem system){this.file=file;this.name=name;this.system=system;}
    public void close(){file.delete();}
    private static long copy(InputStream in,OutputStream out,long max)throws IOException{
        byte[] b=new byte[32768];long total=0;int n;
        while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Import cancelled");if(n==0)continue;total+=n;if(total>max)throw new IOException("ROM or archive exceeds size limit");if(out!=null)out.write(b,0,n);}
        return total;
    }
    static StagedRom read(InputStream input,String name,File directory)throws IOException{
        if(input==null)throw new IOException("Cannot open file");
        directory.mkdirs();
        File source=File.createTempFile("import-",".tmp",directory);
        boolean keep=false;
        try{
            try(OutputStream out=new FileOutputStream(source)){copy(input,out,ARCHIVE_LIMIT);}
            boolean zip;
            try(InputStream in=new FileInputStream(source)){
                int a=in.read(),b=in.read(),c=in.read(),d=in.read();
                zip=a==0x50&&b==0x4b&&((c==3&&d==4)||(c==5&&d==6)||(c==7&&d==8));
            }
            if(zip||name.toLowerCase(Locale.ROOT).endsWith(".zip"))return unzip(source,directory);
            if(source.length()>ROM_LIMIT)throw new IOException("ROM exceeds 128 MB");
            ConsoleSystem system=RomHeader.detectFile(source);
            keep=true;return new StagedRom(source,name,system);
        }finally{if(!keep)source.delete();}
    }
    private static StagedRom unzip(File source,File directory)throws IOException{
        StagedRom result=null;boolean success=false;long expanded=0;int count=0;
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(new FileInputStream(source)))){
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null){
                if(++count>128)throw new IOException("ZIP contains too many entries");
                String path=entry.getName().replace('\\','/');
                String name=path.substring(path.lastIndexOf('/')+1),lower=name.toLowerCase(Locale.ROOT);
                boolean candidate=!entry.isDirectory()&&!name.startsWith(".")&&!path.startsWith("__MACOSX/")&&(lower.endsWith(".gb")||lower.endsWith(".gbc")||lower.endsWith(".gba")||lower.endsWith(".nds")||lower.endsWith(".nes")||lower.endsWith(".sfc")||lower.endsWith(".smc"));
                if(!candidate){expanded+=copy(zip,null,ARCHIVE_LIMIT-expanded);zip.closeEntry();continue;}
                File file=File.createTempFile("rom-",".tmp",directory);boolean keep=false;
                try{
                    try(OutputStream out=new FileOutputStream(file)){expanded+=copy(zip,out,Math.min(ROM_LIMIT,ARCHIVE_LIMIT-expanded));}
                    zip.closeEntry();
                    ConsoleSystem system;
                    try{system=RomHeader.detectFile(file);}catch(IOException invalid){continue;}
                    if(result!=null)throw new IOException("ZIP contains multiple compatible ROMs. Import each separately.");
                    result=new StagedRom(file,name,system);keep=true;
                }finally{if(!keep)file.delete();}
            }
            if(result==null)throw new IOException("ZIP contains no supported ROM");
            success=true;return result;
        }finally{if(!success&&result!=null)result.close();}
    }
}
