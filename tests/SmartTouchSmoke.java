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
        ControlTuning floating=new ControlTuning(100,6,75,true,true,10);
        eq(s.begin(20,targets,z,80,150,6,1,floating),SmartTouch.DPAD,"floating pad");
        eq(s.move(20,targets,z,80,150,6,1,floating),0,"floating neutral at down");
        eq(s.move(20,targets,z,100,130,6,1,floating),16|64,"relative diagonal");
        if(s.visualBox(SmartTouch.DPAD)==null||s.visualBox(SmartTouch.DPAD).overlaps(z.center))throw new AssertionError("visual lane");
        eq(s.begin(21,targets,z,70,145,6,1,floating),0,"single floating pad owner");
        eq(s.move(21,targets,z,90,145,6,1,floating),0,"second finger cannot claim floating pad by slide");
        eq(s.move(20,targets,z,400,150,6,1,floating),0,"floating video neutral");
        eq(s.begin(22,targets,z,710,150,6,1,floating),1,"independent face button");
        eq(s.move(22,targets,z,710,150,6,1,floating),1,"face held");
        s.release(20);if(s.visualBox(SmartTouch.DPAD)!=null)throw new AssertionError("floating release");
        eq(s.move(21,targets,z,90,145,6,1,floating),0,"floating pad needs fresh down");
        eq(s.begin(23,targets,z,80,255,6,1,floating),SmartTouch.STICK,"floating stick");
        if(s.originX(23,70)!=80||s.originY(23,250)!=255)throw new AssertionError("relative stick origin");
        eq(s.move(23,targets,z,90,145,6,1,floating),0,"no stick digital conversion");
        s.clear();if(s.visualBox(SmartTouch.STICK)!=null)throw new AssertionError("cancel clears visual");
        eq(SmartTouch.directions(.12f,0,0,.20f),0,"adjustable dead zone");
        System.out.println("Smart touch and floating directional controls passed");
    }
}
