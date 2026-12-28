package io.openemu.mobile;
import java.io.*;
import java.util.zip.*;
public final class ImportSmoke {
    static byte[] rom(int sizeCode,int color,int cart){
        byte[] r=new byte[32768<<sizeCode];r[0x143]=(byte)color;r[0x147]=(byte)cart;r[0x148]=(byte)sizeCode;r[0x149]=2;
        for(int i=0x134;i<=0x14c;i++)r[0x14d]-=(r[i]&255)+1;return r;
    }
    static byte[] zip(byte[] data,String... names)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){
            for(String name:names){z.putNextEntry(new ZipEntry(name));z.write(data);z.closeEntry();}
        }return bytes.toByteArray();
    }
    static RomImport.Result read(byte[] b,String name)throws Exception{return RomImport.read(new ByteArrayInputStream(b),name);}
    static void reject(byte[] b,String name)throws Exception{
        try{read(b,name);throw new AssertionError("accepted invalid import");}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        byte[] gtaShape=rom(7,0x80,0x1b);
        RomImport.Result r=read(zip(gtaShape,"folder/Game.gbc"),"game.zip");
        if(r.system!=ConsoleSystem.GAME_BOY_COLOR||r.bytes.length!=4194304||!r.name.equals("Game.gbc")||!java.util.Arrays.equals(r.bytes,gtaShape))throw new AssertionError("4 MiB CGB import");
        if(read(gtaShape,"game.gbc").system!=r.system)throw new AssertionError("raw routing");
        if(read(zip(rom(0,0,3),"game.gb"),"unknown").system!=ConsoleSystem.GAME_BOY)throw new AssertionError("ZIP signature");
        reject(zip(gtaShape,"a.gbc","b.gbc"),"multi.zip");
        reject(zip(gtaShape,"readme.txt"),"empty.zip");
        reject(zip(new byte[9*1024*1024],"big.gbc"),"big.zip");
        reject(zip(new byte[49*1024*1024],"huge.txt"),"bomb.zip");
        byte[] gba=new byte[32*1024*1024];gba[0xb2]=(byte)0x96;gba[0xbd]=(byte)(-0x19-0x96);
        if(read(gba,"game.gba").system!=ConsoleSystem.GAME_BOY_ADVANCE)throw new AssertionError("GBA routing");
        if(read(zip(gba,"game.gba"),"game.zip").system!=ConsoleSystem.GAME_BOY_ADVANCE)throw new AssertionError("GBA ZIP routing");
        reject(new byte[32],"bad.zip");
        System.out.println("Raw and ZIP ROM import tests passed");
    }
}
