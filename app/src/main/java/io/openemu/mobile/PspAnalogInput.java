package io.openemu.mobile;

/** One radial transfer function for touch and physical sticks. No Android dependency. */
final class PspAnalogInput {
    private static final long ACTIVE=1L<<32;
    private static float finite(float x){return Float.isNaN(x)||Float.isInfinite(x)?0:x;}
    static float clamp(float x,float min,float max){return Math.max(min,Math.min(max,finite(x)));}
    static int pack(float x,float y){
        int a=Math.round(clamp(x,-1,1)*32767),b=Math.round(clamp(y,-1,1)*32767);
        return (a&65535)<<16|(b&65535);
    }
    static float x(int value){return (short)(value>>>16)/32767f;}
    static float y(int value){return (short)value/32767f;}
    static int radial(float x,float y,float dead,boolean precision){
        x=clamp(x,-1,1);y=clamp(y,-1,1);dead=clamp(dead,0,.7f);
        float len=(float)Math.hypot(x,y);
        if(len<=dead||len==0)return 0;
        float magnitude=(Math.min(1,len)-dead)/(1-dead);
        if(precision)magnitude=(float)Math.pow(magnitude,1.5);
        return pack(x/len*magnitude,y/len*magnitude);
    }
    static float axis(float value,float min,float max){
        if(Float.isNaN(value)||Float.isInfinite(value)||Float.isNaN(min)||Float.isInfinite(min)||Float.isNaN(max)||Float.isInfinite(max)||min>=0||max<=0)return 0;
        return clamp(value/(value<0?-min:max),-1,1);
    }
    static long snapshot(boolean active,int value){return active?ACTIVE|(value&0xffffffffL):0;}
    static boolean active(long snapshot){return (snapshot&ACTIVE)!=0;}
    static int select(long snapshot,int pad){return active(snapshot)?(int)snapshot:pad;}
    /** A pointer owns the stick from down to up/cancel, even beyond its bounds.
     * Moving a different pointer never changes the stick. */
    static final class Touch {
        private int owner=-1,value;
        boolean capture(int id){if(id<0||owner>=0)return false;owner=id;value=0;return true;}
        boolean owns(int id){return owner>=0&&owner==id;}
        int owner(){return owner;}
        void move(int id,float x,float y,float dead,boolean precision){if(owns(id))value=radial(x,y,dead,precision);}
        void release(int id){if(owns(id))clear();}
        void clear(){owner=-1;value=0;}
        long snapshot(){return PspAnalogInput.snapshot(owner>=0,value);}
    }
}
