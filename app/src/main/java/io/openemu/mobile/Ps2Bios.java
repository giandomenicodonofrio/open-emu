package io.openemu.mobile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Locale;

/** Structural screening of retail PS2 ROM0 dumps; not proof of authenticity.
 * ROMDIR entries are 16 bytes, with little-endian lengths and aligned data. */
final class Ps2Bios {
    static final int MIN = 4 * 1024 * 1024, MAX = 8 * 1024 * 1024;
    final String hash, version, region, date;
    final int bytes;
    private Ps2Bios(String h, String v, String r, String d, int n) {
        hash=h; version=v; region=r; date=d; bytes=n;
    }
    static Ps2Bios inspect(File file) throws IOException {
        if (file.length() < MIN || file.length() > MAX) throw invalid("Expected a 4–8 MiB PS2 ROM0 dump");
        try (InputStream in = new FileInputStream(file)) { return inspect(read(in)); }
    }
    static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(MIN);
        byte[] buffer = new byte[65536];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (n == 0) continue;
            if (out.size() > MAX - n) throw invalid("BIOS exceeds 8 MiB");
            out.write(buffer,0,n);
        }
        if (out.size() < MIN) throw invalid("BIOS smaller than 4 MiB");
        return out.toByteArray();
    }
    static Ps2Bios inspect(byte[] data) throws IOException {
        if (data.length < MIN || data.length > MAX) throw invalid("Expected a 4–8 MiB PS2 ROM0 dump");
        // RESET is the first ROMDIR entry. Scan only 16-byte boundaries.
        for (int p=0; p<=data.length-16; p+=16) {
            if (data[p]!='R'||data[p+1]!='E'||data[p+2]!='S'||data[p+3]!='E'||data[p+4]!='T'||data[p+5]!=0) continue;
            Ps2Bios result = parse(data,p);
            if (result != null) return result;
        }
        throw invalid("No valid retail PS2 ROMDIR/ROMVER found");
    }
    private static Ps2Bios parse(byte[] d,int start) throws IOException {
        long offset=0;
        String romver=null, stamp="";
        boolean romdir=false, end=false;
        for (int i=0; i<4096 && start+(long)i*16+16<=d.length;i++) {
            int p=start+i*16;
            if (d[p]==0) { end=true; break; }
            String name=name(d,p);
            if (name.isEmpty()) return null;
            long length=(d[p+12]&255L)|((d[p+13]&255L)<<8)|((d[p+14]&255L)<<16)|((d[p+15]&255L)<<24);
            if (offset+length>d.length) return null;
            if (name.equals("RESET") && (i!=0 || ((length+15)&~15L)!=start)) return null;
            if (name.equals("ROMDIR")) romdir=offset==start;
            if (name.equals("ROMVER") && length>=14)
                romver=new String(d,(int)offset,14,StandardCharsets.US_ASCII);
            if (name.equals("EXTINFO") && length>=31)
                stamp=new String(d,(int)offset+16,15,StandardCharsets.US_ASCII);
            offset+=(length+15)&~15L;
        }
        if (!romdir || !end || romver==null || stamp.equals("20111012-094243")
                || !romver.matches("[0-9]{4}[JAEHCP]C[0-9]{8}")) return null;
        String date=romver.substring(6,10)+"-"+romver.substring(10,12)+"-"+romver.substring(12,14);
        // Calendar check without java.time (the base app supports API 23).
        java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        f.setLenient(false);
        try { f.parse(date); } catch(java.text.ParseException e) { return null; }
        String region;
        switch(romver.charAt(4)) {
            case 'J': region="Japan"; break;
            case 'A': region="USA"; break;
            case 'E': region="Europe"; break;
            case 'H': region="Asia"; break;
            case 'C': region="China"; break;
            default: region="Region free";
        }
        return new Ps2Bios(hash(d),romver.substring(0,2)+"."+romver.substring(2,4),region,date,d.length);
    }
    private static String name(byte[] d,int p) {
        int n=0;
        while(n<10 && d[p+n]!=0) {
            int c=d[p+n]&255;
            if(c<32 || c>126) return "";
            n++;
        }
        return n==10 ? "" : new String(d,p,n,StandardCharsets.US_ASCII);
    }
    static String hash(byte[] d) {
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(d);
            StringBuilder s=new StringBuilder(64);
            for(byte b:digest) s.append(String.format(Locale.ROOT,"%02x",b&255));
            return s.toString();
        } catch(NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static IOException invalid(String msg) { return new IOException(msg); }
    String label() { return region+" · v"+version+" · "+date+" · "+hash.substring(0,12); }
}
