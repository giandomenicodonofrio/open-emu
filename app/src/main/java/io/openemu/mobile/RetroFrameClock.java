package io.openemu.mobile;

/** Independent guest deadlines. Long stalls rebase wall time, never skip guest steps. */
final class RetroFrameClock {
    private final long period;
    private long next,resyncs;
    RetroFrameClock(long guestPeriod,int speed,long start){
        period=Math.max(1,guestPeriod/Math.max(1,speed));next=start;
    }
    long waitNs(long now){return Math.max(0,next-now);}
    boolean due(long now){return now>=next;}
    void stepped(long now){
        next+=period;
        if(now-next>Math.max(50_000_000L,5*period)){next=now+period;resyncs++;}
    }
    long resyncs(){return resyncs;}
}
