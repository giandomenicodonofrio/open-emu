package io.openemu.mobile;
import java.io.*;
public final class PspFormatSmoke {
    static void reject(String name,byte[] b)throws Exception{
        try{PspFormat.validate(name,new ByteArrayInputStream(b));throw new AssertionError("Accepted invalid "+name);}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        byte[] iso=new byte[32775];iso[32768]=1;System.arraycopy(new byte[]{'C','D','0','0','1',1},0,iso,32769,6);
        PspFormat.validate("test.ISO",new ByteArrayInputStream(iso));
        byte[] cso=new byte[24];System.arraycopy(new byte[]{'C','I','S','O'},0,cso,0,4);PspFormat.validate("test.cso",new ByteArrayInputStream(cso));
        byte[] pbp=new byte[40];pbp[1]='P';pbp[2]='B';pbp[3]='P';PspFormat.validate("EBOOT.PBP",new ByteArrayInputStream(pbp));
        reject("bad.iso",new byte[32775]);reject("bad.cso",new byte[10]);reject("bad.pbp",new byte[40]);reject("bad.zip",new byte[40]);
        if(!PspFormat.supported("TEST.ISO")||PspFormat.supported("file.zip"))throw new AssertionError();
        System.out.println("PSP file format screening passed");
    }
}
