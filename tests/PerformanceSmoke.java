package io.openemu.mobile;
public final class PerformanceSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static void near(double a,double b){check(Math.abs(a-b)<.00001,a+" != "+b);}
    public static void main(String[] args){
        PerformanceWindow w=new PerformanceWindow();long t=1_000_000_000L;
        w.reset(t);
        for(int i=0;i<60;i++){w.step(16_666_667L,i<57?4_000_000:25_000_000);if(i%2==0)w.output();}
        w.markInput(t+20_000_000);w.sampleInput(t+24_000_000);
        check(w.poll(t+999_999_999)==null,"no premature sample");
        PerformanceWindow.Snapshot s=w.poll(t+1_000_000_000);
        near(s.outputFps,30);near(s.callsPerSecond,60);near(s.speed,100.000002);
        near(s.meanCallMs,5.05);check(s.p95==5,"p95 bucket");near(s.meanInputMs,4);check(s.inputs==1,"input count");
        w.step(2_000_000_000,300_000_000);w.output();
        s=w.poll(t+2_000_000_000);near(s.speed,200);check(s.p95==201,"overflow bin");
        w.reset(t+10_000_000_000L);
        w.markInput(t+10_100_000_000L);w.sampleInput(t+11_200_000_000L);
        s=w.poll(t+12_000_000_000L);near(s.speed,0);check(s.inputs==0&&s.p95==0,"pause and stale input");
        w.markInput(t+12_900_000_000L);w.poll(t+13_000_000_000L);
        w.sampleInput(t+13_010_000_000L);s=w.poll(t+14_000_000_000L);
        near(s.meanInputMs,110);
        System.out.println("Performance windows: FPS, guest speed, p95, input sampling, pause and rollover passed");
    }
}
