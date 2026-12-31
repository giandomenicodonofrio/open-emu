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
        w.reset(t);
        w.markInput(t+1_000_000);w.markInput(t+5_000_000);w.sampleInput(t+11_000_000);
        w.markInput(t+20_000_000);w.sampleInput(t+19_000_000);w.sampleInput(t+21_000_000);
        s=w.poll(t+1_000_000_000);check(s.inputs==2&&s.inputP95==11,"oldest pending and input p95");near(s.meanInputMs,5.5);
        PerformanceSession session=new PerformanceSession();
        w.reset(t);w.step(1_000_000_000L,10_000_000L);w.output();session.add(w.poll(t+1_000_000_000L));
        w.step(1_000_000_000L,30_000_000L);w.output();session.add(w.poll(t+3_000_000_000L));
        near(session.seconds(),3);near(session.speed(),200.0/3);near(session.outputFps(),2.0/3);near(session.meanCallMs(),20);
        for(int i=0;i<3600;i++){w.reset(t);w.step(1_000_000_000L,1_000_000L);session.add(w.poll(t+1_000_000_000L));}
        check(session.windows()==3602&&session.seconds()==3603,"long session aggregate");
        check(session.summary().contains("Time below 95%: 2.0 s"),"slow duration");
        session.reset();check(session.windows()==0&&session.speed()==0,"new session reset");
        System.out.println("Performance windows and extended session aggregation passed");
    }
}
