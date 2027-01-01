package io.openemu.mobile;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.net.URI;
import java.util.concurrent.*;

/** User-started foreground data-sync service. Sequential transfers survive the
 * catalog Activity closing; process death requires an explicit retry. */
public final class StoreDownloadService extends Service {
    private static final String CHANNEL="store_downloads";
    private static final int NOTIFICATION=7403;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static final Object DRAIN_LOCK=new Object(),ACTIVE_LOCK=new Object();
    private static volatile String activeId;
    private static volatile Thread activeThread;
    private volatile boolean destroyed;
    static void start(Context c){
        Intent i=new Intent(c,StoreDownloadService.class);
        if(Build.VERSION.SDK_INT>=26)c.startForegroundService(i);else c.startService(i);
    }
    static void interrupt(String id){
        synchronized(ACTIVE_LOCK){Thread t=activeThread;if(id.equals(activeId)&&t!=null)t.interrupt();}
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Store downloads",NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }
    private Notification notification(String title,String message,long bytes,long total){
        Notification.Builder b;
        if(Build.VERSION.SDK_INT>=26)b=new Notification.Builder(this,CHANNEL);else b=new Notification.Builder(this);
        Intent open=new Intent(this,StoreDownloadActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        b.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(title).setContentText(message)
            .setContentIntent(pi).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE);
        if(total>0)b.setProgress(100,(int)Math.min(100,bytes*100/total),false);else b.setProgress(0,0,true);
        return b.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        startForeground(NOTIFICATION,notification("Open Emu","Preparing download queue",0,-1));
        worker.execute(()->drain(startId));
        return START_NOT_STICKY;
    }
    private void drain(int startId){
        try{
            synchronized(DRAIN_LOCK){
                if(destroyed)return;
                StoreDownloadQueue.recover(getFilesDir());
                StoreDownloadQueue.Job j;
                while(!destroyed&&(j=StoreDownloadQueue.claim(getFilesDir()))!=null)runJob(j);
            }
        }catch(IOException ignored){
            // Queue remains on disk; UI reports parsing/storage errors directly.
        }finally{
            new Handler(Looper.getMainLooper()).post(()->{if(!destroyed)stopSelfResult(startId);});
        }
    }
    private void runJob(StoreDownloadQueue.Job job){
        synchronized(ACTIVE_LOCK){activeThread=Thread.currentThread();activeId=job.id;}
        try{
            if(destroyed||!StoreDownloadQueue.isRunning(getFilesDir(),job.id))return;
            URI requested=URI.create(job.url);String host=requested.getHost();
            if("coolrom.com".equalsIgnoreCase(host)||"www.coolrom.com".equalsIgnoreCase(host))CoolRomAccess.checkAllowed(job.url);
            if("romsgames.net".equalsIgnoreCase(host)||"www.romsgames.net".equalsIgnoreCase(host))
                throw new IOException("Direct ROMsGames file distribution is not verified; use an authorized source");
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Transfer interrupted");
            File dir=UniversalRomDownload.folder(getFilesDir(),job.platform);
            // Only the queue worker uses .part files. Discard abandoned partials;
            // HTTP Range continuation is intentionally not implemented.
            File[] stale=dir.listFiles((d,n)->n.startsWith("rom-")&&n.endsWith(".part")&&new File(d,n).isFile());
            if(stale!=null)for(File f:stale)f.delete();
            NotificationManager nm=getSystemService(NotificationManager.class);
            updateNotification(nm,notification("Open Emu",job.platform.label+" · Downloading",0,-1));
            final long[] last={0};
            File file=UniversalRomDownload.download(job.platform,job.url,job.sha,dir,(n,total)->{
                long now=SystemClock.elapsedRealtime();
                if(now-last[0]<1500&&n!=total)return;
                last[0]=now;
                try{StoreDownloadQueue.progress(getFilesDir(),job.id,n,total);}
                catch(IOException e){Thread.currentThread().interrupt();return;}
                updateNotification(nm,notification("Open Emu",job.platform.label+" · "+(n/1048576)+" MiB",n,total));
            });
            String message="Verified file ready for library import";
            try{writeTitle(file,job.title);}catch(IOException e){message="Verified file ready; title could not be saved";}
            StoreDownloadQueue.finish(getFilesDir(),job.id,StoreDownloadQueue.State.VERIFIED,file.length(),message);
        }catch(Exception e){
            String detail=e instanceof InterruptedIOException?"Transfer interrupted; retry from the beginning":"Transfer failed; verify source, checksum and storage";
            try{StoreDownloadQueue.finish(getFilesDir(),job.id,
                destroyed||Thread.currentThread().isInterrupted()?StoreDownloadQueue.State.INTERRUPTED:StoreDownloadQueue.State.FAILED,0,detail);}
            catch(IOException ignored){}
        }finally{synchronized(ACTIVE_LOCK){activeId=null;activeThread=null;Thread.interrupted();}}
    }
    private void updateNotification(NotificationManager nm,Notification n){
        if(!destroyed&&(Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED))nm.notify(NOTIFICATION,n);
    }
    private static void writeTitle(File file,String title)throws IOException{
        File dir=file.getParentFile(),tmp=File.createTempFile("title-",".tmp",dir);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(title.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}
            if(!tmp.renameTo(new File(dir,file.getName()+".title")))throw new IOException("Cannot save title");
        }finally{if(tmp.exists())tmp.delete();}
    }
    @Override public void onDestroy(){
        destroyed=true;worker.shutdownNow();
        if(Build.VERSION.SDK_INT>=24)stopForeground(STOP_FOREGROUND_REMOVE);else stopForeground(true);
        super.onDestroy();
    }
}
