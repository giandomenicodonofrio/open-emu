package io.openemu.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.URI;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Private bounded artwork cache. Network access is explicit and policy-gated;
 * list screens only decode cached thumbnails. All calls are worker-side. */
final class StoreArtworkCache {
    private static final Object LOCK=new Object(),FETCH_LOCK=new Object();
    private static File folder(Context context){return new File(context.getCacheDir(),"store-artwork-v1");}
    private static File target(Context context,String url){return new File(folder(context),StoreArtworkPolicy.key(url)+StoreArtworkPolicy.suffix(url));}
    static Bitmap cached(Context context,String provider,String url,int max){
        if(!StoreArtworkPolicy.accepts(provider,url))return null;
        synchronized(LOCK){
            File f=target(context,url);
            if(!f.isFile()||f.length()<=0||f.length()>StoreArtworkPolicy.MAX_BYTES)return null;
            Bitmap image=decode(f,max,StoreArtworkPolicy.mime(url));
            if(image==null)f.delete();else f.setLastModified(System.currentTimeMillis());
            return image;
        }
    }
    private static Bitmap decode(File file,int max,String mime){
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if(!StoreArtworkPolicy.dimensions(opts.outWidth,opts.outHeight)||!mime.equals(opts.outMimeType))return null;
        int limit=Math.max(64,Math.min(512,max)),sample=1;
        while(Math.max(opts.outWidth,opts.outHeight)/sample>limit)sample*=2;
        opts.inJustDecodeBounds=false;opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
    }
    private static HttpsURLConnection connect(URI uri,String type)throws IOException{
        HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent","OpenEmu/ROM-Catalog");
        c.setRequestProperty("Accept-Encoding","identity");c.setRequestProperty("Accept",type);
        return c;
    }
    private static void response(HttpsURLConnection c,String type)throws IOException{
        int code=c.getResponseCode();
        String mime=c.getContentType(),encoding=c.getContentEncoding();
        if(code!=200||mime==null||!mime.toLowerCase(Locale.ROOT).split(";",2)[0].trim().equals(type)||
            (encoding!=null&&!encoding.equalsIgnoreCase("identity")))throw new IOException("Artwork request unavailable");
    }
    static Bitmap fetch(Context context,String provider,String url)throws IOException{
        if(!StoreArtworkPolicy.accepts(provider,url))throw new IOException("Artwork source not verified");
        synchronized(FETCH_LOCK){
            Bitmap existing=cached(context,provider,url,512);if(existing!=null)return existing;
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
            URI u=URI.create(url);
            HttpsURLConnection robots=connect(URI.create("https://"+StoreArtworkPolicy.HOST+"/robots.txt"),"text/plain");
            try{
                response(robots,"text/plain");
                try(InputStream in=robots.getInputStream()){
                    if(!CoolRomAccess.allowed(CoolRomProvider.read(in),u.getRawPath()))throw new IOException("Artwork access not permitted");
                }
            }finally{robots.disconnect();}
            File dir=folder(context);
            if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Artwork cache unavailable");
            File[] abandoned=dir.listFiles((d,n)->n.startsWith("cover-")&&n.endsWith(".tmp"));
            if(abandoned!=null)for(File f:abandoned)if(f.isFile())f.delete();
            File tmp=File.createTempFile("cover-",".tmp",dir);
            HttpsURLConnection c=null;
            Bitmap image=null;
            try{
                String mime=StoreArtworkPolicy.mime(url);
                c=connect(u,mime);response(c,mime);
                long total=0;
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){
                    byte[] b=new byte[16384];int n;
                    while((n=in.read(b))!=-1){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
                        total+=n;if(total>StoreArtworkPolicy.MAX_BYTES)throw new IOException("Artwork exceeds size limit");out.write(b,0,n);
                    }
                    out.getFD().sync();
                }
                image=decode(tmp,512,mime);if(image==null)throw new IOException("Invalid artwork image");
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
                synchronized(LOCK){
                    File dest=target(context,url);
                    if(!tmp.renameTo(dest))throw new IOException("Cannot cache artwork");
                    trim(dir,dest);
                }
                Bitmap result=image;image=null;return result;
            }finally{if(c!=null)c.disconnect();if(image!=null)image.recycle();if(tmp.exists())tmp.delete();}
        }
    }
    private static void trim(File dir,File keep){
        File[] files=dir.listFiles((d,n)->n.matches("[0-9a-f]{64}\\.(jpg|png)"));
        if(files==null)return;
        long bytes=0;int count=files.length;for(File f:files)bytes+=f.length();
        Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
        for(File f:files){
            if(count<=StoreArtworkPolicy.MAX_FILES&&bytes<=StoreArtworkPolicy.MAX_CACHE)break;
            if(f.equals(keep))continue;
            long length=f.length();if(f.delete()){count--;bytes-=length;}
        }
    }
}
