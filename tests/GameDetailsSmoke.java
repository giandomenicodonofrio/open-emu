package io.openemu.mobile;
public final class GameDetailsSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        for(ConsoleSystem s:ConsoleSystem.values())check(GameDetailsPolicy.hasStates(false,s)==(s!=ConsoleSystem.NINTENDO_DS),"states "+s);
        check(!GameDetailsPolicy.hasStates(true,null)&&!GameDetailsPolicy.hasTrackedActivity(true),"PSP unavailable");
        check(GameDetailsPolicy.playLabel(false,true,false,false).equals("Resume game"),"live retro");
        check(GameDetailsPolicy.playLabel(true,true,true,true).equals("Play game"),"no false PSP resume");
        check(!GameDetailsPolicy.canPlay(true,false,true)&&!GameDetailsPolicy.canPlay(true,true,false)&&GameDetailsPolicy.canPlay(true,true,true),"PSP capability");
        check(GameDetailsPolicy.requestedRenderer(3,4).contains("1×")&&GameDetailsPolicy.requestedRenderer(2,4).contains("4×"),"requested scale");
        check(GameDetailsPolicy.requestedRenderer(2,99).contains("4×"),"bounded scale");
        System.out.println("Game details capability, resume, renderer and state policy passed");
    }
}
