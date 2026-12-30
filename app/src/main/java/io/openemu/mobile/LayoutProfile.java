package io.openemu.mobile;

/** Namespaced layout keys and scope policy, independent of Android storage. */
final class LayoutProfile {
    enum Scope { CANCEL, GAME, CONSOLE, INHERIT }
    final String baseLayout,baseSnap,gameLayout,gameSnap;
    LayoutProfile(String system,String id,boolean landscape){
        if(!system.matches("gb|gbc|gba|nds|nes|snes|psp"))throw new IllegalArgumentException("Invalid console");
        boolean psp=system.equals("psp");
        String orientation=landscape?"landscape":"portrait";
        baseLayout=psp?"layout":"layout_v1_"+system+"_"+orientation;
        baseSnap=psp?"layout_snap":"layout_snap_"+system;
        boolean valid=id!=null&&id.matches("[0-9a-f]{64}");
        gameLayout=valid?"layout_game_v1_"+system+"_"+id+"_"+orientation:null;
        gameSnap=valid?"layout_game_snap_v1_"+system+"_"+id+"_"+orientation:null;
    }
    boolean supportsGame(){return gameLayout!=null;}
    String layout(String inherited,String local){return supportsGame()&&local!=null&&!local.isEmpty()?local:inherited;}
    boolean snap(boolean inherited,Boolean local,boolean hasLayout){return supportsGame()&&hasLayout&&local!=null?local:inherited;}
    boolean writesGame(Scope scope){return supportsGame()&&scope==Scope.GAME;}
    boolean writesDefault(Scope scope){return scope==Scope.CONSOLE||(!supportsGame()&&scope==Scope.GAME);}
    boolean clearsGame(Scope scope){return supportsGame()&&(scope==Scope.CONSOLE||scope==Scope.INHERIT);}
}
