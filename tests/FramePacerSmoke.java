package io.openemu.mobile;
public final class FramePacerSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static int simulate(float hz,long period,int speed){
        FramePacer p=new FramePacer();p.refresh(hz);int count=0;
        int callbacks=Math.round(hz*20);
        for(int i=0;i<callbacks;i++){
            long now=1_000_000_000L+Math.round(i*1e9/hz);
            p.begin(now,now,period,speed,speed+2);
            while(p.shouldStep(now)){p.stepped();count++;}
        }
        check(p.resyncs()==0,"no resync on stable display");
        check(Math.abs(count-20e9/period*speed)<=speed+2,"guest speed "+hz+" "+period+" "+speed+" actual "+count);
        return count;
    }
    public static void main(String[] args){
        for(float hz:new float[]{50,60,90,120,144})for(long period:new long[]{16742706,16715116,16639260,20000000})for(int speed:new int[]{1,2,3})simulate(hz,period,speed);
        FramePacer p=new FramePacer();long t=1_000_000_000L;
        p.begin(t,t,16666667,1,3);check(p.shouldStep(t),"first frame");p.stepped();check(!p.shouldStep(t),"no duplicate");
        t+=50_000_000;p.begin(t,t,16666667,1,3);check(p.shouldStep(t),"catch-up first");p.stepped();
        check(!p.shouldStep(t+13_000_000),"budget stop");check(p.budgetStops()==1,"budget counter");
        t+=16_666_667;p.begin(t,t,16666667,1,3);while(p.shouldStep(t))p.stepped();check(p.coalesced()>0,"coalesced");
        t+=5_000_000_000L;p.begin(t,t,16666667,1,3);check(p.shouldStep(t),"stall recovery");p.stepped();check(!p.shouldStep(t)&&p.resyncs()==1,"bounded stall recovery");
        p.reset();p.begin(t,t,16666667,1,3);check(p.resyncs()==0&&p.coalesced()==0&&p.shouldStep(t),"pause reset");
        check(FramePacer.chooseRefresh(new float[]{90,60,120},0,59.7275)==1,"prefer 60 over 90");
        check(FramePacer.chooseRefresh(new float[]{120,60,90},0,60)==0,"keep 120");
        check(FramePacer.chooseRefresh(new float[]{60,50,100},0,50)==1,"PAL cadence");
        check(FramePacer.chooseRefresh(new float[]{90},0,60)==0,"no alternative");
        System.out.println("Frame pacing: 60 cadence simulations, speed, bounded backlog, UI budget and refresh selection passed");
    }
}
