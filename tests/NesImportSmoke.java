package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
public final class NesImportSmoke {
    public static void main(String[] args)throws Exception{
        byte[] rom=new byte[16+16384+8192];rom[0]='N';rom[1]='E';rom[2]='S';rom[3]=26;rom[4]=1;rom[5]=1;
        if(RomHeader.detect(rom)!=ConsoleSystem.NES)throw new AssertionError("iNES routing");
        File d=Files.createTempDirectory("nes-import").toFile();
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(o)){z.putNextEntry(new ZipEntry("folder/test.nes"));z.write(rom);z.closeEntry();}
        try(StagedRom r=StagedRom.read(new ByteArrayInputStream(o.toByteArray()),"test.zip",d)){
            if(r.system!=ConsoleSystem.NES||r.file.length()!=rom.length)throw new AssertionError("ZIP routing");
        }
        try{RomHeader.detect(java.util.Arrays.copyOf(rom,rom.length-1));throw new AssertionError("truncated");}catch(IOException expected){}
        rom[7]=8;try{RomHeader.detect(rom);throw new AssertionError("NES2");}catch(IOException expected){}
        if(d.list().length!=0)throw new AssertionError("temp files");d.delete();
        System.out.println("NES import tests passed");
    }
}
