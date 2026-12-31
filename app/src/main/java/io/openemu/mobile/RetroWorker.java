package io.openemu.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

/** One running session. Native frame calls never execute on the UI thread.
 * UI lifecycle must close this worker before changing or closing its core. */
final class RetroWorker implements AutoCloseable {
    private final EmulationCore core;
    private final Object coreGate;
    private final InputLatch input;
    private final PspAudioOutput audio;
    private final PerformanceTelemetry telemetry;
    private final String label;
    private final int speed;
    private final int[] pixels;
    private final short[] sound;
    private final Bitmap staging;
    private final Canvas destination;
    private final Paint copyPaint=new Paint();
    private final LatestFrame mailbox=new LatestFrame();
    private final AtomicBoolean renderQueued=new AtomicBoolean();
    private final Runnable requestRender;
    private final Thread thread;
    private volatile boolean stopping;
    private volatile String failure;
    private volatile int displayHz;
    RetroWorker(EmulationCore core,Object coreGate,InputLatch input,PspAudioOutput audio,
                PerformanceTelemetry telemetry,String label,int speed,int hz,Bitmap display,Runnable requestRender){
        this.core=core;this.coreGate=coreGate;this.input=input;this.audio=audio;this.telemetry=telemetry;
        this.label=label;this.speed=speed;displayHz=hz;this.requestRender=requestRender;
        pixels=new int[core.width()*core.height()];sound=new short[core.audioCount()];
        staging=Bitmap.createBitmap(core.width(),core.height(),Bitmap.Config.ARGB_8888);
        destination=new Canvas(display);
        copyPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
        thread=new Thread(this::run,"openemu-retro");
    }
    void start(){thread.start();}
    void refresh(int hz){displayHz=hz;}
    String failure(){return failure;}
    /** UI thread only; copy into UI-owned bitmap without waiting for producer. */
    void renderCallbackStarted(){renderQueued.set(false);}
    boolean present(){
        return !stopping&&mailbox.consume(()->destination.drawBitmap(staging,0,0,copyPaint));
    }
    private void run(){
        RetroFrameClock clock=new RetroFrameClock(core.framePeriod(),speed,System.nanoTime());
        long delivered=0;
        try{
            NdsCore ds=core instanceof NdsCore?(NdsCore)core:null;
            while(!stopping){
                long wait=clock.waitNs(System.nanoTime());
                if(wait>0){LockSupport.parkNanos(wait);continue;}
                synchronized(coreGate){
                    if(stopping)break;
                    int mask=input.nextFrame();
                    long start=System.nanoTime();telemetry.sampleInput(start);
                    if(!(ds==null?core.frame(mask,pixels,sound):ds.step(mask,sound)))throw new IllegalStateException("Core frame failed");
                    telemetry.step(core.framePeriod(),System.nanoTime()-start);
                    if(audio!=null&&speed==1)audio.offer(sound,core.audioProduced());
                    if(stopping)break;
                    mailbox.publish(()->{
                        if(ds==null)staging.setPixels(pixels,0,core.width(),0,0,core.width(),core.height());
                        else if(!ds.present(staging,pixels))throw new IllegalStateException("DS video transfer failed");
                    });
                }
                if(!stopping&&renderQueued.compareAndSet(false,true))requestRender.run();
                long count=mailbox.delivered();
                while(delivered<count){telemetry.output();delivered++;}
                long now=System.nanoTime();clock.stepped(now);
                if(telemetry.due(now))telemetry.update(now,label+" · "+speed+"x · "+displayHz+" Hz · worker resync "+clock.resyncs()+" / replaced "+mailbox.overwritten(),audio==null?"Audio muted / speed != 1x":audio.stats());
            }
        }catch(RuntimeException e){failure=e.getMessage()==null?"Emulation worker stopped":e.getMessage();}
        finally{if(!stopping&&renderQueued.compareAndSet(false,true))requestRender.run();}
    }
    /** Wait only for an in-flight native operation to finish. Worker never waits on UI. */
    @Override public void close(){
        stopping=true;LockSupport.unpark(thread);
        boolean interrupted=false;
        while(thread.isAlive())try{thread.join();}catch(InterruptedException e){interrupted=true;}
        staging.recycle();
        if(interrupted)Thread.currentThread().interrupt();
    }
}
