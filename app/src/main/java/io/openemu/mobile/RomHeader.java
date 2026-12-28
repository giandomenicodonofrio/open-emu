package io.openemu.mobile;
import java.io.IOException;
final class RomHeader {
    private static void common(byte[] bytes)throws IOException{
        if(bytes.length<32768||bytes.length%16384!=0)throw new IOException("Invalid Game Boy ROM size");
        int code=bytes[0x148]&255;
        if(code>8||bytes.length!=(32768<<code))throw new IOException("Unsupported ROM size");
        int sum=0;for(int i=0x134;i<=0x14c;i++)sum=(sum-(bytes[i]&255)-1)&255;
        if(sum!=(bytes[0x14d]&255))throw new IOException("Invalid ROM header checksum");
        if((bytes[0x149]&255)>5)throw new IOException("Unsupported RAM size");
    }
    static void validateLegacyDmg(byte[] bytes)throws IOException{
        common(bytes);
        if((bytes[0x143]&255)==0xc0)throw new IOException("Color-only ROM requires Game Boy Color");
        int cart=bytes[0x147]&255;
        if(cart!=0&&cart!=1&&cart!=2&&cart!=3&&cart!=5&&cart!=6&&cart!=8&&cart!=9&&cart!=0x11&&cart!=0x12&&cart!=0x13&&cart!=0x19&&cart!=0x1a&&cart!=0x1b)throw new IOException("Unsupported DMG cartridge");
    }
    static ConsoleSystem detect(byte[] bytes)throws IOException{
        common(bytes);
        int color=bytes[0x143]&255;
        if(color==0x80||color==0xc0){
            int cart=bytes[0x147]&255;
            if(cart==0||cart==1||cart==2||cart==3||cart==5||cart==6||cart==8||cart==9||
               (cart>=0x0f&&cart<=0x13)||(cart>=0x19&&cart<=0x1e))return ConsoleSystem.GAME_BOY_COLOR;
            throw new IOException("Unsupported CGB cartridge");
        }
        validateLegacyDmg(bytes);return ConsoleSystem.GAME_BOY;
    }
}
