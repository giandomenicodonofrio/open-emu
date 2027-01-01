package io.openemu.mobile;

import java.io.*;
import java.net.URI;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

/** Foreground public HTML requests; fail closed if policy cannot be checked.
 * No download endpoints, automatic challenge handling, cookies or redirects. */
final class RomsGamesAccess {
    static boolean sameOrigin(URI u){
        return u!=null&&"https".equalsIgnoreCase(u.getScheme())&&"www.romsgames.net".equalsIgnoreCase(u.getHost())&&
            u.getPort()==-1&&u.getUserInfo()==null&&u.getRawFragment()==null&&u.getRawPath()!=null&&u.getRawPath().startsWith("/")&&
            !u.getRawPath().contains("%")&&u.normalize().equals(u);
    }
    private static String read(URI u,boolean robots)throws IOException{
        if(!sameOrigin(u))throw new IOException("Invalid ROMsGames origin");
        HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent","OpenEmu/ROM-Catalog");
            c.setRequestProperty("Accept-Encoding","identity");
            c.setRequestProperty("Accept",robots?"text/plain":"text/html");
            int code=c.getResponseCode();
            if(code!=200)throw new IOException("ROMsGames HTTP "+code+"; no redirect or challenge bypass");
            String type=c.getContentType(),encoding=c.getContentEncoding();
            if(type==null||!type.toLowerCase(Locale.ROOT).startsWith(robots?"text/plain":"text/html")||
                (encoding!=null&&!encoding.equalsIgnoreCase("identity")))throw new IOException("Unexpected ROMsGames response");
            try(InputStream in=c.getInputStream()){return CoolRomProvider.read(in);}
        }finally{c.disconnect();}
    }
    static String fetch(String url)throws IOException{
        URI u;
        try{u=URI.create(url);}catch(IllegalArgumentException ex){throw new IOException("Invalid URL",ex);}
        if(!sameOrigin(u))throw new IOException("Unverified ROMsGames URL");
        String query=u.getRawQuery();
        if(query!=null&&!query.matches("page=[1-9][0-9]{0,5}&sort=(popularity|alphabetical)"))throw new IOException("Unsupported query");
        String robots=read(URI.create(RomsGamesProvider.HOME+"robots.txt"),true);
        if(!CoolRomAccess.allowed(robots,u.getRawPath())||!CoolRomAccess.allowed(robots,u.getRawPath()+(query==null?"":"?"+query)))
            throw new IOException("ROMsGames robots policy does not allow request");
        return read(u,false);
    }
}
