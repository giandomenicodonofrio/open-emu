package io.openemu.mobile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
public final class IsoDiscIdentitySmoke {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void both(byte[] b,int pos,int value,int width){
        for(int i=0;i<width;i++){b[pos+i]=(byte)(value>>(8*i));b[pos+width+i]=(byte)(value>>(8*(width-1-i)));}
    }
    static int record(byte[] b,int p,String name,int lba,int size,boolean dir){
        byte[] n=name.getBytes(StandardCharsets.US_ASCII);int len=33+n.length+(n.length%2==0?1:0);
        b[p]=(byte)len;both(b,p+2,lba,4);both(b,p+10,size,4);b[p+25]=(byte)(dir?2:0);
        both(b,p+28,1,2);b[p+32]=(byte)n.length;System.arraycopy(n,0,b,p+33,n.length);return len;
    }
    static byte[] fixture(String kind){
        byte[] b=new byte[32*2048];int p=16*2048;
        System.arraycopy(new byte[]{1,67,68,48,48,49,1},0,b,p,7);
        both(b,p+80,32,4);both(b,p+128,2048,2);record(b,p+156,"\0",20,2048,true);
        int r=20*2048;r+=record(b,r,"\0",20,2048,true);r+=record(b,r,"\1",20,2048,true);
        if(kind.equals("PSP")||kind.equals("MIXED")){
            r+=record(b,r,"PSP_GAME",21,2048,true);r+=record(b,r,"UMD_DATA.BIN;1",22,20,false);
        }
        if(kind.equals("PS2")||kind.equals("PS1")||kind.equals("MIXED")){
            byte[] cnf=(kind.equals("PS1")?"BOOT = cdrom:\\SLUS_000.00;1\r\n":"BOOT2 = cdrom0:\\SLUS_000.00;1\r\n").getBytes(StandardCharsets.US_ASCII);
            record(b,r,"SYSTEM.CNF;1",23,cnf.length,false);System.arraycopy(cnf,0,b,23*2048,cnf.length);
        }
        return b;
    }
    static IsoDiscIdentity.Kind detect(byte[] data)throws IOException{return IsoDiscIdentity.detect(()->new ByteArrayInputStream(data));}
    public static void main(String[] args)throws Exception{
        for(String kind:new String[]{"PSP","PS2","PS1","UNKNOWN","MIXED"})
            check(detect(fixture(kind))==IsoDiscIdentity.Kind.valueOf(kind.equals("MIXED")?"UNKNOWN":kind));
        check(detect(new byte[64])==IsoDiscIdentity.Kind.UNKNOWN);
        byte[] bad=fixture("PS2");bad[16*2048+162]=1;check(detect(bad)==IsoDiscIdentity.Kind.UNKNOWN);
        check(detect(Arrays.copyOf(fixture("PS2"),21*2048))==IsoDiscIdentity.Kind.UNKNOWN);
        try{IsoDiscIdentity.require(()->new ByteArrayInputStream(fixture("PS2")),IsoDiscIdentity.Kind.PSP);throw new AssertionError();}catch(IOException expected){}
        System.out.println("ISO console identity fixture passed");
    }
}
