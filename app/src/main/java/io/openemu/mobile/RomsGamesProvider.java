package io.openemu.mobile;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Public metadata only. Category mappings observed in the supplied homepage;
 * game-card structure observed in the GBA snapshot. No download resolution. */
final class RomsGamesProvider implements RomProvider {
    static final String HOME="https://www.romsgames.net/";
    private final StorePlatform platform;
    private final String slug;
    private static final Pattern ANCHOR=Pattern.compile("(?is)<a\\b([^<>]{0,8192})>(.{0,16384}?)</a\\s*>");
    private static final Pattern IMAGE=Pattern.compile("(?is)<img\\b([^<>]{0,8192})>");
    RomsGamesProvider(StorePlatform platform){this.platform=platform;slug=slug(platform);}
    static String slug(StorePlatform p){
        switch(p){
            case GB:return "gameboy";
            case GBC:return "gameboy-color";
            case GBA:return "gameboy-advance";
            case DS:return "nintendo-ds";
            case NES:return "nintendo";
            case SNES:return "super-nintendo";
            case PSP:return "playstation-portable";
            case PS2:return "playstation-2";
            default:throw new AssertionError(p);
        }
    }
    public String id(){return "romsgames";}
    public String catalogUrl(){return HOME+"roms/"+slug+"/";}
    private static String attr(String tag,String name){
        Matcher m=Pattern.compile("(?i)(?:^|\\s)"+Pattern.quote(name)+"\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'<>]+))").matcher(tag);
        if(!m.find())return "";
        return decode(m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3));
    }
    private static String decode(String value){
        return value.replace("&quot;","\"").replace("&#39;","'").replace("&apos;","'").replace("&nbsp;"," ").replace("&amp;","&");
    }
    private static String plain(String s){return decode(s.replaceAll("(?s)<[^>]{0,8192}>"," ")).replaceAll("\\s+"," ").trim();}
    private static String clean(String html)throws IOException{
        if(html==null||html.length()>CoolRomProvider.MAX_HTML)throw new IOException("Invalid HTML size");
        return html.replaceAll("(?is)<!--.*?-->|<script\\b[^>]*>.*?</script\\s*>|<style\\b[^>]*>.*?</style\\s*>","");
    }
    private static URI resolve(String base,String raw){
        try{return URI.create(base).resolve(raw).normalize();}catch(IllegalArgumentException ex){return null;}
    }
    private boolean detail(URI uri){
        return RomsGamesAccess.sameOrigin(uri)&&uri.getRawQuery()==null&&uri.getPath().matches("/"+Pattern.quote(slug)+"-rom-[a-zA-Z0-9_-]{1,250}/");
    }
    public List<Entry> parse(String html)throws IOException{
        Map<String,Entry> result=new LinkedHashMap<>();
        Matcher a=ANCHOR.matcher(clean(html));
        while(a.find()&&result.size()<CoolRomProvider.MAX_ENTRIES){
            URI u=resolve(catalogUrl(),attr(a.group(1),"href"));
            if(!detail(u))continue;
            Matcher img=IMAGE.matcher(a.group(2));if(!img.find())continue;
            String title=attr(img.group(1),"alt").replaceAll("\\s+"," ").trim();
            if(title.isEmpty())title=plain(a.group(2));
            if(title.isEmpty()||title.length()>200)continue;
            String key=u.getPath().substring(1,u.getPath().length()-1);
            String cover=attr(img.group(1),"src");
            URI art=resolve(catalogUrl(),cover);
            if(cover.isEmpty()||art==null||!"https".equalsIgnoreCase(art.getScheme())||art.getHost()==null||art.getUserInfo()!=null||art.getPort()!=-1)cover="";
            else cover=art.toASCIIString();
            if(!result.containsKey(key))result.put(key,new Entry(key,title,platform.name(),u.toASCIIString(),cover));
        }
        if(result.isEmpty())throw new IOException("No recognized "+platform.label+" ROMsGames game cards");
        return new ArrayList<>(result.values());
    }
    /** Accept only an explicitly linked Next page, within the same console. */
    String nextPage(String html)throws IOException{
        Matcher a=ANCHOR.matcher(clean(html));
        while(a.find()){
            if(!plain(a.group(2)).equalsIgnoreCase("Next"))continue;
            URI u=resolve(catalogUrl(),attr(a.group(1),"href"));
            if(RomsGamesAccess.sameOrigin(u)&&u.getPath().equals("/roms/"+slug+"/")&&
                u.getRawQuery()!=null&&u.getRawQuery().matches("page=[1-9][0-9]{0,5}&sort=(popularity|alphabetical)"))
                return u.toASCIIString();
        }
        return "";
    }
    static Set<StorePlatform> discover(String html)throws IOException{
        EnumSet<StorePlatform> result=EnumSet.noneOf(StorePlatform.class);
        Matcher a=ANCHOR.matcher(clean(html));
        while(a.find()){
            URI u=resolve(HOME,attr(a.group(1),"href"));
            if(!RomsGamesAccess.sameOrigin(u)||u.getRawQuery()!=null)continue;
            for(StorePlatform p:StorePlatform.values())if(u.getPath().equals("/roms/"+slug(p)+"/"))result.add(p);
        }
        if(result.isEmpty())throw new IOException("No supported ROMsGames categories found");
        return result;
    }
    boolean acceptsDetail(String page){return detail(resolve(HOME,page));}
    String detailTitle(String html,String page)throws IOException{
        if(!detail(resolve(HOME,page)))throw new IOException("Invalid detail page");
        Matcher h=Pattern.compile("(?is)<h1\\b([^<>]{0,8192})>(.{0,4096}?)</h1\\s*>").matcher(clean(html));
        while(h.find())if(attr(h.group(1),"itemprop").equals("name")){
            String title=plain(h.group(2));if(!title.isEmpty()&&title.length()<=200)return title;
        }
        throw new IOException("Detail title not found");
    }
}
