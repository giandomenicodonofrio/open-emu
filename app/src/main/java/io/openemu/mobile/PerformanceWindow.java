package io.openemu.mobile;

import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/** Bounded, allocation-free hot-path counters. One producer, input events may
 * come from UI. Durations are wall-clock times, not GPU or display latency. */
final class PerformanceWindow {
    private static final long SECOND=1_000_000_000L, MS=1_000_000L;
    private static final int LAST_BIN=200;
    private final int[] histogram=new int[LAST_BIN+1];
    private final AtomicLong input=new AtomicLong();
    private long start,guest,callNs,inputNs;
    private int calls,outputs,inputs;
    void reset(long now){
        start=now;guest=callNs=inputNs=0;calls=outputs=inputs=0;
        Arrays.fill(histogram,0);input.set(0);
    }
    void markInput(long now){input.set(now);}
    void sampleInput(long now){
        long stamp=input.getAndSet(0);
        if(stamp>0&&now>=stamp&&now-stamp<=SECOND){inputNs+=now-stamp;inputs++;}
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
        int target=(int)Math.ceil(calls*.95),seen=0,bin=0;
        while(bin<LAST_BIN&&(seen+=histogram[bin])<target)bin++;
        Snapshot s=new Snapshot(elapsed,guest,calls,outputs,callNs,calls==0?0:bin+1,inputs,inputNs);
        // Keep a pending input timestamp across window rollover.
        start=now;guest=callNs=inputNs=0;calls=outputs=inputs=0;Arrays.fill(histogram,0);
        return s;
    }
    static final class Snapshot {
        final long elapsed,guest;
        final int calls,outputs,p95,inputs;
        final double callsPerSecond,outputFps,speed,meanCallMs,meanInputMs;
        Snapshot(long elapsed,long guest,int calls,int outputs,long callNs,int p95,int inputs,long inputNs){
            this.elapsed=elapsed;this.guest=guest;this.calls=calls;this.outputs=outputs;this.p95=p95;this.inputs=inputs;
            callsPerSecond=calls*1e9/elapsed;outputFps=outputs*1e9/elapsed;speed=100.0*guest/elapsed;
            meanCallMs=calls==0?0:callNs/1e6/calls;meanInputMs=inputs==0?0:inputNs/1e6/inputs;
        }
        String p95Text(){return p95==0?"n/a":p95>LAST_BIN?">=200 ms":"<"+p95+" ms";}
        String inputText(){return inputs==0?"n/a":String.format(Locale.ROOT,"%.1f ms (%d)",meanInputMs,inputs);}
        String line(){return String.format(Locale.ROOT,"%.1f output FPS | %.1f calls/s | %.0f%%",outputFps,callsPerSecond,speed);}
        String timing(){return String.format(Locale.ROOT,"Call %.2f ms avg / %s p95 | Input sample %s",meanCallMs,p95Text(),inputText());}
    }
}
