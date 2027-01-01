package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
public final class Ps2MemoryCardSmoke{
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("ps2-card").toFile();
        Ps2MemoryCards cards=new Ps2MemoryCards(root);
        check(!cards.slot(1).exists());
        byte[] raw=new byte[(int)Ps2MemoryCards.RAW_8_MIB];
        raw[0]=42;cards.importCard(1,new ByteArrayInputStream(raw));
        try{cards.importCard(1,new ByteArrayInputStream(new byte[64]));throw new AssertionError();}catch(IOException expected){}
        try(InputStream in=new FileInputStream(cards.slot(1))){check(in.read()==42);}
        raw[0]=7;cards.importCard(1,new ByteArrayInputStream(raw));
        ByteArrayOutputStream out=new ByteArrayOutputStream();cards.exportCard(1,out);
        check(out.size()==raw.length&&out.toByteArray()[0]==7);
        File[] backups=cards.slot(1).getParentFile().listFiles((dir,name)->name.endsWith(".backup"));
        check(backups!=null&&backups.length==1);
        try(InputStream in=new FileInputStream(backups[0])){check(in.read()==42);}
        check(!cards.slot(2).exists());
        System.out.println("PS2 memory card preservation fixture passed");
    }
}
