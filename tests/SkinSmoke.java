package io.openemu.mobile;
public final class SkinSmoke {
    public static void main(String[] args){
        for(ConsoleSystem s:ConsoleSystem.values()){
            ConsoleSkin p=ConsoleSkin.of(s);
            if(p.screen[0]<0||p.screen[1]<0||p.screen[0]+p.screen[2]>p.w||p.screen[1]+p.screen[3]>p.h)throw new AssertionError(s);
            for(ConsoleSkin.Control k:p.controls){
                if(k.x<0||k.y<0||k.x+k.w>p.w||k.y+k.h>p.h||p.input(k.x+k.w/2,k.y+k.h/2)!=k.bit)throw new AssertionError(s+" "+k.label);
            }
            float[] d=p.dpad;
            if(p.input(d[0]+d[2]*.5f,d[1]+d[3]*.1f)!=64||
               p.input(d[0]+d[2]*.1f,d[1]+d[3]*.1f)!=(64|32)||
               p.input(d[0]+d[2]*.5f,d[1]+d[3]*.5f)!=0)throw new AssertionError(s+" dpad");
        }
        System.out.println("Skin geometry and control mapping passed");
    }
}
