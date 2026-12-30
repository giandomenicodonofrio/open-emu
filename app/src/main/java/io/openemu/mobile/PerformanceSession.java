package io.openemu.mobile;
import java.util.Locale;
/** Aggregate completed windows, weighted by elapsed time, not by window count. */
final class PerformanceSession {
    private long elapsed,guest,calls,outputs,slow,fast,windows;
    private double callMs,inputMs;
    private long inputSamples;
    private int worstP95;
    void reset(){elapsed=guest=calls=outputs=slow=fast=windows=inputSamples=0;callMs=inputMs=0;worstP95=0;}
    void add(PerformanceWindow.Snapshot s){
        elapsed+=s.elapsed;guest+=s.guest;calls+=s.calls;outputs+=s.outputs;windows++;
        if(s.speed<95)slow+=s.elapsed;if(s.speed>105)fast+=s.elapsed;
        callMs+=s.meanCallMs*s.calls;inputMs+=s.meanInputMs*s.inputs;inputSamples+=s.inputs;
        worstP95=Math.max(worstP95,s.p95);
    }
    long windows(){return windows;}
    double speed(){return elapsed==0?0:100.0*guest/elapsed;}
    double outputFps(){return elapsed==0?0:outputs*1e9/elapsed;}
    double seconds(){return elapsed/1e9;}
    double meanCallMs(){return calls==0?0:callMs/calls;}
    String summary(){
        if(windows==0)return "No completed session windows.";
        return String.format(Locale.ROOT,"Session totals (completed windows only)\nActive measured: %.1f s | windows: %d | calls: %d | output frames: %d\nWeighted speed: %.1f%% | output FPS: %.1f | mean call: %.2f ms\nTime below 95%%: %.1f s | above 105%%: %.1f s (relative to 1x, includes intentional fast-forward)\nWorst window p95: %s | input samples: %d | mean input sample: %s",seconds(),windows,calls,outputs,speed(),outputFps(),meanCallMs(),slow/1e9,fast/1e9,worstP95==0?"n/a":worstP95>200?">=200 ms":"<"+worstP95+" ms",inputSamples,inputSamples==0?"n/a":String.format(Locale.ROOT,"%.2f ms",inputMs/inputSamples));
    }
}
