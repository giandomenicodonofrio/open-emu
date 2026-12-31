package io.openemu.mobile;
import java.util.Arrays;
public final class PspAudioSmoke {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static short[] tone(int frames,short l,short r){
        short[] out=new short[frames*2];for(int i=0;i<out.length;i+=2){out[i]=l;out[i+1]=r;}return out;
    }
    public static void main(String[] args){
        PspPcmQueue q=new PspPcmQueue(2000,800);
        short[] block=new short[882],tone=tone(441,(short)12000,(short)-8000);
        q.offer(tone,tone.length);check(!q.primed(),"prefill");
        q.read(block);check(block[0]==0&&block[880]==0&&q.bufferedFrames()==441,"silence before prefill");
        q.offer(tone,tone.length);check(q.primed(),"prefilled");
        q.read(block);check(block[0]==0&&block[1]==0&&block[880]==12000&&block[881]==-8000,"stereo fade in");
        q.read(block);check(block[0]==12000&&block[1]==-8000,"continuous stereo");
        q.read(block);check(q.underruns()==1&&block[0]==12000&&block[1]==-8000&&block[880]==0&&block[881]==0,"fade out on starvation");
        q.read(block);check(q.underruns()==1&&block[0]==0,"rebuffering");
        q.offer(tone,tone.length);q.offer(tone,tone.length);q.read(block);check(block[0]==0&&block[880]==12000,"recover");
        short[] over=tone(3000,(short)-12000,(short)8000);q.offer(over,over.length);
        check(q.bufferedFrames()==2000&&q.droppedFrames()==1441,"bounded overflow");
        q.read(block);check(block[0]==12000&&block[880]==-12000&&block[881]==8000,"overflow crossfade");
        q.clear();Arrays.fill(block,(short)5);q.read(block);check(block[0]==0&&block[880]==0&&q.bufferedFrames()==0,"reset");
        for(int rate:new int[]{32768,44100,48000})for(boolean demanding:new boolean[]{false,true}){
            AudioBufferPolicy policy=new AudioBufferPolicy(rate,demanding);
            check(policy.prefill<policy.maxPrefill&&policy.maxPrefill<policy.capacity,"bounded policy");
            PspPcmQueue adaptive=policy.queue();
            short[] sample=tone(policy.block,(short)12000,(short)-8000);
            short[] output=new short[sample.length];
            int initial=adaptive.targetFrames();
            for(int i=0;i<30;i++){adaptive.offer(sample,sample.length);if(adaptive.primed())break;}
            check(adaptive.primed(),"startup");
            for(int i=0;i<30;i++)adaptive.read(output);
            check(adaptive.targetFrames()==initial+policy.step,"grow on starvation");
            check(adaptive.underruns()==1,"one starvation per rebuffer");
            for(int i=0;i<30;i++){adaptive.offer(sample,sample.length);if(adaptive.primed())break;}
            check(adaptive.primed(),"adaptive recovery");
            for(int i=0;i<510;i++){adaptive.read(output);adaptive.offer(sample,sample.length);}
            check(adaptive.targetFrames()==initial,"decay after stable blocks");
            check(adaptive.bufferedFrames()<=policy.capacity,"bounded");
            adaptive.clear();check(adaptive.bufferedFrames()==0&&adaptive.targetFrames()==initial,"new generation reset");
        }
        PspPcmQueue cap=new PspPcmQueue(100,20,40,10,5);
        short[] twenty=tone(20,(short)100,(short)-100),forty=tone(40,(short)100,(short)-100);
        for(int i=0;i<10;i++){cap.offer(forty,forty.length);cap.read(twenty);cap.read(twenty);cap.read(twenty);}
        check(cap.targetFrames()==40,"adaptive cap");
        System.out.println("Shared PCM prebuffer, stereo FIFO, starvation fade, adaptive recovery, overflow and reset passed");
    }
}
