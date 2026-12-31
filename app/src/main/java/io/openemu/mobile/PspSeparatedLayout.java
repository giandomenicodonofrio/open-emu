package io.openemu.mobile;

/** Geometry for an unobstructed PSP display; shared by drawing, hit-testing and video surface. */
final class PspSeparatedLayout {
    static final int SCREEN=0,DPAD=1,STICK=2,TRIANGLE=3,SQUARE=4,CIRCLE=5,CROSS=6,L=7,R=8,SELECT=9,START=10,COUNT=11;
    static final float ASPECT=480f/272f;
    static final class Rect {
        final float left,top,right,bottom;
        Rect(float cx,float cy,float w,float h){left=cx-w/2;top=cy-h/2;right=cx+w/2;bottom=cy+h/2;}
        float width(){return right-left;}float height(){return bottom-top;}
        float cx(){return (left+right)/2;}float cy(){return (top+bottom)/2;}
        boolean overlaps(Rect other){return left<other.right&&right>other.left&&top<other.bottom&&bottom>other.top;}
    }
    private PspSeparatedLayout(){}
    private static Rect fit(float left,float top,float right,float bottom){
        float w=Math.min(right-left,(bottom-top)*ASPECT);
        return new Rect((left+right)/2,(top+bottom)/2,w,w/ASPECT);
    }
    static Rect[] calculate(float w,float h,float pauseClear,boolean hidden){return calculate(w,h,pauseClear,hidden,100);}
    static Rect[] calculate(float w,float h,float pauseClear,boolean hidden,int railPercent){
        w=Math.max(1,w);h=Math.max(1,h);
        float top=Math.max(0,Math.min(h*.5f,pauseClear)),area=h-top;
        float rail=ControlTuning.rail(w,h,railPercent),gap=Math.min(h*.022f,rail*.06f);
        float x=rail/2,rx=w-x;
        Rect[] out=new Rect[COUNT];
        if(hidden){
            Rect below=fit(gap,top+gap,w-gap,h-gap);
            // On a very wide phone the display can use the full height while
            // remaining entirely to the left of the pause target.
            Rect left=pauseClear<w-2*gap?fit(gap,gap,w-pauseClear-gap,h-gap):below;
            out[SCREEN]=left.width()>below.width()?left:below;
        }else out[SCREEN]=fit(rail+gap,rail>=pauseClear?gap:top+gap,w-rail-gap,h-gap);
        float dpad=Math.min(rail*.90f,area*.30f),stick=Math.min(rail*.80f,area*.27f);
        out[DPAD]=new Rect(x,top+area*.36f,dpad,dpad);
        out[STICK]=new Rect(x,top+area*.70f,stick,stick);
        float offset=Math.min(rail*.30f,area*.20f),face=offset*.98f,cy=top+area*.50f;
        out[TRIANGLE]=new Rect(rx,cy-offset,face,face);
        out[SQUARE]=new Rect(rx-offset,cy,face,face);
        out[CIRCLE]=new Rect(rx+offset,cy,face,face);
        out[CROSS]=new Rect(rx,cy+offset,face,face);
        float shoulder=Math.min(rail*.92f,area*.27f);
        out[L]=new Rect(x,top+area*.08f,shoulder,shoulder/2.5f);
        out[R]=new Rect(rx,top+area*.08f,shoulder,shoulder/2.5f);
        float small=Math.min(rail*.86f,area*.27f);
        out[SELECT]=new Rect(x,top+area*.94f,small,small/2.6f);
        out[START]=new Rect(rx,top+area*.94f,small,small/2.6f);
        return out;
    }
}
