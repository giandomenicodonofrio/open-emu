package io.openemu.mobile;
/** Details capability policy: never present an unsupported save-state or statistic. */
final class GameDetailsPolicy {
    private GameDetailsPolicy(){}
    static boolean hasStates(boolean psp,ConsoleSystem system){return !psp&&system!=null&&system!=ConsoleSystem.NINTENDO_DS;}
    static boolean hasTrackedActivity(boolean psp){return !psp;}
    static String playLabel(boolean psp,boolean live,boolean embedded,boolean granted){
        if(psp&&!embedded)return "Native PSP build required";
        if(psp&&!granted)return "File access required";
        return !psp&&live?"Resume game":"Play game";
    }
    static boolean canPlay(boolean psp,boolean embedded,boolean granted){return !psp||embedded&&granted;}
    static String requestedRenderer(int mode,int scale){
        if(mode==3)return "Vulkan · experimental · 1×";
        if(mode==2)return "OpenGL · "+Math.max(1,Math.min(4,scale))+"×";
        if(mode==1)return "Software · JIT · 1×";
        return "Software · interpreter · 1×";
    }
}
