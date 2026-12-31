package io.openemu.mobile;

/** Non-blocking haptic event policy. Does not modify or delay input. */
final class TouchHaptics {
    static final int NONE=0, CLICK=1, TICK=2, RELEASE=3;
    static final int NORMAL=0, SOFT=1, OFF=2;
    private static final long MIN_INTERVAL_MS=24;
    private long last=-1;
    int event(boolean enabled,int mode,boolean releaseEnabled,int before,int after,
              boolean stickBefore,boolean stickAfter,boolean down,boolean up,long now){
        if(!enabled||mode==OFF)return NONE;
        int added=after&~before,removed=before&~after;
        boolean capture=!stickBefore&&stickAfter,drop=stickBefore&&!stickAfter;
        int effect=NONE;
        if(added!=0||capture){
            boolean primary=down||capture||(before==0&&added!=0);
            effect=mode==SOFT||!primary?TICK:CLICK;
        }else if(up&&releaseEnabled&&(removed!=0||drop))effect=RELEASE;
        if(effect==NONE)return NONE;
        if(last>=0&&now>=last&&now-last<MIN_INTERVAL_MS)return NONE;
        last=now;return effect;
    }
    void reset(){last=-1;}
}
