package io.openemu.mobile;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

/** One explicitly authorized HTTPS file, verified against an independently
 * supplied SHA-256. No redirects, cookies, HTML or site extraction.
 * Platform-specific verification is provided by the caller. */
final class AuthorizedRomDownload {
    static final long LIMIT=9L*1024*1024*1024, RESERVE=64L*1024*1024;
    interface Progress { void bytes(long count,long expected); }
    static String validate(String url,String sha)throws IOException {
        URI u;
        try{u=URI.create(url);}catch(IllegalArgumentException e){throw new IOException("Invalid URL",e);}
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null
            ||u.getFragment()!=null||(u.getPort()!=-1&&u.getPort()!=443))throw new IOException("Direct HTTPS URL required");
        String path=u.getPath().toLowerCase(Locale.ROOT);
        String ext=path.endsWith(".iso")?"iso":path.endsWith(".chd")?"chd":null;
        if(ext==null)throw new IOException("Only direct .iso or .chd files supported");
        if(sha==null||!sha.matches("[0-9a-fA-F]{64}"))throw new IOException("Expected SHA-256 required");
        return ext;
    }
    static File download(String url,String sha,File dir,Progress progress)throws IOException {
        String ext=validate(url,sha);
        return transfer(url,sha,dir,ext,LIMIT,f->verifyHeader(f,ext),progress);
    }
    interface Verifier { void verify(File file)throws IOException; }
    static File transfer(String url,String sha,File dir,String ext,long limit,Verifier verifier,Progress progress)throws IOException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Download cancelled");
        sha=sha.toLowerCase(Locale.ROOT);
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Cannot create download directory");
        File target=new File(dir,sha+"."+ext);
        if(target.isFile()&&target.length()>0&&target.length()<=limit&&hash(target).equals(sha)){verifier.verify(target);return target;}
        File tmp=File.createTempFile("rom-",".part",dir);
        HttpsURLConnection conn=null;
        try{
            conn=(HttpsURLConnection)new URL(url).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);conn.setReadTimeout(20000);
            conn.setRequestProperty("Accept-Encoding","identity");
            conn.setRequestProperty("User-Agent","OpenEmu/ROM-Download");
            if(conn.getResponseCode()!=200)throw new IOException("Download HTTP "+conn.getResponseCode()+" (redirects are not followed)");
            String mime=conn.getContentType();
            if(mime!=null&&(mime.toLowerCase(Locale.ROOT).startsWith("text/")||mime.toLowerCase(Locale.ROOT).contains("html")))
                throw new IOException("Server returned a document, not a ROM file");
            String encoding=conn.getContentEncoding();
            if(encoding!=null&&!encoding.equalsIgnoreCase("identity"))throw new IOException("Unexpected transfer encoding");
            long expected=-1;
            String len=conn.getHeaderField("Content-Length");
            if(len!=null)try{expected=Long.parseLong(len);if(expected<0)throw new NumberFormatException();}catch(NumberFormatException e){throw new IOException("Invalid content length");}
            if(expected==0||expected>limit||expected>dir.getUsableSpace()-RESERVE)throw new IOException("File too large or insufficient space");
            MessageDigest digest=digest();
            long count=0,last=0;
            try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[128*1024];int n;
                while((n=in.read(b))!=-1){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Download cancelled");
                    if(n==0)continue;
                    if(n>limit-count||dir.getUsableSpace()<RESERVE+n)throw new IOException("Download limit or storage reserve reached");
                    out.write(b,0,n);digest.update(b,0,n);count+=n;
                    if(count-last>=4*1024*1024){progress.bytes(count,expected);last=count;}
                }
                out.getFD().sync();
            }
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Download cancelled");
            if(expected>=0&&count!=expected)throw new IOException("Incomplete download");
            if(!hex(digest.digest()).equals(sha))throw new IOException("SHA-256 mismatch");
            verifier.verify(tmp);
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Download cancelled");
            if(!tmp.renameTo(target))throw new IOException("Cannot commit verified download");
            progress.bytes(count,count);
            return target;
        }finally{
            if(conn!=null)conn.disconnect();
            if(tmp.exists())tmp.delete();
        }
    }
    static void verifyHeader(File file,String ext)throws IOException {
        try(RandomAccessFile r=new RandomAccessFile(file,"r")){
            byte[] b;
            if(ext.equals("chd")){
                if(r.length()<124)throw new IOException("Truncated CHD");
                b=new byte[8];r.readFully(b);
                if(!"MComprHD".equals(new String(b,"US-ASCII")))throw new IOException("Invalid CHD signature");
                int header=r.readInt(),version=r.readInt();
                if(version!=5||header!=124)throw new IOException("Only CHD v5 supported");
            }else if(ext.equals("iso")){
                if(r.length()<32775||r.length()%2048!=0)throw new IOException("Invalid ISO length");
                r.seek(16L*2048);int type=r.readUnsignedByte();
                b=new byte[5];r.readFully(b);
                if(type!=1||!"CD001".equals(new String(b,"US-ASCII"))||r.readUnsignedByte()!=1)
                    throw new IOException("Missing ISO9660 primary volume descriptor");
            }else throw new IOException("Unsupported format");
        }
    }
    static String hash(File f)throws IOException{
        MessageDigest d=digest();
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[128*1024];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Verification cancelled");d.update(b,0,n);}}
        return hex(d.digest());
    }
    private static MessageDigest digest(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder(64);for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
}
