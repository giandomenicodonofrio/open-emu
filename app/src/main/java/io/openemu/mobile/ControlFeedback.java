package io.openemu.mobile;

/** Short visual acknowledgement independent of the actual emulation input mask. */
final class ControlFeedback {
    static final int FLASH_MS=75;
    private final long[] until=new long[12];
    boolean press(int previous,int next,long now){
        int added=next&~previous&0xfff;
        for(int i=0;i<until.length;i++)if((added&(1<<i))!=0)until[i]=now+FLASH_MS;
        return added!=0;
    }
    int visual(int held,long now){
        int mask=held;
        for(int i=0;i<until.length;i++)if(now<until[i])mask|=1<<i;
        return mask;
    }
    void clear(){java.util.Arrays.fill(until,0);}
}
