package io.openemu.mobile;
import java.io.IOException;
final class RomHeader {
    private static void common(byte[] bytes,long length)throws IOException{
        if(bytes.length<0x150||length<32768||length%16384!=0)throw new IOException("Invalid Game Boy ROM size");
        int code=bytes[0x148]&255;
        if(code>8||length!=(32768<<code))throw new IOException("Unsupported ROM size");
        int sum=0;for(int i=0x134;i<=0x14c;i++)sum=(sum-(bytes[i]&255)-1)&255;
        if(sum!=(bytes[0x14d]&255))throw new IOException("Invalid ROM header checksum");
        if((bytes[0x149]&255)>5)throw new IOException("Unsupported RAM size");
    }
    static void validateLegacyDmg(byte[] bytes)throws IOException{validateLegacyDmg(bytes,bytes.length);}
    private static void validateLegacyDmg(byte[] bytes,long length)throws IOException{
        common(bytes,length);
        if((bytes[0x143]&255)==0xc0)throw new IOException("Color-only ROM requires Game Boy Color");
        int cart=bytes[0x147]&255;
        if(cart!=0&&cart!=1&&cart!=2&&cart!=3&&cart!=5&&cart!=6&&cart!=8&&cart!=9&&cart!=0x11&&cart!=0x12&&cart!=0x13&&cart!=0x19&&cart!=0x1a&&cart!=0x1b)throw new IOException("Unsupported DMG cartridge");
    }
    static boolean gbaHeader(byte[] bytes){return gbaHeader(bytes,bytes.length);}
    private static boolean gbaHeader(byte[] bytes,long length){
        if(bytes.length<192||length>32*1024*1024||(bytes[0xb2]&255)!=0x96)return false;
        int check=0;for(int i=0xa0;i<=0xbc;i++)check-=bytes[i]&255;
        return ((check-0x19)&255)==(bytes[0xbd]&255);
    }
    private static boolean snesLength(long n){
        return n>=32768&&n<=8L*1024*1024+512&&(n%32768==0||n%32768==512);
    }
    private static boolean snesHeader(byte[] b,int at,int type){
        if(at<0||at+64>b.length)return false;
        int mode=b[at+21]&255,cart=b[at+22]&255;
        boolean mapping=type==1?(mode==0x20||mode==0x30):type==2?(mode==0x21||mode==0x31):(mode==0x25||mode==0x35);
        int complement=(b[at+28]&255)|((b[at+29]&255)<<8),check=(b[at+30]&255)|((b[at+31]&255)<<8);
        return mapping&&cart<=2&&(b[at+23]&255)<=13&&(b[at+24]&255)<=7&&(b[at+25]&255)<=0x14&&complement+check==0xffff&&(b[at+61]&255)>=0x80;
    }
    private static final int[] SNES_OFFSETS={0x7fc0,0xffc0,0x40ffc0};
    static ConsoleSystem detect(byte[] bytes)throws IOException{
        try{return detectHeader(bytes,bytes.length);}catch(IOException invalid){
            if(snesLength(bytes.length)){
                int skip=bytes.length%32768==512?512:0;
                for(int t=3;t>=1;t--)if(snesHeader(bytes,skip+SNES_OFFSETS[t-1],t))return ConsoleSystem.SNES;
            }
            throw invalid;
        }
    }
    static ConsoleSystem detectFile(java.io.File file)throws IOException{
        byte[] header=new byte[(int)Math.min(512,file.length())];
        try(java.io.DataInputStream in=new java.io.DataInputStream(new java.io.FileInputStream(file))){in.readFully(header);}
        try{return detectHeader(header,file.length());}catch(IOException invalid){
            long length=file.length();
            if(snesLength(length)){
                int skip=length%32768==512?512:0;
                try(java.io.RandomAccessFile in=new java.io.RandomAccessFile(file,"r")){
                    byte[] b=new byte[64];
                    for(int t=3;t>=1;t--){
                        long at=skip+SNES_OFFSETS[t-1];
                        if(at+64>length)continue;
                        in.seek(at);in.readFully(b);
                        if(snesHeader(b,0,t))return ConsoleSystem.SNES;
                    }
                }
            }
            throw invalid;
        }
    }
    private static long le32(byte[] b,int at){
        return (b[at]&255L)|((b[at+1]&255L)<<8)|((b[at+2]&255L)<<16)|((b[at+3]&255L)<<24);
    }
    static int ndsCrc(byte[] b){
        int crc=0xffff;for(int i=0;i<0x15e;i++){crc^=b[i]&255;for(int bit=0;bit<8;bit++)crc=(crc>>>1)^((crc&1)!=0?0xa001:0);}return crc;
    }
    private static boolean armRegion(byte[] b,int at,long length,boolean arm7){
        long off=le32(b,at),entry=le32(b,at+4)&~1L,dest=le32(b,at+8),size=le32(b,at+12);
        if(off<0x200||size<4||size>4*1024*1024||off+size>length||entry<dest||entry>=dest+size)return false;
        return (dest>=0x02000000L&&dest+size<=0x03000000L)||(arm7&&dest>=0x037f8000L&&dest+size<=0x03810000L);
    }
    static boolean ndsHeader(byte[] b,long length){
        if(b.length<0x160||length<1024||length>128L*1024*1024)return false;
        int unit=b[0x12]&255;if(unit!=0&&unit!=2)return false;
        int expected=(b[0x15e]&255)|((b[0x15f]&255)<<8);
        return ndsCrc(b)==expected&&armRegion(b,0x20,length,false)&&armRegion(b,0x30,length,true);
    }
    static boolean nesHeader(byte[] b,long length){
        if(b.length<16||b[0]!='N'||b[1]!='E'||b[2]!='S'||b[3]!=26)return false;
        int mapper=((b[6]&255)>>>4)|(b[7]&0xf0);
        if((b[4]&255)==0||(b[6]&4)!=0||(b[7]&15)!=0||(b[8]&255)>8)return false;
        if(mapper!=0&&mapper!=1&&mapper!=2&&mapper!=3&&mapper!=4&&mapper!=7)return false;
        return length==16L+(b[4]&255)*16384L+(b[5]&255)*8192L;
    }
    static ConsoleSystem detectHeader(byte[] bytes,long length)throws IOException{
        if(bytes.length>=4&&bytes[0]=='N'&&bytes[1]=='E'&&bytes[2]=='S'&&bytes[3]==26){
            if(!nesHeader(bytes,length))throw new IOException("Unsupported NES cartridge or invalid iNES size");
            return ConsoleSystem.NES;
        }
        if(ndsHeader(bytes,length))return ConsoleSystem.NINTENDO_DS;
        if(gbaHeader(bytes,length))return ConsoleSystem.GAME_BOY_ADVANCE;
        common(bytes,length);
        int color=bytes[0x143]&255;
        if(color==0x80||color==0xc0){
            int cart=bytes[0x147]&255;
            if(cart==0||cart==1||cart==2||cart==3||cart==5||cart==6||cart==8||cart==9||
               (cart>=0x0f&&cart<=0x13)||(cart>=0x19&&cart<=0x1e))return ConsoleSystem.GAME_BOY_COLOR;
            throw new IOException("Unsupported CGB cartridge");
        }
        validateLegacyDmg(bytes,length);return ConsoleSystem.GAME_BOY;
    }
}
