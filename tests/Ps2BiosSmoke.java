package io.openemu.mobile;

import java.io.*;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.*;

public final class Ps2BiosSmoke {
    static void check(boolean b) { if(!b) throw new AssertionError(); }
    static void entry(byte[] d,int p,String name,int length) {
        byte[] n=name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(n,0,d,p,n.length);
        for(int i=0;i<4;i++) d[p+12+i]=(byte)(length>>(8*i));
    }
    static byte[] fixture(String version) {
        byte[] d=new byte[Ps2Bios.MIN];
        entry(d,256,"RESET",256);
        entry(d,272,"ROMDIR",64);
        entry(d,288,"ROMVER",14);
        System.arraycopy(version.getBytes(java.nio.charset.StandardCharsets.US_ASCII),0,d,320,14);
        return d;
    }
    static void invalid(byte[] d) throws Exception {
        try { Ps2Bios.inspect(d); throw new AssertionError("Invalid ROM accepted"); }
        catch(IOException expected) {}
    }
    static byte[] archive(String... names) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(out)) {
            for(String n:names) { zip.putNextEntry(new ZipEntry(n)); zip.write(1); zip.closeEntry(); }
        }
        return out.toByteArray();
    }
    public static void main(String[] args) throws Exception {
        byte[] eu=fixture("0200EC20040614"), us=fixture("0160AC20020319");
        Ps2Bios b=Ps2Bios.inspect(eu);
        check(b.region.equals("Europe")&&b.version.equals("02.00")&&b.date.equals("2004-06-14"));
        invalid(new byte[512*1024]); invalid(new byte[Ps2Bios.MIN]);
        invalid(fixture("0200EC20040230")); invalid(fixture("0200TZ20040614"));
        byte[] bad=eu.clone(); Arrays.fill(bad,300,304,(byte)255); invalid(bad);
        File base=Files.createTempDirectory("ps2-smoke").toFile();
        Ps2BiosStore store=new Ps2BiosStore(base);
        check(store.prepareActive()==null);
        check(store.importBios(new ByteArrayInputStream(eu)).hash.equals(b.hash));
        store.importBios(new ByteArrayInputStream(eu));
        Ps2Bios other=store.importBios(new ByteArrayInputStream(us));
        check(store.list().size()==2);
        store.select(other.hash); check(store.prepareActive().hash.equals(other.hash));
        File system=new File(base,"system");
        File active=new File(system,"pcsx2/bios/active.bin");
        check(Ps2Bios.inspect(active).hash.equals(other.hash));
        store.select("auto"); check(store.prepareActive().hash.equals(store.list().get(0).hash));
        check(Ps2Resources.install(new ByteArrayInputStream(archive("fonts/Roboto-Regular.ttf","GameIndex.yaml")),system)==2);
        try { Ps2Resources.install(new ByteArrayInputStream(archive("../escape")),system); throw new AssertionError(); }
        catch(IOException expected) {}
        check(active.isFile()&&new File(system,"pcsx2/resources/GameIndex.yaml").isFile());
        check(!new File(system,"pcsx2/escape").exists());
        store.select(other.hash); store.remove(other.hash);
        check(store.selected().equals("auto")&&store.list().size()==1&&!active.exists());
        check(store.prepareActive().hash.equals(b.hash));
        System.out.println("PS2 BIOS/resources fixture passed");
    }
}
