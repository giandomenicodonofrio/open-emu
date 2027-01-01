package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
public final class Ps2DiscSmoke {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("ps2-disc").toFile();
        Ps2DiscStore store=new Ps2DiscStore(root);
        byte[] iso=new byte[17*2048];
        System.arraycopy(new byte[]{1,67,68,48,48,49,1},0,iso,16*2048,7);
        File f=store.importDisc(new ByteArrayInputStream(iso),"Demo.ISO",iso.length);
        check(store.resolve(f.getName()).equals(f)&&store.title(f).equals("Demo.ISO"));
        check(Ps2DiscStore.countExisting(f.getParentFile())==1);
        check(Ps2DiscStore.countExisting(new File(root,"missing"))==0);
        check(store.importDisc(new ByteArrayInputStream(iso),"Demo.ISO",-1).equals(f)&&store.list().size()==1);
        try{store.importDisc(new ByteArrayInputStream(new byte[64]),"bad.iso",64);throw new AssertionError();}catch(IOException expected){}
        try{store.resolve("../outside.iso");throw new AssertionError();}catch(IOException expected){}
        try{store.importDisc(new ByteArrayInputStream(iso),"Demo.zip",iso.length);throw new AssertionError();}catch(IOException expected){}
        try{store.importDisc(new ByteArrayInputStream(iso),"Demo.iso",iso.length+1);throw new AssertionError();}catch(IOException expected){}
        check(store.list().size()==1);
        System.out.println("PS2 disc staging fixture passed");
    }
}
