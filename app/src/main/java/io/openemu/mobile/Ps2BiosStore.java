package io.openemu.mobile;

import java.io.*;
import java.util.*;

/** Private inventory; only one selected ROM0 is exposed to ARMSX2 as active.bin.
 * Caller serializes all operations on the PS2 worker. No URI grants retained. */
final class Ps2BiosStore {
    private static final int LIMIT=32;
    private final File vault, active, selection;
    Ps2BiosStore(File base) throws IOException {
        vault=directory(new File(base,"bios-library"));
        active=new File(directory(new File(base,"system/pcsx2/bios")),"active.bin");
        selection=new File(base,"bios-selection");
    }
    static File directory(File p) throws IOException {
        if(!p.isDirectory()&&!p.mkdirs()&&!p.isDirectory()) throw new IOException("Cannot create "+p.getName());
        return p;
    }
    List<Ps2Bios> list() throws IOException {
        File[] files=vault.listFiles((dir,name)->name.matches("[0-9a-f]{64}\\.bin"));
        if(files==null) throw new IOException("Cannot list BIOS inventory");
        if(files.length>LIMIT) throw new IOException("BIOS inventory exceeds limit");
        Arrays.sort(files,(a,b)->a.getName().compareTo(b.getName()));
        List<Ps2Bios> result=new ArrayList<>();
        for(File f:files) {
            Ps2Bios b=Ps2Bios.inspect(f);
            if(!f.getName().equals(b.hash+".bin")) throw new IOException("BIOS integrity mismatch: "+f.getName());
            result.add(b);
        }
        return result;
    }
    Ps2Bios importBios(InputStream in) throws IOException {
        byte[] data=Ps2Bios.read(in);
        Ps2Bios b=Ps2Bios.inspect(data);
        File dest=new File(vault,b.hash+".bin");
        if(dest.isFile()) {
            if(!Ps2Bios.inspect(dest).hash.equals(b.hash)) throw new IOException("Existing BIOS integrity mismatch");
            return b;
        }
        if(list().size()>=LIMIT) throw new IOException("Maximum 32 BIOS images");
        write(dest,data);
        return b;
    }
    String selected() throws IOException {
        if(!selection.exists()) return "auto";
        if(selection.length()>64) throw new IOException("Invalid BIOS selection");
        byte[] data=new byte[(int)selection.length()];
        try(DataInputStream in=new DataInputStream(new FileInputStream(selection))) { in.readFully(data); }
        String value=new String(data,java.nio.charset.StandardCharsets.US_ASCII);
        if(!value.equals("auto")&&!value.matches("[0-9a-f]{64}")) throw new IOException("Invalid BIOS selection");
        return value;
    }
    void select(String hash) throws IOException {
        if(!hash.equals("auto")) {
            boolean found=false;
            for(Ps2Bios b:list()) if(b.hash.equals(hash)) { found=true; break; }
            if(!found) throw new IOException("Unknown BIOS");
        }
        write(selection,hash.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }
    void remove(String hash) throws IOException {
        if(!hash.matches("[0-9a-f]{64}")) throw new IOException("Invalid BIOS identifier");
        File file=new File(vault,hash+".bin");
        if(!file.isFile()) throw new IOException("Unknown BIOS");
        // Clear any staged copy; next probe stages the current selection.
        if(active.exists()&&!active.delete()) throw new IOException("Cannot clear active BIOS");
        if(selected().equals(hash)) select("auto");
        if(!file.delete()) throw new IOException("Cannot remove BIOS");
    }
    Ps2Bios prepareActive() throws IOException {
        List<Ps2Bios> all=list();
        String selected=selected();
        Ps2Bios chosen=null;
        for(Ps2Bios b:all) if(selected.equals("auto")||selected.equals(b.hash)) { chosen=b; break; }
        if(chosen==null) {
            if(active.exists()&&!active.delete()) throw new IOException("Cannot clear active BIOS");
            if(!selected.equals("auto")) throw new IOException("Selected BIOS missing");
            return null;
        }
        byte[] bytes;
        try(InputStream in=new FileInputStream(new File(vault,chosen.hash+".bin"))) { bytes=Ps2Bios.read(in); }
        if(!Ps2Bios.hash(bytes).equals(chosen.hash)) throw new IOException("BIOS changed during preparation");
        write(active,bytes);
        return chosen;
    }
    private static void write(File dest,byte[] bytes) throws IOException {
        File tmp=File.createTempFile(".staging-",".tmp",dest.getParentFile());
        try {
            try(FileOutputStream out=new FileOutputStream(tmp)) { out.write(bytes); out.getFD().sync(); }
            if(!tmp.renameTo(dest)) throw new IOException("Cannot commit "+dest.getName());
        } finally { if(tmp.exists()) tmp.delete(); }
    }
}
