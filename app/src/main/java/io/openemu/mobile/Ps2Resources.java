package io.openemu.mobile;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Extract trusted bundled resources only, never user-supplied archives.
 * Replace the resources directory without touching BIOS, cards or settings. */
final class Ps2Resources {
    private static final long MAX_BYTES=64L*1024*1024;
    static int install(InputStream archive,File system) throws IOException {
        File parent=Ps2BiosStore.directory(new File(system,"pcsx2"));
        File target=new File(parent,"resources");
        File old=new File(parent,"resources.previous");
        File stage=new File(parent,"resources.staging");
        if(old.exists()) {
            if(!target.exists()) { if(!old.renameTo(target)) throw new IOException("Cannot recover resources"); }
            else remove(old);
        }
        remove(stage);
        Ps2BiosStore.directory(stage);
        Set<String> names=new HashSet<>();
        long total=0;
        boolean committed=false;
        try {
            try(ZipInputStream zip=new ZipInputStream(archive)) {
                ZipEntry entry;
                byte[] buffer=new byte[65536];
                while((entry=zip.getNextEntry())!=null) {
                    String name=entry.getName();
                    if(entry.isDirectory()||name.length()>512||name.startsWith("/")||name.contains("\\")
                            ||!names.add(name)||names.size()>2048) throw new IOException("Invalid resource entry");
                    for(String part:name.split("/",-1)) if(part.isEmpty()||part.equals(".")||part.equals(".."))
                        throw new IOException("Unsafe resource path");
                    File dest=new File(stage,name);
                    if(!dest.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator))
                        throw new IOException("Resource escapes staging directory");
                    Ps2BiosStore.directory(dest.getParentFile());
                    try(FileOutputStream out=new FileOutputStream(dest)) {
                        int n;
                        while((n=zip.read(buffer))!=-1) {
                            total+=n;
                            if(total>MAX_BYTES) throw new IOException("Resource archive too large");
                            out.write(buffer,0,n);
                        }
                    }
                    zip.closeEntry();
                }
            }
            if(!new File(stage,"fonts/Roboto-Regular.ttf").isFile()||
                !new File(stage,"GameIndex.yaml").isFile()) throw new IOException("Required ARMSX2 resources missing");
            if(target.exists()&&!target.renameTo(old)) throw new IOException("Cannot stage previous resources");
            if(!stage.renameTo(target)) {
                if(old.exists()&&!old.renameTo(target)) throw new IOException("Resource rollback failed");
                throw new IOException("Cannot commit resources");
            }
            committed=true;
            remove(old);
            return names.size();
        } finally { if(!committed) remove(stage); }
    }
    private static void remove(File file) throws IOException {
        if(!file.exists()) return;
        if(file.isDirectory()) {
            File[] items=file.listFiles();
            if(items==null) throw new IOException("Cannot list resource staging");
            for(File child:items) remove(child);
        }
        if(!file.delete()) throw new IOException("Cannot remove "+file.getName());
    }
}
