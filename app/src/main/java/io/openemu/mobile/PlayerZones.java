package io.openemu.mobile;

/** Shared hard boundaries: left controls, central video, right controls.
 * All coordinates are viewport pixels, with a dp-derived pause clearance. */
final class PlayerZones {
    final float width,height,rail,gap,top,pause;
    final PspSeparatedLayout.Rect left,right,center;
    PlayerZones(float w,float h,float pause){this(w,h,pause,100);}
    PlayerZones(float w,float h,float pause,int railPercent){
        width=Math.max(1,w);height=Math.max(1,h);this.pause=pause;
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
    PspSeparatedLayout.Rect videoZone(float aspect,boolean dual,boolean second,boolean hidden){
        PspSeparatedLayout.Rect area=hidden?fullCenter():center;
        if(!dual)return area;
        float spacing=Math.min(gap,Math.min(area.width(),area.height())*.04f);
        float side=Math.min((area.width()-spacing)/2,area.height()*aspect);
        float stack=Math.min(area.width(),(area.height()-spacing)/2*aspect);
        if(side>=stack){float mid=area.cx();return second?rect(mid+spacing/2,area.top,area.right,area.bottom):rect(area.left,area.top,mid-spacing/2,area.bottom);}
        float mid=area.cy();return second?rect(area.left,mid+spacing/2,area.right,area.bottom):rect(area.left,area.top,area.right,mid-spacing/2);
    }
    float videoCapacity(float aspect,boolean dual){
        return fit(videoZone(aspect,dual,false,false),aspect,Float.MAX_VALUE).width();
    }
    interface RailGuard { boolean preservesControls(PlayerZones candidate); }
    static boolean sameControl(PspSeparatedLayout.Rect a,PspSeparatedLayout.Rect b){
        return Math.abs(a.cx()-b.cx())<=.01f&&Math.abs(a.cy()-b.cy())<=.01f
            &&Math.abs(a.width()-b.width())<=.01f&&Math.abs(a.height()-b.height())<=.01f;
    }
    // Do not clip any previously available inward touch tolerance.
    static boolean preservesTouchSpace(PlayerZones original,PlayerZones candidate,PspSeparatedLayout.Rect button,boolean left,float reach){
        PspSeparatedLayout.Rect before=original.side(left),after=candidate.side(left);
        float oldSpace=left?before.right-button.right:button.left-before.left;
        float newSpace=left?after.right-button.right:button.left-after.left;
        return newSpace+.01f>=Math.min(Math.max(0,oldSpace),Math.max(0,reach));
    }
    /** Reclaim only unused rail space. Never trade control geometry for video size.
     * If no candidate fits, retain the original rails and cap the display. */
    static int railForVideo(float w,float h,float pause,int current,float aspect,boolean dual,float desired,RailGuard guard){
        int start=new ControlTuning(current,0,0).railPercent,best=start;
        float max=new PlayerZones(w,h,pause,start).videoCapacity(aspect,dual);
        if(desired<=max+.01f)return start;
        for(int p=start-1;p>=ControlTuning.MIN_RAIL;p--){
            PlayerZones candidate=new PlayerZones(w,h,pause,p);
            if(!guard.preservesControls(candidate))continue;
            float capacity=candidate.videoCapacity(aspect,dual);
            if(capacity>max+.01f){max=capacity;best=p;}
            if(capacity>=desired-.01f)return p;
        }
        return best;
    }
    /** Preserve each control's relative horizontal position and shrink its
     * dimensions proportionally when a lane is compressed. */
    static PspSeparatedLayout.Rect reflow(PspSeparatedLayout.Rect r,PspSeparatedLayout.Rect from,PspSeparatedLayout.Rect to,float aspect){
        float fraction=(r.cx()-from.left)/from.width();
        float scale=Math.min(1,to.width()/from.width());
        return constrain(to,aspect,r.width()*scale,to.left+fraction*to.width(),r.cy());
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
