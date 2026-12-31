package io.openemu.mobile;
public final class TouchHapticsSmoke {
    static void eq(int got,int want){if(got!=want)throw new AssertionError(got+" != "+want);}
    public static void main(String[] args){
        TouchHaptics h=new TouchHaptics();
        eq(h.event(true,0,false,0,1,false,false,true,false,100),1);
        eq(h.event(true,0,false,1,1,false,false,false,false,130),0);
        eq(h.event(true,0,false,1,2,false,false,false,false,140),2);
        eq(h.event(true,0,false,2,4,false,false,false,false,145),0);
        eq(h.event(true,0,false,4,0,false,false,false,true,180),0);
        eq(h.event(true,0,true,0,16,false,false,true,false,200),1);
        eq(h.event(true,0,true,16,80,false,false,false,false,230),2);
        eq(h.event(true,0,true,80,0,false,false,false,true,260),3);
        eq(h.event(true,0,true,0,0,false,true,true,false,290),1);
        eq(h.event(true,0,true,0,0,true,true,false,false,320),0);
        eq(h.event(true,0,true,0,0,true,false,false,true,350),3);
        eq(h.event(true,1,false,0,1,false,false,true,false,380),2);
        eq(h.event(true,2,true,0,1,false,false,true,false,410),0);
        eq(h.event(false,0,true,0,1,false,false,true,false,440),0);
        eq(h.event(true,0,true,1,0,false,false,false,false,450),0);
        h.reset();eq(h.event(true,0,false,0,1,false,false,true,false,451),1);
        System.out.println("Touch haptics: press, hold, slide, diagonal, release, analog, suppression and reset passed");
    }
}
