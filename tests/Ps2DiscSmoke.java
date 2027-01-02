package io.openemu.mobile;
import java.io.*;
import java.nio.file.Files;
public final class Ps2DiscSmoke {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("ps2-disc").toFile();
        Ps2DiscStore store=new Ps2DiscStore(root);
        byte[] iso=IsoDiscIdentitySmoke.fixture("PS2");
        try{byte[] psp=IsoDiscIdentitySmoke.fixture("PSP");store.importDisc(new ByteArrayInputStream(psp),"Wrong.iso",psp.length);throw new AssertionError();}catch(IOException expected){}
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
        byte[] other=iso.clone();other[0]=42;
        File download=new File(root,"incoming.iso");
        try(FileOutputStream out=new FileOutputStream(download)){out.write(other);}
        File verified=new File(root,AuthorizedRomDownload.hash(download)+".iso");
        check(download.renameTo(verified));
        File adopted=store.adoptVerified(verified,"Downloaded demo");
        check(!verified.exists()&&store.title(adopted).equals("Downloaded demo")&&store.list().size()==2);
        File bad=new File(root,adopted.getName());
        try(FileOutputStream out=new FileOutputStream(bad)){out.write(iso);}
        try{store.adoptVerified(bad,"Bad");throw new AssertionError();}catch(IOException expected){}
        check(bad.exists()&&store.list().size()==2);
        System.out.println("PS2 disc staging fixture passed");
    }
}
