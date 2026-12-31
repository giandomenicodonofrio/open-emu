package io.openemu.mobile;

import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/** Bounded, allocation-free hot-path counters. One producer, input events may
 * come from UI. Durations are wall-clock times, not GPU or display latency. */
final class PerformanceWindow {
    private static final long SECOND=1_000_000_000L, MS=1_000_000L;
    private static final int LAST_BIN=200;
    private final int[] histogram=new int[LAST_BIN+1],inputHistogram=new int[LAST_BIN+1];
    private final AtomicLong input=new AtomicLong();
    private long start,guest,callNs,inputNs;
    private int calls,outputs,inputs;
    void reset(long now){
        start=now;guest=callNs=inputNs=0;calls=outputs=inputs=0;
        Arrays.fill(histogram,0);Arrays.fill(inputHistogram,0);input.set(0);
    }
    void markInput(long now){if(now>0)input.compareAndSet(0,now);}
    void sampleInput(long now){
        long stamp=input.get();
        if(stamp<=0||now<stamp||!input.compareAndSet(stamp,0))return;
        if(now-stamp<=SECOND){long delay=now-stamp;inputNs+=delay;inputs++;inputHistogram[(int)Math.min(LAST_BIN,delay/MS)]++;}
    }
    void step(long guestNs,long durationNs){
        guest+=Math.max(0,guestNs);
        long duration=Math.max(0,durationNs);callNs+=duration;calls++;
        histogram[(int)Math.min(LAST_BIN,duration/MS)]++;
    }
    void output(){outputs++;}
    boolean due(long now){return now-start>=SECOND;}
    Snapshot poll(long now){
        long elapsed=now-start;
        if(elapsed<SECOND)return null;
        Snapshot s=new Snapshot(elapsed,guest,calls,outputs,callNs,p95(histogram,calls),inputs,inputNs,p95(inputHistogram,inputs));
        // Keep a pending input timestamp across window rollover.
        start=now;guest=callNs=inputNs=0;calls=outputs=inputs=0;Arrays.fill(histogram,0);Arrays.fill(inputHistogram,0);
        return s;
    }
    private static int p95(int[] bins,int count){
        if(count==0)return 0;int target=(int)Math.ceil(count*.95),seen=0,bin=0;
        while(bin<LAST_BIN&&(seen+=bins[bin])<target)bin++;
        return bin+1;
    }
    static final class Snapshot {
        final long elapsed,guest;
        final int calls,outputs,p95,inputs,inputP95;
        final double callsPerSecond,outputFps,speed,meanCallMs,meanInputMs;
        Snapshot(long elapsed,long guest,int calls,int outputs,long callNs,int p95,int inputs,long inputNs,int inputP95){
            this.elapsed=elapsed;this.guest=guest;this.calls=calls;this.outputs=outputs;this.p95=p95;this.inputs=inputs;this.inputP95=inputP95;
            callsPerSecond=calls*1e9/elapsed;outputFps=outputs*1e9/elapsed;speed=100.0*guest/elapsed;
            meanCallMs=calls==0?0:callNs/1e6/calls;meanInputMs=inputs==0?0:inputNs/1e6/inputs;
        }
        String p95Text(){return p95==0?"n/a":p95>LAST_BIN?">=200 ms":"<"+p95+" ms";}
        String inputText(){return inputs==0?"n/a":String.format(Locale.ROOT,"%.1f ms avg / %s p95 (%d)",meanInputMs,inputP95>LAST_BIN?">=200 ms":"<"+inputP95+" ms",inputs);}
        String line(){return String.format(Locale.ROOT,"%.1f output FPS | %.1f calls/s | %.0f%%",outputFps,callsPerSecond,speed);}
        String timing(){return String.format(Locale.ROOT,"Call %.2f ms avg / %s p95 | Input sample %s",meanCallMs,p95Text(),inputText());}
    }
}
