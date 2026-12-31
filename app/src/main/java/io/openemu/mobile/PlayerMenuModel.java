package io.openemu.mobile;

import java.util.ArrayList;
import java.util.List;

/** Shared menu policy. No Android dependency, no core-specific magic indices. */
final class PlayerMenuModel {
    enum Action { RESUME, PAUSE, SAVES, QUICK_SAVE, QUICK_LOAD, SPEED, EDIT, TOUCH, LAYOUT, SETTINGS, CONTROLLER, AUDIO, STATS, REPORT, VIDEO, FULLSCREEN, ORIENTATION, HELP, EXIT, CANCEL }
    static final class Entry {
        final Action action;final String label;
        Entry(Action action,String label){this.action=action;this.label=label;}
    }
    static final class State {
        final boolean psp,ready,paused,hidden,muted,stats,immersive,landscape;
        final int speed,mode;final boolean direct,separated,states,quickSaved;
        State(boolean psp,boolean ready,boolean paused,boolean hidden,boolean muted,boolean stats,boolean immersive,boolean landscape,int speed,int mode,boolean direct){
            this(psp,ready,paused,hidden,muted,stats,immersive,landscape,speed,mode,direct,true);
        }
        State(boolean psp,boolean ready,boolean paused,boolean hidden,boolean muted,boolean stats,boolean immersive,boolean landscape,int speed,int mode,boolean direct,boolean separated){
            this(psp,ready,paused,hidden,muted,stats,immersive,landscape,speed,mode,direct,separated,false,false);
        }
        State(boolean psp,boolean ready,boolean paused,boolean hidden,boolean muted,boolean stats,boolean immersive,boolean landscape,int speed,int mode,boolean direct,boolean separated,boolean states,boolean quickSaved){
            this.states=states&&!psp;this.quickSaved=quickSaved&&this.states;
            this.psp=psp;this.ready=ready;this.paused=paused;this.hidden=hidden;this.muted=muted;this.stats=stats;
            this.immersive=immersive;this.landscape=landscape;this.speed=speed;this.mode=mode;this.direct=direct;this.separated=separated;
        }
    }
    private static void add(List<Entry> entries,Action action,String label){entries.add(new Entry(action,label));}
    static List<Entry> entries(State s){
        List<Entry> entries=new ArrayList<>();
        if(s.ready){
            // Resume always available, even if the menu itself paused the game.
            add(entries,Action.RESUME,"Resume game");
            if(!s.paused)add(entries,Action.PAUSE,"Keep game paused");
            if(s.states){add(entries,Action.QUICK_SAVE,"Quick save · slot 1");if(s.quickSaved)add(entries,Action.QUICK_LOAD,"Quick load · slot 1");}
            if(!s.psp)add(entries,Action.SAVES,"Manage saves");
            add(entries,Action.EDIT,"Edit screen & controls");
            add(entries,Action.TOUCH,s.hidden?"Show touch controls":"Hide touch controls");
            add(entries,Action.SETTINGS,s.psp?"Controls & appearance":"Display & input settings");
            if(!s.psp)add(entries,Action.CONTROLLER,"Physical controller settings");
            add(entries,Action.AUDIO,s.muted?"Unmute audio":"Mute audio");
            add(entries,Action.STATS,s.stats?"Hide performance stats":"Show performance stats");
            add(entries,Action.REPORT,"Performance report");
            if(s.psp){
                if(s.mode==2)add(entries,Action.VIDEO,s.direct?"Use compatibility video":"Use direct GPU video");
            }else{
                add(entries,Action.SPEED,"Speed: "+s.speed+"× (tap to change)");
                add(entries,Action.FULLSCREEN,s.immersive?"Show system bars":"Fullscreen");
                add(entries,Action.ORIENTATION,s.landscape?"Switch to portrait":"Switch to landscape");
                add(entries,Action.HELP,"Controls help");
            }
        }
        add(entries,Action.EXIT,"Return to library");
        return entries;
    }
    enum Group { SESSION, CONTROLS, AUDIO_VIDEO, DIAGNOSTICS, LIBRARY }
    static Group group(Action a){
        switch(a){
            case RESUME:case PAUSE:case SAVES:case QUICK_SAVE:case QUICK_LOAD:case SPEED:return Group.SESSION;
            case EDIT:case TOUCH:case LAYOUT:case SETTINGS:case CONTROLLER:case HELP:return Group.CONTROLS;
            case AUDIO:case VIDEO:case FULLSCREEN:case ORIENTATION:return Group.AUDIO_VIDEO;
            case STATS:case REPORT:return Group.DIAGNOSTICS;
            case EXIT:case CANCEL:return Group.LIBRARY;
            default:throw new AssertionError(a);
        }
    }
    static boolean quick(Action a){
        return a==Action.QUICK_SAVE||a==Action.QUICK_LOAD||a==Action.PAUSE||a==Action.SAVES||a==Action.EDIT||a==Action.TOUCH||a==Action.LAYOUT||a==Action.AUDIO;
    }
    static boolean restorePaused(boolean wasPaused,Action action){
        if(action==Action.RESUME)return false;
        if(action==Action.PAUSE||action==Action.SAVES||action==Action.QUICK_SAVE||action==Action.QUICK_LOAD||action==Action.EXIT)return true;
        return wasPaused;
    }
    // Same lifecycle invariant for UI-thread retro and worker-thread PSP.
    static boolean canRun(boolean ready,boolean foreground,boolean focused,boolean paused,boolean stopping){
        return ready&&foreground&&focused&&!paused&&!stopping;
    }
}
