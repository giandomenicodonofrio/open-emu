package io.openemu.mobile;
public final class PspSeparatedLayoutSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        for(int[] size:new int[][]{{640,360},{800,360},{960,540},{320,180},{400,300},{1024,768},{2400,1080},{1920,1080},{1120,360},{900,360},{800,240}}){
            float w=size[0],h=size[1],clear=h/360f*56;
            PspSeparatedLayout.Rect[] all=PspSeparatedLayout.calculate(w,h,clear,false);
            PspSeparatedLayout.Rect screen=all[0];
            check(Math.abs(screen.width()/screen.height()-PspSeparatedLayout.ASPECT)<.0001f,"aspect");
            PspSeparatedLayout.Rect pause=new PspSeparatedLayout.Rect(w-clear/2,clear/2,clear,clear);
            for(int i=0;i<all.length;i++){
                PspSeparatedLayout.Rect r=all[i];
                check(r.left>=-.01f&&r.top>=-.01f&&r.right<=w+.01f&&r.bottom<=h+.01f,"bounds "+i);
                check(!r.overlaps(pause),"pause overlap "+i);
                for(int j=0;j<i;j++)check(!r.overlaps(all[j]),"overlap "+i+"/"+j+" at "+w+"x"+h);
            }
            PspSeparatedLayout.Rect hidden=PspSeparatedLayout.calculate(w,h,clear,true)[0];
            check(!hidden.overlaps(pause)&&hidden.width()>=screen.width()-.01f,"controller-only video");
            check(Math.abs(hidden.width()/hidden.height()-PspSeparatedLayout.ASPECT)<.0001f,"hidden aspect");
        }
        System.out.println("PSP separated layout: bounds, aspect ratio, pause clearance and zero control intersections passed");
    }
}
