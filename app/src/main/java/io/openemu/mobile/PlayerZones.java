package io.openemu.mobile;

/** Shared hard boundaries: left controls, central video, right controls.
 * All coordinates are viewport pixels, with a dp-derived pause clearance. */
final class PlayerZones {
    final float width,height,rail,gap,top;
    final PspSeparatedLayout.Rect left,right,center;
    PlayerZones(float w,float h,float pause){this(w,h,pause,100);}
    PlayerZones(float w,float h,float pause,int railPercent){
        width=Math.max(1,w);height=Math.max(1,h);
        rail=ControlTuning.rail(width,height,railPercent);gap=Math.min(height*.022f,rail*.06f);
        top=Math.max(0,Math.min(height*.5f,pause));
        left=rect(gap,top,rail-gap,height-gap);
        right=rect(width-rail+gap,top,width-gap,height-gap);
        center=rect(rail+gap,rail>=pause?gap:top+gap,width-rail-gap,height-gap);
    }
    static PspSeparatedLayout.Rect rect(float l,float t,float r,float b){
        return new PspSeparatedLayout.Rect((l+r)/2,(t+b)/2,Math.max(.001f,r-l),Math.max(.001f,b-t));
    }
    static PspSeparatedLayout.Rect fit(PspSeparatedLayout.Rect zone,float aspect,float requestedWidth){
        float w=Math.min(Math.min(zone.width(),zone.height()*aspect),Math.max(.001f,requestedWidth));
        return new PspSeparatedLayout.Rect(zone.cx(),zone.cy(),w,w/aspect);
    }
    static PspSeparatedLayout.Rect constrain(PspSeparatedLayout.Rect zone,float aspect,float requestedWidth,float x,float y){
        PspSeparatedLayout.Rect r=fit(zone,aspect,requestedWidth);
        float cx=Math.max(zone.left+r.width()/2,Math.min(zone.right-r.width()/2,x));
        float cy=Math.max(zone.top+r.height()/2,Math.min(zone.bottom-r.height()/2,y));
        return new PspSeparatedLayout.Rect(cx,cy,r.width(),r.height());
    }
    static float resizedWidth(PspSeparatedLayout.Rect zone,float aspect,float current,float factor,float base,float min,float max){
        if(Float.isNaN(factor)||Float.isInfinite(factor)||factor<=0)return current;
        return fit(zone,aspect,Math.max(base*min,Math.min(base*max,current*factor))).width();
    }
    PspSeparatedLayout.Rect fullCenter(){
        // Center horizontally when possible, reserve a full header if not.
        return rect(gap,top+gap,width-gap,height-gap);
    }
    PspSeparatedLayout.Rect side(boolean onLeft){return onLeft?left:right;}
    static boolean leftControl(int id){return id==GameLayout.DPAD||id==256||id==4;}
}
