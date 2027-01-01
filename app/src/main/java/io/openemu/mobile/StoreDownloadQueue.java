package io.openemu.mobile;

import java.io.*;
import java.util.*;

/** Private bounded persistent queue. One worker, explicit retry after interruption.
 * All mutations share a process-wide lock; no URLs are exposed in notifications. */
final class StoreDownloadQueue {
    enum State {QUEUED,RUNNING,VERIFIED,FAILED,CANCELLED,INTERRUPTED}
    static final int MAX_JOBS=64;
    static final class Job {
        final String id,title,url,sha,ext,message;
        final StorePlatform platform;
        final State state;
        final long bytes,total;
        Job(String id,String title,String url,String sha,String ext,StorePlatform platform,State state,long bytes,long total,String message){
            this.id=id;this.title=title;this.url=url;this.sha=sha;this.ext=ext;this.platform=platform;this.state=state;
            this.bytes=bytes;this.total=total;this.message=message;
        }
        Job with(State next,long count,long expected,String detail){return new Job(id,title,url,sha,ext,platform,next,count,expected,detail);}
        boolean active(){return state==State.QUEUED||state==State.RUNNING;}
    }
    private static File file(File root){return new File(root,"store-download-queue.properties");}
    private static String safeTitle(String value){
        String s=value==null?"":value.replaceAll("[\\p{Cntrl}]"," ").trim();
        if(s.isEmpty())return "ROM download";
        return s.length()>180?s.substring(0,180):s;
    }
    static synchronized List<Job> list(File root)throws IOException{
        File f=file(root);if(!f.exists())return new ArrayList<>();
        if(!f.isFile()||f.length()>1024*1024)throw new IOException("Invalid download queue file");
        Properties props=new Properties();
        try(InputStream in=new FileInputStream(f)){props.load(in);}
        catch(IllegalArgumentException ex){throw new IOException("Invalid queue encoding",ex);}
        try{
            int n=Integer.parseInt(props.getProperty("count","0"));
            if(n<0||n>MAX_JOBS)throw new IllegalArgumentException("count");
            List<Job> jobs=new ArrayList<>();Set<String> ids=new HashSet<>();
            for(int i=0;i<n;i++){
                String k=i+".",id=props.getProperty(k+"id"),title=props.getProperty(k+"title"),url=props.getProperty(k+"url"),
                    sha=props.getProperty(k+"sha"),message=props.getProperty(k+"message","");
                StorePlatform platform=StorePlatform.valueOf(props.getProperty(k+"platform"));
                State state=State.valueOf(props.getProperty(k+"state"));
                if(id==null||!id.matches("[0-9a-f-]{36}")||!ids.add(id)||title==null||url==null||url.length()>4096||
                    sha==null||message.length()>512)throw new IllegalArgumentException("job");
                String ext=UniversalRomDownload.validate(platform,url,sha);
                long bytes=Long.parseLong(props.getProperty(k+"bytes")),total=Long.parseLong(props.getProperty(k+"total"));
                if(bytes<0||total< -1||bytes>UniversalRomDownload.limit(platform,ext)||
                    total>UniversalRomDownload.limit(platform,ext)||(total>=0&&bytes>total))throw new IllegalArgumentException("progress");
                jobs.add(new Job(id,safeTitle(title),url,sha,ext,platform,state,bytes,total,message));
            }
            return jobs;
        }catch(IllegalArgumentException|NullPointerException e){throw new IOException("Invalid download queue",e);}
    }
    private static void save(File root,List<Job> jobs)throws IOException{
        Properties p=new Properties();p.setProperty("count",Integer.toString(jobs.size()));
        for(int i=0;i<jobs.size();i++){
            Job j=jobs.get(i);String k=i+".";
            p.setProperty(k+"id",j.id);p.setProperty(k+"title",j.title);p.setProperty(k+"url",j.url);
            p.setProperty(k+"sha",j.sha);p.setProperty(k+"platform",j.platform.name());p.setProperty(k+"state",j.state.name());
            p.setProperty(k+"bytes",Long.toString(j.bytes));p.setProperty(k+"total",Long.toString(j.total));p.setProperty(k+"message",j.message);
        }
        File tmp=File.createTempFile("queue-",".tmp",root);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){p.store(out,"Open Emu private download queue");out.getFD().sync();}
            if(!tmp.renameTo(file(root)))throw new IOException("Cannot persist download queue");
        }finally{if(tmp.exists())tmp.delete();}
    }
    static synchronized Job enqueue(File root,StorePlatform platform,String title,String url,String sha)throws IOException{
        if(url==null||url.length()>4096)throw new IOException("URL too long");
        String ext=UniversalRomDownload.validate(platform,url,sha);sha=sha.toLowerCase(Locale.ROOT);
        List<Job> jobs=list(root);
        for(Job j:jobs)if(j.platform==platform&&j.sha.equals(sha)&&j.ext.equals(ext)&&j.active())return j;
        if(jobs.size()>=MAX_JOBS)throw new IOException("Queue full; clear finished jobs first");
        Job j=new Job(UUID.randomUUID().toString(),safeTitle(title),url,sha,ext,platform,State.QUEUED,0,-1,"");
        jobs.add(j);save(root,jobs);return j;
    }
    static synchronized void recover(File root)throws IOException{
        List<Job> jobs=list(root);boolean changed=false;
        for(int i=0;i<jobs.size();i++){
            Job j=jobs.get(i);
            if(j.state==State.RUNNING){jobs.set(i,j.with(State.INTERRUPTED,j.bytes,j.total,"Transfer interrupted; retry from the beginning"));changed=true;}
        }
        if(changed)save(root,jobs);
    }
    static synchronized Job claim(File root)throws IOException{
        List<Job> jobs=list(root);
        for(int i=0;i<jobs.size();i++){
            Job j=jobs.get(i);if(j.state!=State.QUEUED)continue;
            Job running=j.with(State.RUNNING,0,-1,"");jobs.set(i,running);save(root,jobs);return running;
        }
        return null;
    }
    static synchronized boolean isRunning(File root,String id)throws IOException{
        for(Job j:list(root))if(j.id.equals(id))return j.state==State.RUNNING;
        return false;
    }
    static synchronized void progress(File root,String id,long bytes,long total)throws IOException{
        List<Job> jobs=list(root);
        for(int i=0;i<jobs.size();i++){
            Job j=jobs.get(i);if(!j.id.equals(id)||j.state!=State.RUNNING)continue;
            if(bytes<0||total< -1||bytes>UniversalRomDownload.limit(j.platform,j.ext)||
                total>UniversalRomDownload.limit(j.platform,j.ext)||(total>=0&&bytes>total))throw new IOException("Invalid download progress");
            jobs.set(i,j.with(State.RUNNING,bytes,total,""));save(root,jobs);return;
        }
    }
    static synchronized void finish(File root,String id,State state,long bytes,String message)throws IOException{
        if(state!=State.VERIFIED&&state!=State.FAILED&&state!=State.INTERRUPTED)throw new IllegalArgumentException("terminal state");
        if(message==null||message.length()>512)throw new IOException("Invalid queue message");
        List<Job> jobs=list(root);
        for(int i=0;i<jobs.size();i++){
            Job j=jobs.get(i);if(!j.id.equals(id)||j.state!=State.RUNNING)continue;
            if(state==State.VERIFIED&&(bytes<=0||bytes>UniversalRomDownload.limit(j.platform,j.ext)))throw new IOException("Invalid verified size");
            jobs.set(i,j.with(state,state==State.VERIFIED?bytes:j.bytes,state==State.VERIFIED?bytes:j.total,message));
            save(root,jobs);return;
        }
    }
    static synchronized void cancel(File root,String id)throws IOException{
        List<Job> jobs=list(root);
        for(int i=0;i<jobs.size();i++){
            Job j=jobs.get(i);if(j.id.equals(id)&&j.active()){
                jobs.set(i,j.with(State.CANCELLED,j.bytes,j.total,"Cancelled"));save(root,jobs);return;
            }
        }
    }
    static synchronized void retry(File root,String id)throws IOException{
        List<Job> jobs=list(root);
        for(int i=0;i<jobs.size();i++){
            Job j=jobs.get(i);if(!j.id.equals(id))continue;
            if(j.state!=State.FAILED&&j.state!=State.CANCELLED&&j.state!=State.INTERRUPTED)return;
            for(Job other:jobs)if(other.active()&&other.platform==j.platform&&other.sha.equals(j.sha)&&other.ext.equals(j.ext))
                throw new IOException("Equivalent download already queued");
            jobs.set(i,j.with(State.QUEUED,0,-1,""));save(root,jobs);return;
        }
    }
    static synchronized void clearFinished(File root)throws IOException{
        List<Job> jobs=list(root);Iterator<Job> it=jobs.iterator();
        while(it.hasNext())if(!it.next().active())it.remove();
        save(root,jobs);
    }
}
