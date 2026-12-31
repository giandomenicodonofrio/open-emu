package io.openemu.mobile;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Process;

/** Shared PCM consumer for all seven systems. Only this worker owns AudioTrack. */
final class PspAudioOutput implements AutoCloseable {
    private final AudioBufferPolicy policy;
    private final PspPcmQueue queue;
    private final Object gate=new Object();
    private final Thread worker;
    private volatile boolean closed,active,available,finished;
    private int generation;
    private volatile int deviceUnderruns;
    PspAudioOutput(){this(44100,"psp-audio",true);}
    PspAudioOutput(int rate,String threadName,boolean demanding){
        policy=new AudioBufferPolicy(rate,demanding);queue=policy.queue();
        worker=new Thread(this::run,threadName);worker.start();
    }
    boolean reusable(int rate,boolean demanding){
        return !closed&&!finished&&policy.rate==rate&&policy.demanding==demanding;
    }
    void active(boolean enabled){
        synchronized(gate){
            if(closed||finished||active==enabled)return;
            active=enabled;generation++;queue.clear();gate.notifyAll();
        }
    }
    void offer(short[] pcm,int count){
        synchronized(gate){if(active&&!closed&&!finished){queue.offer(pcm,count);gate.notifyAll();}}
    }
    String stats(){
        return available?"Audio FIFO "+queue.bufferedFrames()*1000/policy.rate+" ms · prefill "+queue.targetFrames()*1000/policy.rate+" ms · gaps "+queue.underruns()+" / "+deviceUnderruns+" · drop "+queue.droppedFrames()+" frames":"Audio unavailable";
    }
    private int epoch(){synchronized(gate){return generation;}}
    private void nap(long ms)throws InterruptedException{synchronized(gate){if(!closed)gate.wait(ms);}}
    private void run(){
        AudioTrack track=null;
        try{
            try{Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);}catch(RuntimeException ignored){}
            int min=AudioTrack.getMinBufferSize(policy.rate,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)return;
            track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(policy.rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(min,policy.track*4)).setTransferMode(AudioTrack.MODE_STREAM).build();
            if(track.getState()!=AudioTrack.STATE_INITIALIZED)return;
            if(Build.VERSION.SDK_INT>=31)track.setStartThresholdInFrames(Math.min(policy.track,track.getBufferSizeInFrames()));
            available=true;
            short[] block=new short[policy.block*2];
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
                // Validate generation before consuming PCM; never drain newly resumed PCM.
                synchronized(gate){
                    if(closed||!active||generation!=seen)continue;
                    if(offset==block.length){queue.read(block);offset=0;}
                }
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
            android.util.Log.w("OpenEmuAudio","Audio output stopped",e);
        }finally{
            synchronized(gate){available=false;finished=true;active=false;queue.clear();gate.notifyAll();}
            if(track!=null){try{track.pause();track.flush();}catch(RuntimeException ignored){}track.release();}
        }
    }
    /** UI callers request shutdown without joining or performing audio I/O. */
    @Override public void close(){
        synchronized(gate){closed=true;active=false;generation++;queue.clear();gate.notifyAll();}
    }
}
