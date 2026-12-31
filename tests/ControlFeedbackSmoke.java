package io.openemu.mobile;
public final class ControlFeedbackSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        ControlFeedback f=new ControlFeedback();
        check(f.press(0,1,100),"first press");
        check(!f.press(1,1,110),"no hold repeat");
        check(!f.press(1,0,115),"no release vibration");
        check(f.visual(0,120)==1,"brief visual acknowledgement");
        check(f.press(0,2,130),"second press");
        check(f.visual(0,174)==3&&f.visual(0,175)==2,"independent expiries");
        check(f.visual(2,205)==2&&f.visual(0,205)==0,"held state and expiry");
        check(f.press(0,64|16,210),"one event for diagonal");
        f.clear();check(f.visual(0,211)==0,"clear on pause");
        System.out.println("Control feedback press edges, short-tap visual pulse and reset passed");
    }
}
