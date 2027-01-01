package io.openemu.mobile;

import java.io.*;
import java.nio.file.Files;
import java.util.*;

public final class StoreDownloadQueueSmoke {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("store-queue").toFile();
        String hash="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        try{
            StoreDownloadQueue.Job a=StoreDownloadQueue.enqueue(root,StorePlatform.GBA,"Demo","https://example.org/demo.gba",hash);
            StoreDownloadQueue.Job b=StoreDownloadQueue.enqueue(root,StorePlatform.PS2,"Disc","https://example.org/disc.iso",hash);
            check(StoreDownloadQueue.enqueue(root,StorePlatform.GBA,"Duplicate","https://example.org/demo.gba",hash).id.equals(a.id));
            check(StoreDownloadQueue.list(root).size()==2);
            check(StoreDownloadQueue.claim(root).id.equals(a.id));
            StoreDownloadQueue.progress(root,a.id,12,100);
            try{StoreDownloadQueue.progress(root,a.id,101,100);throw new AssertionError();}catch(IOException expected){}
            check(StoreDownloadQueue.list(root).get(0).bytes==12);
            StoreDownloadQueue.recover(root);
            check(StoreDownloadQueue.list(root).get(0).state==StoreDownloadQueue.State.INTERRUPTED);
            StoreDownloadQueue.retry(root,a.id);
            check(StoreDownloadQueue.claim(root).id.equals(a.id));
            StoreDownloadQueue.cancel(root,a.id);
            StoreDownloadQueue.finish(root,a.id,StoreDownloadQueue.State.VERIFIED,100,"late completion");
            check(StoreDownloadQueue.list(root).get(0).state==StoreDownloadQueue.State.CANCELLED);
            check(StoreDownloadQueue.claim(root).id.equals(b.id));
            StoreDownloadQueue.finish(root,b.id,StoreDownloadQueue.State.VERIFIED,100,"Verified");
            check(StoreDownloadQueue.claim(root)==null);
            StoreDownloadQueue.clearFinished(root);
            check(StoreDownloadQueue.list(root).isEmpty());
            System.out.println("Store persistent queue fixture passed");
        }finally{File[] files=root.listFiles();if(files!=null)for(File f:files)f.delete();root.delete();}
    }
}
