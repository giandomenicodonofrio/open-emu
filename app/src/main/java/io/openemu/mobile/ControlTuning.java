package io.openemu.mobile;

/** Shared, bounded, profile-scoped editor options. No Android dependency. */
final class ControlTuning {
    static final int MIN_RAIL=50, MAX_RAIL=125;
    static final ControlTuning DEFAULT=new ControlTuning(100,6,75);
    final int railPercent,hitDp,flashMs,dpadDead,hapticMode;
    final boolean floatingDpad,floatingStick,hapticRelease,thumbAssist;
    ControlTuning(int railPercent,int hitDp,int flashMs){this(railPercent,hitDp,flashMs,false,false,10);}
    ControlTuning(int railPercent,int hitDp,int flashMs,boolean floatingDpad,boolean floatingStick,int dpadDead){
        this(railPercent,hitDp,flashMs,floatingDpad,floatingStick,dpadDead,TouchHaptics.NORMAL,false);
    }
    ControlTuning(int railPercent,int hitDp,int flashMs,boolean floatingDpad,boolean floatingStick,int dpadDead,int hapticMode,boolean hapticRelease){
        this(railPercent,hitDp,flashMs,floatingDpad,floatingStick,dpadDead,hapticMode,hapticRelease,false);
    }
    ControlTuning(int railPercent,int hitDp,int flashMs,boolean floatingDpad,boolean floatingStick,int dpadDead,int hapticMode,boolean hapticRelease,boolean thumbAssist){
        this.thumbAssist=thumbAssist;
        this.hapticMode=Math.max(0,Math.min(2,hapticMode));this.hapticRelease=hapticRelease;
        this.floatingDpad=floatingDpad;this.floatingStick=floatingStick;this.dpadDead=Math.max(5,Math.min(20,dpadDead));
        this.railPercent=Math.max(MIN_RAIL,Math.min(MAX_RAIL,railPercent));
        this.hitDp=Math.max(0,Math.min(12,hitDp));
        this.flashMs=Math.max(0,Math.min(150,flashMs));
    }
    ControlTuning withRail(int percent){return new ControlTuning(percent,hitDp,flashMs,floatingDpad,floatingStick,dpadDead,hapticMode,hapticRelease,thumbAssist);}
    String encode(){String base=railPercent+","+hitDp+","+flashMs;String extended=base+","+(floatingDpad?1:0)+","+(floatingStick?1:0)+","+dpadDead;
        if(thumbAssist)return extended+","+hapticMode+","+(hapticRelease?1:0)+",1";
        if(hapticMode!=TouchHaptics.NORMAL||hapticRelease)return extended+","+hapticMode+","+(hapticRelease?1:0);
        return !floatingDpad&&!floatingStick&&dpadDead==10?base:extended;}
    static ControlTuning decode(String s){
        if(s==null)return DEFAULT;
        try{String[] a=s.split(",",-1);if(a.length==3)return new ControlTuning(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]));if((a.length==6||a.length==8||a.length==9)&&(a[3].equals("0")||a[3].equals("1"))&&(a[4].equals("0")||a[4].equals("1"))&&(a.length==6||a[7].equals("0")||a[7].equals("1"))&&(a.length!=9||a[8].equals("1")))return new ControlTuning(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),a[3].equals("1"),a[4].equals("1"),Integer.parseInt(a[5]),a.length>=8?Integer.parseInt(a[6]):TouchHaptics.NORMAL,a.length>=8&&a[7].equals("1"),a.length==9);}
        catch(NumberFormatException ignored){}
        return DEFAULT;
    }
    static boolean valid(String s){return s!=null&&decode(s).encode().equals(s);}
    static String snapshot(String geometry,ControlTuning tuning){return geometry+"|"+tuning.encode();}
    static String geometry(String snapshot){int i=snapshot.lastIndexOf('|');return i<0?snapshot:snapshot.substring(0,i);}
    static ControlTuning options(String snapshot){int i=snapshot.lastIndexOf('|');return i<0?DEFAULT:decode(snapshot.substring(i+1));}
    static float rail(float w,float h,int percent){return Math.min(w*.27f,h*.39f)*Math.max(MIN_RAIL,Math.min(MAX_RAIL,percent))/100f;}
    static float margin(float w,float h,float requested){return Math.max(0,Math.min(requested,Math.min(w,h)*.25f));}
}
