package io.openemu.mobile;

/** Bounded stereo PCM FIFO. All sizes are shorts, not stereo frames.
 * A short fade bridges discontinuities; no gain above unity. */
final class PspPcmQueue {
    private static final int FADE_FRAMES=220;
    private final short[] ring;
    private final int prefill;
    private int head,size,lastL,lastR,fade,fromL,fromR;
    private boolean buffering=true,discontinuity;
    private long underruns,dropped;
    PspPcmQueue(int capacityFrames,int prefillFrames){
        if(capacityFrames<prefillFrames||prefillFrames<=0)throw new IllegalArgumentException();
        ring=new short[capacityFrames*2];prefill=prefillFrames*2;
    }
    synchronized void clear(){
        head=size=lastL=lastR=fade=fromL=fromR=0;buffering=true;discontinuity=false;
    }
    synchronized void offer(short[] input,int count){
        count=Math.min(input.length,count)&~1;if(count<=0)return;
        int offset=0;
        if(count>ring.length){offset=count-ring.length;count=ring.length;dropped+=offset/2;discontinuity=true;}
        int discard=Math.max(0,size+count-ring.length);
        if(discard>0){head=(head+discard)%ring.length;size-=discard;dropped+=discard/2;discontinuity=true;}
        int tail=(head+size)%ring.length,n=Math.min(count,ring.length-tail);
        System.arraycopy(input,offset,ring,tail,n);
        System.arraycopy(input,offset+n,ring,0,count-n);size+=count;
    }
    synchronized boolean primed(){return size>=prefill;}
    synchronized int bufferedFrames(){return size/2;}
    synchronized long underruns(){return underruns;}
    synchronized long droppedFrames(){return dropped;}
    private void startFade(int l,int r){fromL=l;fromR=r;fade=FADE_FRAMES;}
    private int mix(int from,int to){return (from*fade+to*(FADE_FRAMES-fade))/FADE_FRAMES;}
    synchronized void read(short[] output){
        int count=output.length&~1;
        if(buffering&&size>=prefill){buffering=false;startFade(0,0);}
        if(!buffering&&size<count){buffering=true;underruns++;startFade(lastL,lastR);}
        if(!buffering&&discontinuity){startFade(lastL,lastR);discontinuity=false;}
        for(int i=0;i<count;i+=2){
            int l=0,r=0;
            if(!buffering){l=ring[head];r=ring[(head+1)%ring.length];head=(head+2)%ring.length;size-=2;}
            if(fade>0){l=mix(fromL,l);r=mix(fromR,r);fade--;}
            output[i]=(short)l;output[i+1]=(short)r;lastL=l;lastR=r;
        }
    }
}
