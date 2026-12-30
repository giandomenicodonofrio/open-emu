package io.openemu.mobile;
public final class LayoutProfileSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        String a=new String(new char[64]).replace('\0','a'),b=new String(new char[64]).replace('\0','b');
        LayoutProfile x=new LayoutProfile("gba",a,true),y=new LayoutProfile("gba",b,true),portrait=new LayoutProfile("gba",a,false);
        check(x.baseLayout.equals("layout_v1_gba_landscape")&&x.baseSnap.equals("layout_snap_gba"),"legacy default keys");
        check(x.baseLayout.equals(y.baseLayout)&&!x.gameLayout.equals(y.gameLayout),"game isolation");
        check(!x.gameLayout.equals(portrait.gameLayout)&&!x.gameSnap.equals(portrait.gameSnap),"orientation isolation");
        check(x.layout("default",null).equals("default")&&x.layout("default","game").equals("game"),"inherit and override");
        check(!x.snap(false,true,false)&&x.snap(false,true,true)&&x.snap(true,null,true),"snap inheritance");
        check(x.writesGame(LayoutProfile.Scope.GAME)&&!x.writesDefault(LayoutProfile.Scope.GAME)&&!x.clearsGame(LayoutProfile.Scope.GAME),"game save");
        check(x.writesDefault(LayoutProfile.Scope.CONSOLE)&&x.clearsGame(LayoutProfile.Scope.CONSOLE),"default save uses default for current game");
        check(!x.writesDefault(LayoutProfile.Scope.INHERIT)&&x.clearsGame(LayoutProfile.Scope.INHERIT),"inherit does not overwrite default");
        check(!x.writesGame(LayoutProfile.Scope.CANCEL)&&!x.writesDefault(LayoutProfile.Scope.CANCEL)&&!x.clearsGame(LayoutProfile.Scope.CANCEL),"cancel");
        LayoutProfile psp=new LayoutProfile("psp",a,true);
        check(psp.baseLayout.equals("layout")&&psp.baseSnap.equals("layout_snap")&&!psp.gameLayout.equals(x.gameLayout),"PSP legacy and namespace");
        LayoutProfile invalid=new LayoutProfile("psp","unknown",true);
        check(!invalid.supportsGame()&&!invalid.writesGame(LayoutProfile.Scope.GAME)&&invalid.writesDefault(LayoutProfile.Scope.GAME),"missing stable identity");
        System.out.println("Per-game profile scope, inheritance, legacy keys and orientation isolation passed");
    }
}
