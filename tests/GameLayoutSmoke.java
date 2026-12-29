package io.openemu.mobile;
public final class GameLayoutSmoke {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void verify(GameLayout l,float w,float h){
        for(GameLayout.Element e:l.elements){
            GameLayout.Box b=l.box(e,w,h);
            check(b.left>=-.01f&&b.top>=-.01f&&b.left+b.w<=w+.01f&&b.top+b.h<=h+.01f,"bounds "+l.system+" "+e.label);
            check(Math.abs(b.w/b.h-e.ratio)<.001f,"aspect");
            if(!e.display()&&e.id!=GameLayout.DPAD)check(l.input(b.cx(),b.cy(),w,h)==e.id,"button "+l.system+" "+e.label);
        }
    }
    public static void main(String[] args){
        PlayerProfile p=PlayerProfile.defaults();
        for(ConsoleSystem system:ConsoleSystem.values())
        for(float[] dimensions:new float[][]{{320,480},{360,800},{420,900},{600,700},{800,360},{920,280}}){
            float w=dimensions[0],h=dimensions[1];boolean land=w>h;
            GameLayout l=GameLayout.decode(system,land,p,null,w,h);
            check(l.elements.size()==(system==ConsoleSystem.NINTENDO_DS?11:system==ConsoleSystem.SNES?10:system==ConsoleSystem.GAME_BOY_ADVANCE?8:6),"elements "+system);
            verify(l,w,h);
            if(system==ConsoleSystem.NINTENDO_DS){
                GameLayout.Box top=l.box(l.find(GameLayout.DISPLAY),w,h),bottom=l.box(l.find(GameLayout.TOUCH_DISPLAY),w,h);
                check(land?top.left+top.w<=bottom.left+.01f:top.top+top.h<=bottom.top+.01f,"DS screens do not overlap by default");
                check(l.controlAt(bottom.cx(),bottom.cy(),w,h)==null,"DS default touch center available");
            }
            GameLayout.Element display=l.find(GameLayout.DISPLAY),pad=l.find(GameLayout.DPAD);
            l.resize(display,.7f,w,h);l.move(display,w*.7f,h*.65f,w,h);
            l.resize(pad,1.2f,w,h);l.move(pad,w*.2f,h*.3f,w,h);
            String encoded=l.encode();GameLayout loaded=GameLayout.decode(system,land,p,encoded,w,h);
            check(Math.abs(loaded.find(GameLayout.DISPLAY).size-display.size)<.00001,"persist size");
            check(Math.abs(loaded.find(GameLayout.DPAD).x-pad.x)<.00001,"persist position");
            for(GameLayout.Element e:loaded.elements){
                GameLayout.Box b=loaded.box(e,w,h);
                check(b.left>=-.01f&&b.top>=-.01f&&b.left+b.w<=w+.01f&&b.top+b.h<=h+.01f,"edited bounds");
            }
            if(system==ConsoleSystem.NINTENDO_DS){
                GameLayout.Element bottom=loaded.find(GameLayout.TOUCH_DISPLAY);
                float before=loaded.find(GameLayout.DISPLAY).size;loaded.resize(bottom,.8f,w,h);
                check(before==loaded.find(GameLayout.DISPLAY).size,"independent display");
            }
            GameLayout invalid=GameLayout.decode(system,land,p,encoded.replaceFirst(",[0-9.]+,",",NaN,"),w,h);
            verify(invalid,w,h);
        }
        System.out.println("Full-screen layout geometry, serialization and input passed");
    }
}
