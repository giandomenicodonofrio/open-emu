package io.openemu.mobile;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Process;

/** Independent PCM consumer. Never writes AudioTrack on the emulation thread. */
final class PspAudioOutput implements AutoCloseable {
    private final int RATE,BLOCK,TRACK_FRAMES;
    private final PspPcmQueue queue; // 250 ms max, 80 ms prebuffer
    private final Object gate=new Object();
    private final Thread worker;
    private volatile boolean closed,active,available;
    private int generation;
    private volatile int deviceUnderruns;
    PspAudioOutput(){this(44100,"psp-audio");}
    PspAudioOutput(int rate,String threadName){
        if(rate!=44100&&rate!=48000)throw new IllegalArgumentException("Unsupported PCM rate");
        RATE=rate;BLOCK=rate/100;TRACK_FRAMES=rate*60/1000;
        queue=new PspPcmQueue(rate/4,rate*80/1000);
        worker=new Thread(this::run,threadName);worker.start();
    }
    void active(boolean enabled){
        synchronized(gate){
            if(active==enabled)return;
            active=enabled;generation++;queue.clear();gate.notifyAll();
        }
    }
    void offer(short[] pcm,int count){
        synchronized(gate){if(active&&!closed)queue.offer(pcm,count);}
    }
    String stats(){
        return available?"Audio "+queue.bufferedFrames()*1000/ RATE+" ms · gaps "+queue.underruns()+" / "+deviceUnderruns+" · drop "+queue.droppedFrames():"Audio unavailable";
    }
    private int epoch(){synchronized(gate){return generation;}}
    private void nap(long ms)throws InterruptedException{synchronized(gate){if(!closed)gate.wait(ms);}}
    private void run(){
        AudioTrack track=null;
        try{
            try{Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);}catch(RuntimeException ignored){}
            int min=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)return;
            track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(min,TRACK_FRAMES*4)).setTransferMode(AudioTrack.MODE_STREAM).build();
            if(track.getState()!=AudioTrack.STATE_INITIALIZED)return;
            if(Build.VERSION.SDK_INT>=31)track.setStartThresholdInFrames(Math.min(TRACK_FRAMES,track.getBufferSizeInFrames()));
            available=true;
            short[] block=new short[BLOCK*2];
            int offset=block.length,seen=-1;
            boolean playing=false;
            while(!closed){
                int current=epoch();
                if(current!=seen||!active){
                    if(playing){track.pause();track.flush();playing=false;}
                    offset=block.length;seen=current;
                }
                if(!active){nap(15);continue;}
                if(!playing){
                    if(!queue.primed()){nap(4);continue;}
                    track.play();playing=true;
                }
                if(offset==block.length){queue.read(block);offset=0;}
                if(!active||epoch()!=seen)continue;
                int n=track.write(block,offset,block.length-offset,AudioTrack.WRITE_NON_BLOCKING);
                if(n<0)break;
                if(n==0){nap(3);continue;}
                offset+=n;
                if(Build.VERSION.SDK_INT>=24)deviceUnderruns=track.getUnderrunCount();
            }
        }catch(InterruptedException ignored){
            Thread.currentThread().interrupt();
        }catch(RuntimeException e){
            android.util.Log.w("OpenEmuPSP","Audio output stopped",e);
        }finally{
            available=false;
            if(track!=null){try{track.pause();track.flush();}catch(RuntimeException ignored){}track.release();}
        }
    }
    @Override public void close(){
        synchronized(gate){closed=true;active=false;generation++;queue.clear();gate.notifyAll();}
        try{worker.join(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
}
