package io.openemu.mobile;
public class RomSmoke {
    static byte[] rom(int flag,int cart){
        byte[] r=new byte[32768];r[0x143]=(byte)flag;r[0x147]=(byte)cart;
        for(int i=0x134;i<=0x14c;i++)r[0x14d]-=(r[i]&255)+1;return r;
    }
    public static void main(String[] args)throws Exception{
        if(RomHeader.detect(rom(0,3))!=ConsoleSystem.GAME_BOY)throw new AssertionError();
        if(RomHeader.detect(rom(0x80,0x10))!=ConsoleSystem.GAME_BOY_COLOR)throw new AssertionError();
        if(RomHeader.detect(rom(0xc0,0x10))!=ConsoleSystem.GAME_BOY_COLOR)throw new AssertionError();
        RomHeader.validateLegacyDmg(rom(0x80,3));
        try{RomHeader.detect(rom(0xc0,0xff));throw new AssertionError();}catch(java.io.IOException expected){}
        System.out.println("ROM routing tests passed");
    }
}
