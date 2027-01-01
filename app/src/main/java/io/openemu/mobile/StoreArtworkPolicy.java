package io.openemu.mobile;

import java.net.URI;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Exact image origin/path shape observed in the supplied GBA catalog.
 * No general-purpose URL fetching, redirects, query strings or credentials. */
final class StoreArtworkPolicy {
    static final String HOST="cache.downloadroms.io";
    static final int MAX_BYTES=2*1024*1024,MAX_FILES=128;
    static final long MAX_CACHE=32L*1024*1024;
    static boolean accepts(String provider,String value){
        if(!"romsgames".equals(provider)||value==null||value.length()>512)return false;
        try{
            URI u=URI.create(value);
            return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&u.getPort()==-1&&
                u.getUserInfo()==null&&u.getRawQuery()==null&&u.getRawFragment()==null&&
                u.getRawPath()!=null&&u.getRawPath().matches("/static/[0-9a-f]{40}/image\\.(jpg|jpeg|png)")&&u.normalize().equals(u);
        }catch(IllegalArgumentException ex){return false;}
    }
    static String mime(String url){return url.endsWith(".png")?"image/png":"image/jpeg";}
    static String suffix(String url){return url.endsWith(".png")?".png":".jpg";}
    static String key(String value){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder s=new StringBuilder();for(byte b:digest)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static boolean dimensions(int width,int height){return width>0&&height>0&&width<=4096&&height<=4096&&(long)width*height<=12000000;}
}
