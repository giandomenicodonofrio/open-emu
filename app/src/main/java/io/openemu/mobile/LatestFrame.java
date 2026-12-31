package io.openemu.mobile;

import java.util.concurrent.locks.ReentrantLock;

/** Single-slot mailbox. Producer may overwrite stale frames; UI never waits. */
final class LatestFrame {
    private final ReentrantLock lock=new ReentrantLock();
    private boolean pending;
    private long overwritten,delivered;
    void publish(Runnable write){
        lock.lock();
        try{
            write.run();
            if(pending)overwritten++;
            pending=true;
        }finally{lock.unlock();}
    }
    boolean consume(Runnable read){
        if(!lock.tryLock())return false;
        try{
            if(!pending)return false;
            read.run();pending=false;delivered++;return true;
        }finally{lock.unlock();}
    }
    long overwritten(){lock.lock();try{return overwritten;}finally{lock.unlock();}}
    long delivered(){lock.lock();try{return delivered;}finally{lock.unlock();}}
}
