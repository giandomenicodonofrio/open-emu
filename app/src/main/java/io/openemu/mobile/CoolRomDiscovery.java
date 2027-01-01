package io.openemu.mobile;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.regex.*;

/** Discover category anchors, not game/download endpoints. */
final class CoolRomDiscovery {
    static final String HOME="https://coolrom.com/it/";
    private static final Pattern ANCHOR=Pattern.compile("(?is)<a\\b([^<>]{0,2048})>");
    private static final Pattern HREF=Pattern.compile("(?i)(?:^|\\s)href\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'<>]+))");
    private static final Pattern CATEGORY=Pattern.compile("^/(?:it/)?(roms|emulators)/([a-z0-9]{1,32})/$",Pattern.CASE_INSENSITIVE);
    final Map<StorePlatform,String> roms=new EnumMap<>(StorePlatform.class);
    final Set<StorePlatform> emulators=EnumSet.noneOf(StorePlatform.class);
    private CoolRomDiscovery(){}
    static CoolRomDiscovery parse(String html)throws IOException{
        if(html==null||html.length()>2*1024*1024)throw new IOException("Invalid homepage size");
        String clean=html.replaceAll("(?is)<!--.*?-->|<script\\b[^>]*>.*?</script\\s*>|<style\\b[^>]*>.*?</style\\s*>","");
        CoolRomDiscovery result=new CoolRomDiscovery();
        Set<String> allRomCategories=new HashSet<>();
        Matcher anchors=ANCHOR.matcher(clean);
        while(anchors.find()){
            Matcher href=HREF.matcher(anchors.group(1));if(!href.find())continue;
            String raw=href.group(1)!=null?href.group(1):href.group(2)!=null?href.group(2):href.group(3);
            URI uri;
            try{uri=URI.create(HOME).resolve(raw.replace("&amp;","&"));}catch(IllegalArgumentException ex){continue;}
            if(!"https".equalsIgnoreCase(uri.getScheme())||!"coolrom.com".equalsIgnoreCase(uri.getHost())||
                uri.getUserInfo()!=null||uri.getPort()!=-1||uri.getRawQuery()!=null||uri.getRawFragment()!=null||
                !uri.normalize().equals(uri)||uri.getRawPath()==null||uri.getRawPath().contains("%"))continue;
            Matcher category=CATEGORY.matcher(uri.getRawPath());if(!category.matches())continue;
            boolean rom=category.group(1).equalsIgnoreCase("roms");
            String slug=category.group(2).toLowerCase(Locale.ROOT);
            if(rom)allRomCategories.add(slug);
            for(StorePlatform p:StorePlatform.values())if(p.matchesSlug(slug)){
                if(rom){if(!result.roms.containsKey(p))result.roms.put(p,uri.toASCIIString());}
                else result.emulators.add(p);
            }
        }
        if(allRomCategories.isEmpty())throw new IOException("No ROM categories found; homepage may be blocked or changed");
        return result;
    }
}
