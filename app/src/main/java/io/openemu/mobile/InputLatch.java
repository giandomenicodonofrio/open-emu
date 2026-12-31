package io.openemu.mobile;

/** One instance per player. Retains fast taps across frame boundaries. UI producer, optional native worker consumer. */
final class InputLatch {
    private int held;
    private final int minimumSamples;
    InputLatch(){this(1);}
    InputLatch(int minimumSamples){this.minimumSamples=Math.max(1,Math.min(2,minimumSamples));}
    private final int[] remaining=new int[12];
    synchronized void update(int mask){
        mask&=4095;
        int rising=mask&~held;
        for(int i=0;i<12;i++)if((rising&(1<<i))!=0)remaining[i]=minimumSamples;
        held=mask;
        // A newly held direction supersedes a released opposite direction.
        if((held&16)!=0&&(held&32)==0)remaining[5]=0;
        if((held&32)!=0&&(held&16)==0)remaining[4]=0;
        if((held&64)!=0&&(held&128)==0)remaining[7]=0;
        if((held&128)!=0&&(held&64)==0)remaining[6]=0;
    }
    synchronized int nextFrame(){
        int mask=held;
        for(int i=0;i<12;i++)if(remaining[i]>0){mask|=1<<i;remaining[i]--;}
        if((mask&48)==48)mask&=~48;
        if((mask&192)==192)mask&=~192;
        return mask;
    }
    synchronized void resetTo(int mask){held=mask&4095;java.util.Arrays.fill(remaining,0);}
    synchronized void reset(){resetTo(0);}
}
