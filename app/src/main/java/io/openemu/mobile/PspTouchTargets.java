package io.openemu.mobile;

/** One target per pointer, with invisible hit slop. No Android dependency. */
final class PspTouchTargets {
    private PspTouchTargets(){}
    static float margin(PspSeparatedLayout.Rect r,float maxMargin){
        return Math.max(0,Math.min(maxMargin,Math.min(r.width(),r.height())*.25f));
    }
    private static boolean inside(PspSeparatedLayout.Rect r,float x,float y){
        return x>=r.left&&x<r.right&&y>=r.top&&y<r.bottom;
    }
    // Distance from the visible shape, not its center; exact hits beat slop.
    private static float distance(PspSeparatedLayout.Rect r,int index,float x,float y){
        if(index==PspSeparatedLayout.STICK)
            return Math.max(0,(float)Math.hypot(x-r.cx(),y-r.cy())-r.width()/2);
        float dx=Math.max(0,Math.max(r.left-x,x-r.right));
        float dy=Math.max(0,Math.max(r.top-y,y-r.bottom));
        return (float)Math.hypot(dx,dy);
    }
    static int pick(PspSeparatedLayout.Rect[] boxes,float x,float y,float maxMargin,boolean separated,float width,float height,float pauseClear){
        if(Float.isNaN(x)||Float.isNaN(y)||x<0||y<0||x>=width||y>=height)return -1;
        if(x>=width-pauseClear&&y<pauseClear)return -1;
        if(separated&&inside(boxes[PspSeparatedLayout.SCREEN],x,y))return -1;
        int best=-1;float bestDistance=Float.POSITIVE_INFINITY,bestCenter=Float.POSITIVE_INFINITY;
        // Last drawn control wins exact ties. Otherwise nearest visible shape wins.
        for(int i=boxes.length-1;i>0;i--){
            PspSeparatedLayout.Rect r=boxes[i];
            if(r==null||r.width()<=0||r.height()<=0)continue;
            float distance=distance(r,i,x,y);
            if(distance>margin(r,maxMargin))continue;
            float dx=x-r.cx(),dy=y-r.cy(),center=dx*dx+dy*dy;
            if(distance<bestDistance||(distance==bestDistance&&center<bestCenter)){
                best=i;bestDistance=distance;bestCenter=center;
            }
        }
        return best;
    }
}
