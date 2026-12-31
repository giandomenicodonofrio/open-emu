package io.openemu.mobile;

/** Shared, bounded, profile-scoped editor options. No Android dependency. */
final class ControlTuning {
    static final ControlTuning DEFAULT=new ControlTuning(100,6,75);
    final int railPercent,hitDp,flashMs;
    ControlTuning(int railPercent,int hitDp,int flashMs){
        this.railPercent=Math.max(80,Math.min(125,railPercent));
        this.hitDp=Math.max(0,Math.min(12,hitDp));
        this.flashMs=Math.max(0,Math.min(150,flashMs));
    }
    String encode(){return railPercent+","+hitDp+","+flashMs;}
    static ControlTuning decode(String s){
        if(s==null)return DEFAULT;
        try{String[] a=s.split(",",-1);if(a.length==3)return new ControlTuning(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]));}
        catch(NumberFormatException ignored){}
        return DEFAULT;
    }
    static boolean valid(String s){return s!=null&&decode(s).encode().equals(s);}
    static String snapshot(String geometry,ControlTuning tuning){return geometry+"|"+tuning.encode();}
    static String geometry(String snapshot){int i=snapshot.lastIndexOf('|');return i<0?snapshot:snapshot.substring(0,i);}
    static ControlTuning options(String snapshot){int i=snapshot.lastIndexOf('|');return i<0?DEFAULT:decode(snapshot.substring(i+1));}
    static float rail(float w,float h,int percent){return Math.min(w*.27f,h*.39f)*new ControlTuning(percent,6,75).railPercent/100f;}
    static float margin(float w,float h,float requested){return Math.max(0,Math.min(requested,Math.min(w,h)*.25f));}
}
