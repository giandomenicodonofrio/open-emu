package io.openemu.mobile;
public final class MotionPolicySmoke{
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        check(MotionPolicy.enabled(false,true,1,1),"normal");
        check(!MotionPolicy.enabled(true,true,1,1),"reduce motion");
        check(!MotionPolicy.enabled(false,false,1,1),"system animator disabled");
        check(!MotionPolicy.enabled(false,true,0,1)&&!MotionPolicy.enabled(false,true,1,0),"system zero scale");
        check(!MotionPolicy.enabled(false,true,Float.NaN,1)&&!MotionPolicy.enabled(false,true,1,Float.POSITIVE_INFINITY),"invalid scales");
        check(!MotionPolicy.routeChanged(null,"home"),"initial page");
        check(!MotionPolicy.routeChanged("library","library"),"no same page replay");
        check(MotionPolicy.routeChanged("library","details:gb_a"),"open details");
        check(MotionPolicy.routeChanged("details:gb_a","library"),"back");
        check(!MotionPolicy.routeChanged("player","library"),"no player exit animation");
        check(MotionPolicy.RESULT_MS<MotionPolicy.PANEL_MS&&MotionPolicy.PANEL_MS<=MotionPolicy.PAGE_MS,"duration hierarchy");
        System.out.println("Motion route policy, duration and reduced-motion guards passed");
    }
}
