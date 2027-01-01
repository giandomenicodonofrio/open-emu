package io.openemu.mobile;

import java.io.*;

/** ARMSX2 default shared slots. Must run on the PS2 worker after VM unload.
 * The core creates/formats new cards; the frontend never invents their format. */
final class Ps2MemoryCards {
    static final long RAW_8_MIB=16384L*528;
    private final File directory;
    Ps2MemoryCards(File base)throws IOException{
        directory=Ps2BiosStore.directory(new File(base,"system/pcsx2/memcards"));
    }
    File slot(int slot)throws IOException{
        if(slot<1||slot>2)throw new IOException("Unknown memory card slot");
        return new File(directory,slot==1?"Mcd001.ps2":"Mcd002.ps2");
    }
    String summary()throws IOException{
        StringBuilder text=new StringBuilder("Shared memory cards:");
        for(int i=1;i<=2;i++){
            File f=slot(i);
            text.append("\nSlot ").append(i).append(": ").append(f.isFile()?f.length()+" bytes":"not yet created by core");
        }
        return text.toString();
    }
    void exportCard(int number,OutputStream out)throws IOException{
        if(out==null)throw new IOException("Cannot open destination");
        File f=slot(number);
        if(!f.isFile()||f.length()!=RAW_8_MIB)throw new IOException("Only existing raw 8 MiB PS2 cards supported");
        try(InputStream in=new FileInputStream(f)){copy(in,out);}
    }
    void importCard(int number,InputStream in)throws IOException{
        if(in==null)throw new IOException("Cannot open memory card");
        File dest=slot(number);
        File tmp=File.createTempFile(".card-",".part",directory);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){copy(in,out);out.getFD().sync();}
            if(dest.exists()){
                // Preserve previous slot before replacement, without destroying
                // any earlier backup. User can export the current slot first.
                if(!dest.isFile()||dest.length()!=RAW_8_MIB)throw new IOException("Existing slot has an unsupported format");
                File backup=File.createTempFile("slot-"+number+"-",".backup",directory);
                boolean done=false;
                try{
                    try(InputStream prev=new FileInputStream(dest);FileOutputStream out=new FileOutputStream(backup)){
                        copy(prev,out);out.getFD().sync();
                    }
                    done=true;
                }finally{if(!done)backup.delete();}
            }
            if(!tmp.renameTo(dest))throw new IOException("Cannot commit memory card");
        }finally{if(tmp.exists())tmp.delete();}
    }
    private static void copy(InputStream in,OutputStream out)throws IOException{
        long n=0;byte[] b=new byte[32768];int count;
        while((count=in.read(b))!=-1){
            if(count==0)continue;
            if(count>RAW_8_MIB-n)throw new IOException("Unsupported raw card size");
            out.write(b,0,count);n+=count;
        }
        if(n!=RAW_8_MIB)throw new IOException("Expected an 8 MiB PS2 card with spare/ECC bytes");
    }
}
