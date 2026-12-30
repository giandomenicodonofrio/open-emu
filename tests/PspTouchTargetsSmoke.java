package io.openemu.mobile;
public final class PspTouchTargetsSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static int pick(PspSeparatedLayout.Rect[] boxes,float x,float y,boolean separated){
        return PspTouchTargets.pick(boxes,x,y,6,separated,640,360,56);
    }
    public static void main(String[] args){
        PspSeparatedLayout.Rect[] boxes=PspSeparatedLayout.calculate(640,360,56,false);
        for(int i=1;i<boxes.length;i++){
            PspSeparatedLayout.Rect r=boxes[i];
            check(pick(boxes,r.cx(),r.cy(),true)==i,"button center "+i);
        }
        PspSeparatedLayout.Rect r=boxes[PspSeparatedLayout.TRIANGLE];
        check(pick(boxes,r.cx(),r.top-2,true)==PspSeparatedLayout.TRIANGLE,"face near miss");
        r=boxes[PspSeparatedLayout.STICK];
        check(pick(boxes,r.cx(),r.bottom+2,true)==PspSeparatedLayout.STICK,"analog near miss");
        check(pick(boxes,boxes[0].cx(),boxes[0].cy(),true)==-1,"video excluded");
        check(pick(boxes,639,1,true)==-1,"pause excluded");
        check(pick(boxes,-1,50,true)==-1&&pick(boxes,640,50,true)==-1,"bounds");
        check(pick(boxes,Float.NaN,0,true)==-1,"invalid pointer");
        PspSeparatedLayout.Rect[] close=new PspSeparatedLayout.Rect[11];
        close[0]=new PspSeparatedLayout.Rect(320,180,200,100);
        close[3]=new PspSeparatedLayout.Rect(90,180,20,20);
        close[4]=new PspSeparatedLayout.Rect(114,180,20,20);
        check(pick(close,101,180,false)==3,"nearest first");
        check(pick(close,103,180,false)==4,"nearest second");
        check(pick(close,104,180,false)==4,"exact hit outranks slop");
        check(pick(close,70,180,false)==-1,"outside slop");
        close[3]=new PspSeparatedLayout.Rect(219,180,20,20);
        check(pick(close,220,180,true)==-1&&pick(close,220,180,false)==3,"separated video exclusion only");
        check(PspTouchTargets.margin(new PspSeparatedLayout.Rect(0,0,8,8),6)==2,"tiny target cap");
        System.out.println("PSP touch targets: near misses, nearest selection, analog capture and video/pause exclusion passed");
    }
}
