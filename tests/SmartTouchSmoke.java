package io.openemu.mobile;
public final class SmartTouchSmoke {
    static void eq(int got,int want,String why){if(got!=want)throw new AssertionError(why+": "+got+" != "+want);}
    static SmartTouch.Target t(int id,float x,float y,float size){return new SmartTouch.Target(id,new PspSeparatedLayout.Rect(x,y,size,size));}
    public static void main(String[] args){
        PlayerZones z=new PlayerZones(800,360,56);
        SmartTouch.Target[] targets={t(1,710,150,30),t(2,750,150,30),t(SmartTouch.DPAD,70,145,60),t(SmartTouch.STICK,70,250,50)};
        SmartTouch s=new SmartTouch();
        eq(s.begin(10,targets,z,710,150,6,1),1,"initial exact");
        eq(s.move(10,targets,z,710,175,6,1),1,"near miss retention");
        eq(s.move(10,targets,z,730,150,6,1),1,"gap hysteresis");
        eq(s.move(10,targets,z,742,150,6,1),2,"intentional slide");
        eq(s.move(10,targets,z,400,150,6,1),0,"video releases digital");
        eq(s.move(10,targets,z,70,145,6,1),0,"no crossing lanes");
        s.release(10);eq(s.move(10,targets,z,710,150,6,1),0,"release");
        eq(s.begin(11,targets,z,710,174,6,1),1,"expanded acquisition");
        eq(s.begin(12,targets,z,710,174,0,1),0,"strict mode");
        eq(s.begin(13,targets,z,400,150,6,1),0,"video down");
        eq(s.move(13,targets,z,710,150,6,1),0,"video cannot activate buttons");
        eq(s.begin(14,targets,z,70,145,6,1),SmartTouch.DPAD,"dpad down");
        eq(s.move(14,targets,z,90,125,6,1),16|64,"diagonal");
        eq(s.move(14,targets,z,90,133,6,1),16|64,"diagonal hysteresis");
        eq(s.move(14,targets,z,90,145,6,1),16,"direction release");
        eq(s.move(14,targets,z,70,145,6,1),0,"neutral");
        eq(s.begin(15,targets,z,70,250,6,1),SmartTouch.STICK,"analog claim");
        eq(s.move(15,targets,z,90,125,6,1),0,"analog never becomes digital");
        eq(s.move(11,targets,z,710,150,6,1),1,"independent multitouch");
        eq(s.begin(16,targets,z,790,10,6,1),0,"pause protected");
        s.clear();eq(s.move(11,targets,z,710,150,6,1),0,"clear");
        System.out.println("Smart touch: acquisition, retention, slide, diagonals, multitouch, analog and protected zones passed");
    }
}
