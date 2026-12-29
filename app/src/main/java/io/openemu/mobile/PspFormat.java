package io.openemu.mobile;
import java.io.*;
import java.util.Locale;

final class PspFormat {
    private PspFormat(){}
    static String extension(String name){
        int dot=name.lastIndexOf('.');
        return dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);
    }
    static boolean supported(String name){String e=extension(name);return e.equals("iso")||e.equals("cso")||e.equals("pbp");}
    static void validate(String name,InputStream input)throws IOException{
        if(input==null)throw new IOException("Cannot open PSP file");
        String ext=extension(name);
        int size=ext.equals("iso")?32775:ext.equals("cso")?24:ext.equals("pbp")?40:0;
        if(size==0)throw new IOException("Choose a PSP ISO, CSO or PBP file");
        byte[] b=new byte[size];new DataInputStream(input).readFully(b);
        boolean valid=ext.equals("iso")?b[32768]==1&&b[32769]=='C'&&b[32770]=='D'&&b[32771]=='0'&&b[32772]=='0'&&b[32773]=='1'&&b[32774]==1:
            ext.equals("cso")?b[0]=='C'&&b[1]=='I'&&b[2]=='S'&&b[3]=='O':
            b[0]==0&&b[1]=='P'&&b[2]=='B'&&b[3]=='P';
        if(!valid)throw new IOException("Invalid "+ext.toUpperCase(Locale.ROOT)+" header");
    }
}
