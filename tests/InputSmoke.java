package io.openemu.mobile;
public final class InputSmoke {
    static void eq(int got,int want){if(got!=want)throw new AssertionError(got+" != "+want);}
    public static void main(String[] args){
        InputLatch l=new InputLatch();
        l.update(1);l.update(0);eq(l.nextFrame(),1);eq(l.nextFrame(),0);
        l.update(64|2);eq(l.nextFrame(),66);eq(l.nextFrame(),66);eq(l.nextFrame(),66);
        l.update(0);eq(l.nextFrame(),0);
        l.update(16);l.update(32);eq(l.nextFrame(),32);
        l.update(48);eq(l.nextFrame(),0);
        l.reset();eq(l.nextFrame(),0);
        l.update(8);l.reset();eq(l.nextFrame(),0);
        l.update(256|512);l.update(0);eq(l.nextFrame(),768);eq(l.nextFrame(),0);
        l.update(1024|2048);l.update(0);eq(l.nextFrame(),3072);eq(l.nextFrame(),0);
        l.update(1);l.resetTo(512);eq(l.nextFrame(),512);eq(l.nextFrame(),512);l.update(0);eq(l.nextFrame(),0);
        Thread producer=new Thread(()->{l.update(2);l.update(0);});
        producer.start();try{producer.join();}catch(InterruptedException e){throw new AssertionError(e);}
        eq(l.nextFrame(),2);eq(l.nextFrame(),0);
        l.update(16|32);eq(l.nextFrame(),0);l.reset();
        l.update(1);eq(l.nextFrame(),1);l.update(0);eq(l.nextFrame(),0);
        l.update(2);l.update(0);l.update(1);eq(l.nextFrame(),3);eq(l.nextFrame(),1);l.reset();
        InputLatch psp=new InputLatch(2);psp.update(1);psp.update(0);eq(psp.nextFrame(),1);eq(psp.nextFrame(),1);eq(psp.nextFrame(),0);
        psp.update(2);eq(psp.nextFrame(),2);psp.update(0);eq(psp.nextFrame(),2);eq(psp.nextFrame(),0);
        psp.update(16);psp.update(32);eq(psp.nextFrame(),32);psp.reset();eq(psp.nextFrame(),0);
        System.out.println("Input latch tests passed");
    }
}
