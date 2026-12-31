package io.openemu.mobile;

/** One producer. Guest deadlines remain independent of display refresh. */
final class FramePacer {
    private long next,period,refresh=16666667L;
    private int planned,completed;
    private long callbackStart,resyncs,coalesced,budgetStops;
    void reset(){next=period=0;planned=completed=0;resyncs=coalesced=budgetStops=0;}
    void refresh(float hz){refresh=hz>=24&&hz<=240?Math.round(1e9/hz):16666667L;}
    void begin(long vsync,long start,long guestPeriod,int speed,int limit){
        long p=Math.max(1,guestPeriod/Math.max(1,speed));
        if(next==0||period!=p){next=vsync;period=p;}
        else if(vsync-next>Math.max(5*p,50_000_000L)){next=vsync;resyncs++;}
        callbackStart=start;completed=0;
        // Round guest deadlines to nearby vsyncs rather than always waiting
        // for the following one. This changes phase, not long-term speed.
        long horizon=vsync+Math.min(p/2,refresh/2);
        planned=horizon<next?0:(int)Math.min(Math.max(1,limit),1+(horizon-next)/p);
    }
    boolean shouldStep(long now){
        if(completed>=planned)return false;
        // Always allow the first due frame; limit catch-up on the UI thread.
        long budget=Math.min(12_000_000L,refresh*3/4);
        if(completed>0&&now-callbackStart>=budget){budgetStops++;return false;}
        return true;
    }
    void stepped(){next+=period;completed++;if(completed>1)coalesced++;}
    long resyncs(){return resyncs;}
    long coalesced(){return coalesced;}
    long budgetStops(){return budgetStops;}
    static double cadenceError(float refreshHz,double guestHz){
        if(!(refreshHz>0)||!(guestHz>0))return Double.POSITIVE_INFINITY;
        return Math.abs(refreshHz/guestHz-Math.max(1,Math.round(refreshHz/guestHz)));
    }
    /** Keep a compatible current mode, otherwise prefer a close integer
     * multiple of guest rate; choose lower refresh for equivalent cadence. */
    static int chooseRefresh(float[] modes,int current,double guestHz){
        if(current<0||current>=modes.length)return -1;
        double best=cadenceError(modes[current],guestHz);
        if(best<=.025)return current;
        int choice=current;
        for(int i=0;i<modes.length;i++){
            double error=cadenceError(modes[i],guestHz);
            if(error<best-.005||(choice!=current&&Math.abs(error-best)<=.005&&modes[i]<modes[choice])){
                choice=i;best=error;
            }
        }
        // Do not request a different mode for a negligible improvement.
        return cadenceError(modes[current],guestHz)-best>.05?choice:current;
    }
}
