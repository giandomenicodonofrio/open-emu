package io.openemu.mobile;

/** Shared buffering presets, measured in stereo frames, not PCM shorts. */
final class AudioBufferPolicy {
    final int rate,block,track,capacity,prefill,maxPrefill,step,fade;
    final boolean demanding;
    AudioBufferPolicy(int rate,boolean demanding){
        if(rate!=32768&&rate!=44100&&rate!=48000)throw new IllegalArgumentException("Unsupported PCM rate");
        this.rate=rate;this.demanding=demanding;
        block=frames(10);track=frames(demanding?60:40);
        capacity=frames(250);prefill=frames(demanding?80:50);
        maxPrefill=frames(demanding?150:120);step=frames(10);fade=frames(5);
    }
    private int frames(int ms){return Math.max(1,(int)((long)rate*ms/1000));}
    PspPcmQueue queue(){return new PspPcmQueue(capacity,prefill,maxPrefill,step,fade);}
}
