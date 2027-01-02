package io.openemu.mobile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/** Bounded ISO9660 identification. Extension and volume descriptor alone
 * cannot distinguish PSP, PS2 and PS1. No guest executable is run. */
final class IsoDiscIdentity {
    enum Kind { PSP, PS2, PS1, UNKNOWN }
    interface Source { InputStream open() throws IOException; }
    private static final int SECTOR=2048, ROOT_LIMIT=1024*1024, CNF_LIMIT=16384;
    private static final long SCAN_LIMIT=64L*1024*1024;
    private static final Pattern BOOT2=Pattern.compile("(?im)^\\s*BOOT2\\s*=\\s*cdrom0:\\\\?[^\\r\\n]+");
    private static final Pattern BOOT=Pattern.compile("(?im)^\\s*BOOT\\s*=\\s*cdrom:\\\\?[^\\r\\n]+");
    private IsoDiscIdentity(){}
    static Kind detect(File file)throws IOException{return detect(()->new FileInputStream(file));}
    static void require(Source source,Kind expected)throws IOException{
        Kind actual=detect(source);
        if(actual!=expected)throw new IOException(actual==Kind.UNKNOWN?
            "Cannot identify this ISO. Select a verified "+expected+" game image.":
            "This ISO belongs to "+actual+", not "+expected+".");
    }
    static Kind detect(Source source)throws IOException{
        try{
            byte[] pvd=null;
            for(int i=16;i<80;i++){
                byte[] block=read(source,(long)i*SECTOR,SECTOR);
                if(!"CD001".equals(new String(block,1,5,StandardCharsets.US_ASCII))||block[6]!=1)return Kind.UNKNOWN;
                int type=block[0]&255;
                if(type==1){pvd=block;break;}
                if(type==255)return Kind.UNKNOWN;
            }
            if(pvd==null||both16(pvd,128)!=SECTOR)return Kind.UNKNOWN;
            long volume=both32(pvd,80);
            if(volume<17)return Kind.UNKNOWN;
            int len=pvd[156]&255;
            if(len<34||156+len>SECTOR||(pvd[181]&2)==0)return Kind.UNKNOWN;
            long rootLba=both32(pvd,158),rootSize=both32(pvd,166);
            if(!extent(rootLba,rootSize,volume)||rootSize>ROOT_LIMIT)return Kind.UNKNOWN;
            byte[] root=read(source,rootLba*SECTOR,(int)rootSize);
            boolean psp=false,umd=false;long cnfLba=-1,cnfSize=0;
            for(int pos=0;pos<root.length;){
                int record=root[pos]&255;
                if(record==0){pos=((pos/SECTOR)+1)*SECTOR;continue;}
                if(record<34||record>root.length-pos||record>SECTOR-pos%SECTOR)return Kind.UNKNOWN;
                int nameLength=root[pos+32]&255;
                if(nameLength<1||33+nameLength>record)return Kind.UNKNOWN;
                int flags=root[pos+25]&255;
                String name=new String(root,pos+33,nameLength,StandardCharsets.US_ASCII).toUpperCase(Locale.ROOT);
                int version=name.indexOf(';');if(version>=0)name=name.substring(0,version);
                if(name.endsWith("."))name=name.substring(0,name.length()-1);
                if(name.equals("PSP_GAME")&&(flags&2)!=0)psp=true;
                if(name.equals("UMD_DATA.BIN")&&(flags&2)==0)umd=true;
                if(name.equals("SYSTEM.CNF")&&(flags&2)==0){
                    if(cnfLba>=0||(flags&128)!=0)return Kind.UNKNOWN;
                    cnfLba=both32(root,pos+2);cnfSize=both32(root,pos+10);
                }
                pos+=record;
            }
            if(psp&&umd&&cnfLba<0)return Kind.PSP;
            if(psp||umd)return Kind.UNKNOWN;
            if(cnfLba<0||cnfSize>CNF_LIMIT||!extent(cnfLba,cnfSize,volume))return Kind.UNKNOWN;
            String config=new String(read(source,cnfLba*SECTOR,(int)cnfSize),StandardCharsets.US_ASCII);
            boolean ps2=BOOT2.matcher(config).find(),ps1=BOOT.matcher(config).find();
            return ps2==ps1?Kind.UNKNOWN:ps2?Kind.PS2:Kind.PS1;
        }catch(EOFException|IllegalArgumentException ex){return Kind.UNKNOWN;}
    }
    private static boolean extent(long lba,long size,long volume){
        return lba>=16&&size>0&&lba<volume&&(size+SECTOR-1)/SECTOR<=volume-lba;
    }
    private static int both16(byte[] b,int at){
        int le=(b[at]&255)|((b[at+1]&255)<<8);
        int be=((b[at+2]&255)<<8)|(b[at+3]&255);
        if(le!=be)throw new IllegalArgumentException("Invalid ISO endian fields");return le;
    }
    private static long both32(byte[] b,int at){
        long le=0,be=0;
        for(int i=0;i<4;i++){le|=(long)(b[at+i]&255)<<(8*i);be=(be<<8)|(b[at+4+i]&255);}
        if(le!=be)throw new IllegalArgumentException("Invalid ISO endian fields");return le;
    }
    private static byte[] read(Source source,long offset,int count)throws IOException{
        if(offset<0||count<0||offset>SCAN_LIMIT-count)throw new IllegalArgumentException("ISO metadata outside scan budget");
        try(InputStream input=source.open()){
            if(input==null)throw new IOException("Cannot open game image");
            long left=offset;
            while(left>0){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("ISO inspection interrupted");
                long skipped=input.skip(left);
                if(skipped<=0){if(input.read()<0)throw new EOFException();skipped=1;}
                left-=skipped;
            }
            byte[] data=new byte[count];new DataInputStream(input).readFully(data);return data;
        }
    }
}
