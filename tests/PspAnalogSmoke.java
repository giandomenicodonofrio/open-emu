package io.openemu.mobile;
public final class PspAnalogSmoke {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void near(float got,float expected){check(Math.abs(got-expected)<.0002f,got+" != "+expected);}
    public static void main(String[] args){
        check(PspAnalogInput.radial(.04f,.04f,.08f,false)==0,"radial dead zone");
        int a=PspAnalogInput.radial(.5f,0,.1f,false);near(PspAnalogInput.x(a),.4f/.9f);
        int b=PspAnalogInput.radial(.5f,0,.1f,true);check(PspAnalogInput.x(b)<PspAnalogInput.x(a),"precision curve");
        int d=PspAnalogInput.radial(1,1,.08f,false);near(PspAnalogInput.x(d),.7071068f);near(PspAnalogInput.y(d),.7071068f);
        d=PspAnalogInput.radial(-1,0,.08f,false);near(PspAnalogInput.x(d),-1);near(PspAnalogInput.y(d),0);
        check(PspAnalogInput.radial(Float.NaN,Float.POSITIVE_INFINITY,.1f,false)==0,"invalid values");
        near(PspAnalogInput.axis(-2,-4,2),-.5f);near(PspAnalogInput.axis(1,-4,2),.5f);
        near(PspAnalogInput.axis(1,0,1),0);
        PspAnalogInput.Touch t=new PspAnalogInput.Touch();
        check(t.capture(7)&&!t.capture(8),"pointer ownership");
        int pad=PspAnalogInput.pack(0,1);
        check(PspAnalogInput.select(t.snapshot(),pad)==0,"neutral touch overrides pad");
        t.move(7,4,0,.08f,false);near(PspAnalogInput.x(PspAnalogInput.select(t.snapshot(),pad)),1);
        long old=t.snapshot();t.move(8,0,-1,.08f,false);t.release(8);check(t.snapshot()==old,"second finger cannot steal");
        t.move(7,-1,0,.08f,false);near(PspAnalogInput.x((int)t.snapshot()),-1);
        t.release(7);check(PspAnalogInput.select(t.snapshot(),pad)==pad,"release resumes physical controller");
        check(t.capture(8),"new gesture");t.clear();check(t.owner()==-1&&t.snapshot()==0,"cancel");
        System.out.println("PSP analog radial mapping, precision, saturation, pointer ownership and release passed");
    }
}
