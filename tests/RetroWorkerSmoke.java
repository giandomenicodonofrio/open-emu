package io.openemu.mobile;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
public final class RetroWorkerSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        for(long period:new long[]{16742706,16715116,16639260,20000000})for(int speed:new int[]{1,2,3}){
            long start=1000000000L,step=period/speed;
            RetroFrameClock clock=new RetroFrameClock(period,speed,start);
            for(int i=0;i<10000;i++){long t=start+i*step;check(clock.due(t)&&clock.waitNs(t)==0,"deadline");clock.stepped(t);check(clock.waitNs(t)==step,"next deadline");}
            check(clock.resyncs()==0,"stable");
            long late=start+10000*step+5000000000L;clock.stepped(late);
            check(clock.resyncs()==1&&clock.waitNs(late)==step,"stall rebase");
        }
        LatestFrame slot=new LatestFrame();int[] data={0},read={0};
        check(!slot.consume(()->{}),"empty");
        slot.publish(()->data[0]=1);slot.publish(()->data[0]=2);
        check(slot.consume(()->read[0]=data[0])&&read[0]==2&&slot.overwritten()==1&&slot.delivered()==1,"latest only");
        check(!slot.consume(()->{}),"no duplicate");
        CountDownLatch locked=new CountDownLatch(1),release=new CountDownLatch(1);
        Thread writer=new Thread(()->slot.publish(()->{locked.countDown();try{release.await();}catch(InterruptedException e){throw new AssertionError(e);}data[0]=3;}));
        writer.start();check(locked.await(2,TimeUnit.SECONDS),"writer entered");
        try{check(!slot.consume(()->{}),"UI does not wait on writer");}finally{release.countDown();}
        writer.join();check(slot.consume(()->read[0]=data[0])&&read[0]==3,"complete frame");
        System.out.println("Retro clock and latest-frame mailbox passed");
    }
}
