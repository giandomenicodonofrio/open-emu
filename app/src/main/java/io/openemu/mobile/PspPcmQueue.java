package io.openemu.mobile;

/** Bounded stereo PCM FIFO. All sizes are shorts, not stereo frames.
 * A short fade bridges discontinuities; no gain above unity. */
final class PspPcmQueue {
    private static final int STABLE_BLOCKS=500;
    private final short[] ring;
    private final int basePrefill,maxPrefill,step,fadeFrames;
    private int prefill,stableBlocks;
    private int head,size,lastL,lastR,fade,fromL,fromR;
    private boolean buffering=true,discontinuity;
    private long underruns,dropped;
    PspPcmQueue(int capacityFrames,int prefillFrames){this(capacityFrames,prefillFrames,prefillFrames,0,220);}
    PspPcmQueue(int capacityFrames,int prefillFrames,int maxPrefillFrames,int stepFrames,int fadeFrames){
        if(capacityFrames<maxPrefillFrames||maxPrefillFrames<prefillFrames||prefillFrames<=0||stepFrames<0||fadeFrames<=0)throw new IllegalArgumentException();
        ring=new short[capacityFrames*2];basePrefill=prefillFrames*2;prefill=basePrefill;
        maxPrefill=maxPrefillFrames*2;step=stepFrames*2;this.fadeFrames=fadeFrames;
    }
    synchronized void clear(){
        head=size=lastL=lastR=fade=fromL=fromR=stableBlocks=0;prefill=basePrefill;buffering=true;discontinuity=false;
    }
    synchronized void offer(short[] input,int count){
        count=Math.min(input.length,count)&~1;if(count<=0)return;
        int offset=0;
        if(count>ring.length){offset=count-ring.length;count=ring.length;dropped+=offset/2;discontinuity=true;stableBlocks=0;}
        int discard=Math.max(0,size+count-ring.length);
        if(discard>0){head=(head+discard)%ring.length;size-=discard;dropped+=discard/2;discontinuity=true;stableBlocks=0;}
        int tail=(head+size)%ring.length,n=Math.min(count,ring.length-tail);
        System.arraycopy(input,offset,ring,tail,n);
        System.arraycopy(input,offset+n,ring,0,count-n);size+=count;
    }
    synchronized boolean primed(){return size>=prefill;}
    synchronized int bufferedFrames(){return size/2;}
    synchronized int targetFrames(){return prefill/2;}
    synchronized long underruns(){return underruns;}
    synchronized long droppedFrames(){return dropped;}
    private void startFade(int l,int r){fromL=l;fromR=r;fade=fadeFrames;}
    private int mix(int from,int to){return (from*fade+to*(fadeFrames-fade))/fadeFrames;}
    synchronized void read(short[] output){
        int count=output.length&~1;
        if(buffering&&size>=prefill){buffering=false;startFade(0,0);}
        if(!buffering&&size<count){buffering=true;underruns++;stableBlocks=0;prefill=Math.min(maxPrefill,prefill+step);startFade(lastL,lastR);}
        if(!buffering&&discontinuity){startFade(lastL,lastR);discontinuity=false;stableBlocks=0;}
        else if(!buffering&&++stableBlocks>=STABLE_BLOCKS){prefill=Math.max(basePrefill,prefill-step);stableBlocks=0;}
        for(int i=0;i<count;i+=2){
            int l=0,r=0;
            if(!buffering){l=ring[head];r=ring[(head+1)%ring.length];head=(head+2)%ring.length;size-=2;}
            if(fade>0){l=mix(fromL,l);r=mix(fromR,r);fade--;}
            output[i]=(short)l;output[i+1]=(short)r;lastL=l;lastR=r;
        }
    }
}
