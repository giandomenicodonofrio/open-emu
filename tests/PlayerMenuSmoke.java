package io.openemu.mobile;
import java.util.EnumSet;
import java.util.List;
public final class PlayerMenuSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static EnumSet<PlayerMenuModel.Action> actions(PlayerMenuModel.State s){
        EnumSet<PlayerMenuModel.Action> out=EnumSet.noneOf(PlayerMenuModel.Action.class);
        List<PlayerMenuModel.Entry> entries=PlayerMenuModel.entries(s);
        for(PlayerMenuModel.Entry e:entries)check(out.add(e.action),"duplicate action");
        check(entries.get(entries.size()-1).action==PlayerMenuModel.Action.EXIT,"exit last");
        return out;
    }
    static PlayerMenuModel.State state(boolean psp,boolean ready,boolean paused,int mode){
        return new PlayerMenuModel.State(psp,ready,paused,false,false,false,true,false,1,mode,true);
    }
    public static void main(String[] args){
        EnumSet<PlayerMenuModel.Action> retro=actions(state(false,true,false,0)),psp=actions(state(true,true,false,2));
        for(PlayerMenuModel.Action a:new PlayerMenuModel.Action[]{PlayerMenuModel.Action.RESUME,PlayerMenuModel.Action.PAUSE,PlayerMenuModel.Action.EDIT,PlayerMenuModel.Action.TOUCH,PlayerMenuModel.Action.SETTINGS,PlayerMenuModel.Action.AUDIO,PlayerMenuModel.Action.STATS,PlayerMenuModel.Action.REPORT,PlayerMenuModel.Action.EXIT})
            check(retro.contains(a)&&psp.contains(a),"shared "+a);
        check(retro.contains(PlayerMenuModel.Action.SAVES)&&!psp.contains(PlayerMenuModel.Action.SAVES),"no unsupported PSP save states");
        check(retro.contains(PlayerMenuModel.Action.SPEED)&&!psp.contains(PlayerMenuModel.Action.SPEED),"no PSP speed switch");
        check(!psp.contains(PlayerMenuModel.Action.LAYOUT)&&!retro.contains(PlayerMenuModel.Action.LAYOUT),"no overlay mode");
        check(PlayerMenuModel.quick(PlayerMenuModel.Action.LAYOUT)&&!PlayerMenuModel.quick(PlayerMenuModel.Action.REPORT),"quick menu avoids diagnostics");
        check(psp.contains(PlayerMenuModel.Action.VIDEO)&&!actions(state(true,true,false,3)).contains(PlayerMenuModel.Action.VIDEO),"GLES-only toggle");
        check(actions(state(true,false,false,2)).equals(EnumSet.of(PlayerMenuModel.Action.EXIT)),"loading menu");
        check(!actions(state(false,true,true,0)).contains(PlayerMenuModel.Action.PAUSE),"already paused");
        check(PlayerMenuModel.restorePaused(true,PlayerMenuModel.Action.CANCEL)&&!PlayerMenuModel.restorePaused(false,PlayerMenuModel.Action.CANCEL),"cancel restores prior pause");
        check(!PlayerMenuModel.restorePaused(true,PlayerMenuModel.Action.RESUME),"explicit resume");
        check(PlayerMenuModel.restorePaused(false,PlayerMenuModel.Action.PAUSE)&&PlayerMenuModel.restorePaused(false,PlayerMenuModel.Action.SAVES),"explicit pause");
        check(PlayerMenuModel.restorePaused(true,PlayerMenuModel.Action.EDIT)&&!PlayerMenuModel.restorePaused(false,PlayerMenuModel.Action.EDIT),"editor prior state");
        for(int i=0;i<32;i++)check(PlayerMenuModel.canRun((i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0,(i&16)!=0)==(i==7),"lifecycle flags "+i);
        check(PlayerMenuModel.group(PlayerMenuModel.Action.RESUME)==PlayerMenuModel.Group.SESSION,"resume group");
        check(PlayerMenuModel.group(PlayerMenuModel.Action.EDIT)==PlayerMenuModel.Group.CONTROLS,"edit group");
        check(PlayerMenuModel.group(PlayerMenuModel.Action.VIDEO)==PlayerMenuModel.Group.AUDIO_VIDEO,"video group");
        check(PlayerMenuModel.group(PlayerMenuModel.Action.REPORT)==PlayerMenuModel.Group.DIAGNOSTICS,"report group");
        check(PlayerMenuModel.group(PlayerMenuModel.Action.EXIT)==PlayerMenuModel.Group.LIBRARY,"exit group");
        for(PlayerMenuModel.Action a:PlayerMenuModel.Action.values())check(PlayerMenuModel.group(a)!=null,"group for "+a);
        for(boolean portable:new boolean[]{false,true})for(boolean ready:new boolean[]{false,true})for(boolean supports:new boolean[]{false,true})for(boolean exists:new boolean[]{false,true}){
            EnumSet<PlayerMenuModel.Action> quick=actions(new PlayerMenuModel.State(portable,ready,false,false,false,false,true,true,1,2,true,true,supports,exists));
            check(quick.contains(PlayerMenuModel.Action.QUICK_SAVE)==(!portable&&ready&&supports),"quick save gate");
            check(quick.contains(PlayerMenuModel.Action.QUICK_LOAD)==(!portable&&ready&&supports&&exists),"quick load gate");
        }
        check(PlayerMenuModel.quick(PlayerMenuModel.Action.QUICK_SAVE)&&PlayerMenuModel.quick(PlayerMenuModel.Action.QUICK_LOAD),"quick tab");
        check(PlayerMenuModel.restorePaused(false,PlayerMenuModel.Action.QUICK_SAVE)&&PlayerMenuModel.restorePaused(false,PlayerMenuModel.Action.QUICK_LOAD),"state operation begins paused");
        System.out.println("Universal player menu capabilities, groups and lifecycle policy passed");
    }
}
