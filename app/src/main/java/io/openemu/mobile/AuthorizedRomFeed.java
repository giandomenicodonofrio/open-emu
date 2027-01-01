package io.openemu.mobile;

import java.io.*;
import java.util.*;

/** UTF-8 TSV feed supplied by an authorized publisher or the user.
 * The application does not assert that a third party owns distribution rights. */
final class AuthorizedRomFeed {
    static final int MAX_BYTES=256*1024,MAX_ENTRIES=500;
    static final String HEADER="openemu-rom-feed-v1";
    static final class Entry {
        final String title,url,sha,license;
        final StorePlatform platform;
        Entry(String title,String url,String sha,String license,StorePlatform platform){this.title=title;this.url=url;this.sha=sha;this.license=license;this.platform=platform;}
    }
    static String read(InputStream in)throws IOException{
        if(in==null)throw new IOException("Cannot open feed");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];int n;
        while((n=in.read(buffer))!=-1){
            if(n>MAX_BYTES-out.size())throw new IOException("Feed too large");
            out.write(buffer,0,n);
        }
        return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
    }
    static List<Entry> parse(String text)throws IOException{
        if(text==null||text.length()>MAX_BYTES)throw new IOException("Invalid feed size");
        String[] lines=text.split("\\r?\\n",-1);
        if(lines.length==0||!HEADER.equals(lines[0]))throw new IOException("Unknown feed format");
        LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
        for(int i=1;i<lines.length;i++){
            if(lines[i].trim().isEmpty())continue;
            String[] f=lines[i].split("\\t",-1);
            if(f.length!=5||f[0].trim().isEmpty()||f[0].length()>180||
                f[3].length()!=64||f[4].trim().isEmpty()||f[4].length()>240||
                f[0].matches(".*[\\p{Cntrl}].*")||f[4].matches(".*[\\p{Cntrl}].*"))
                throw new IOException("Invalid feed row "+(i+1));
            StorePlatform platform;
            try{platform=StorePlatform.valueOf(f[1]);}catch(IllegalArgumentException ex){throw new IOException("Invalid feed console at row "+(i+1));}
            String ext=UniversalRomDownload.validate(platform,f[2],f[3]);
            String sha=f[3].toLowerCase(Locale.ROOT);
            String key=platform.name()+":"+sha+"."+ext;
            if(entries.size()>=MAX_ENTRIES&&!entries.containsKey(key))throw new IOException("Too many feed entries");
            if(!entries.containsKey(key))entries.put(key,new Entry(f[0],f[2],sha,f[4],platform));
        }
        return new ArrayList<>(entries.values());
    }
    /** Explicitly configured publisher endpoint, never auto-discovered. */
    static String fetch(String url)throws IOException{
        java.net.URI uri;
        try{uri=java.net.URI.create(url);}catch(IllegalArgumentException e){throw new IOException("Invalid feed URL",e);}
        if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||
            uri.getFragment()!=null||(uri.getPort()!=-1&&uri.getPort()!=443))throw new IOException("HTTPS feed URL required");
        javax.net.ssl.HttpsURLConnection conn=(javax.net.ssl.HttpsURLConnection)uri.toURL().openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(20000);
            conn.setRequestProperty("Accept-Encoding","identity");
            if(conn.getResponseCode()!=200)throw new IOException("Feed HTTP "+conn.getResponseCode()+" (no redirects)");
            try(InputStream in=conn.getInputStream()){return read(in);}
        }finally{conn.disconnect();}
    }
    static void persist(File file,String value)throws IOException{
        parse(value);
        if(value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>MAX_BYTES)throw new IOException("Feed too large");
        File tmp=File.createTempFile("feed-",".tmp",file.getParentFile());
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();
            }
            if(!tmp.renameTo(file))throw new IOException("Cannot save catalog");
        }finally{if(tmp.exists())tmp.delete();}
    }
}
