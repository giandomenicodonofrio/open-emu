package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
public final class DsImportSmoke {
    static void put(byte[] b,int at,int v){for(int i=0;i<4;i++)b[at+i]=(byte)(v>>>(8*i));}
    static byte[] rom(){
        byte[] b=new byte[1024*1024];
        put(b,0x20,0x4000);put(b,0x24,0x02000000);put(b,0x28,0x02000000);put(b,0x2c,4);
        put(b,0x30,0x4200);put(b,0x34,0x03800000);put(b,0x38,0x03800000);put(b,0x3c,4);
        int crc=RomHeader.ndsCrc(b);b[0x15e]=(byte)crc;b[0x15f]=(byte)(crc>>>8);return b;
    }
    public static void main(String[] args)throws Exception{
        File d=Files.createTempDirectory("nds-import").toFile();byte[] b=rom();
        try(StagedRom r=StagedRom.read(new ByteArrayInputStream(b),"test.nds",d)){if(r.system!=ConsoleSystem.NINTENDO_DS||r.file.length()!=b.length)throw new AssertionError();}
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(o)){z.putNextEntry(new ZipEntry("../../test.nds"));z.write(b);z.closeEntry();}
        try(StagedRom r=StagedRom.read(new ByteArrayInputStream(o.toByteArray()),"test.zip",d)){if(r.system!=ConsoleSystem.NINTENDO_DS||!r.name.equals("test.nds"))throw new AssertionError();}
        if(d.list().length!=0)throw new AssertionError("temp files left behind");
        b[0x20]^=1;try{StagedRom.read(new ByteArrayInputStream(b),"bad.nds",d);throw new AssertionError();}catch(IOException expected){}
        d.delete();System.out.println("DS header and streamed ROM/ZIP import passed");
    }
}
