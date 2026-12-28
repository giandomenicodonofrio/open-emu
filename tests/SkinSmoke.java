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
        for(float[] dimensions:new float[][]{{320,440},{360,640},{412,800},{480,700},{600,700},{320,320}}){
            for(ConsoleSystem system:new ConsoleSystem[]{ConsoleSystem.GAME_BOY,ConsoleSystem.GAME_BOY_COLOR}){
            ConsoleSkin p=ConsoleSkin.mobileHandheld(system,dimensions[0],dimensions[1]);
            if(Math.abs(p.screen[3]/p.screen[2]-.9f)>.001f||p.screen[2]<280)throw new AssertionError("mobile LCD");
            if(p.dpad[1]<p.screen[1]+p.screen[3]||p.dpad[1]+p.dpad[3]>p.h-49)throw new AssertionError("mobile dpad");
            for(ConsoleSkin.Control k:p.controls){
                if(k.x<0||k.y<0||k.x+k.w>p.w||k.y+k.h>p.h||p.input(k.x+k.w/2,k.y+k.h/2)!=k.bit)throw new AssertionError("mobile "+k.label);
            }
        }
        }
        for(float[] dimensions:new float[][]{{320,440},{360,640},{412,800},{480,700},{600,700}}){
            ConsoleSkin p=ConsoleSkin.mobileDs(dimensions[0],dimensions[1]);
            for(float[] lcd:new float[][]{p.screen,p.second}){
                if(lcd[0]<0||lcd[1]<0||lcd[0]+lcd[2]>p.w||lcd[1]+lcd[3]>p.h||Math.abs(lcd[3]/lcd[2]-.75f)>.001f)throw new AssertionError("DS LCD");
            }
            if(p.screen[1]+p.screen[3]>=p.second[1]||p.second[1]+p.second[3]>=p.dpad[1])throw new AssertionError("DS overlap");
            for(ConsoleSkin.Control k:p.controls){
                if(k.x<0||k.y<0||k.x+k.w>p.w||k.y+k.h>p.h||p.input(k.x+k.w/2,k.y+k.h/2)!=k.bit)throw new AssertionError("DS "+k.label);
            }
        }
        System.out.println("Skin geometry and control mapping passed");
    }
}
