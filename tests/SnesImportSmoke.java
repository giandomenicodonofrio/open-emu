package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
public final class SnesImportSmoke {
    static byte[] rom(int skip){
        byte[] b=new byte[32768+skip];int at=skip+0x7fc0;b[at+21]=0x20;b[at+22]=2;b[at+23]=5;b[at+24]=3;b[at+25]=1;
        b[at+28]=(byte)255;b[at+29]=(byte)255;b[at+61]=(byte)128;return b;
    }
    public static void main(String[] args)throws Exception{
        File d=Files.createTempDirectory("sfc-import").toFile();
        for(int skip:new int[]{0,512}){
            byte[] b=rom(skip);
            if(RomHeader.detect(b)!=ConsoleSystem.SNES)throw new AssertionError("SNES routing");
            try(StagedRom r=StagedRom.read(new ByteArrayInputStream(b),"test.smc",d)){if(r.system!=ConsoleSystem.SNES)throw new AssertionError("disk");}
            ByteArrayOutputStream o=new ByteArrayOutputStream();
            try(ZipOutputStream z=new ZipOutputStream(o)){z.putNextEntry(new ZipEntry("folder/test.sfc"));z.write(b);z.closeEntry();}
            try(StagedRom r=StagedRom.read(new ByteArrayInputStream(o.toByteArray()),"test.zip",d)){if(r.system!=ConsoleSystem.SNES)throw new AssertionError("zip");}
        }
        byte[] b=rom(0);b[0x7fc0+22]=0x13;
        try{RomHeader.detect(b);throw new AssertionError("unsupported coprocessor");}catch(IOException expected){}
        if(d.list().length!=0)throw new AssertionError("temp files");d.delete();System.out.println("SNES import tests passed");
    }
}
