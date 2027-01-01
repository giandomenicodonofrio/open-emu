package io.openemu.mobile;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Platform-specific metadata parser for the provisional /roms/<system>/<id>/<slug>.php URL
 * shape. Italian prefix supported, but live catalog DOM is not verified.
 * Only recognizes explicitly linked same-origin disc files; never resolves scripts, tokens or queues. */
final class CoolRomProvider implements RomProvider {
    static final int MAX_HTML=2*1024*1024, MAX_ENTRIES=500;
    private final StorePlatform platform;
    private final URI base;
    CoolRomProvider(){this(StorePlatform.PS2);}
    CoolRomProvider(StorePlatform platform){this.platform=Objects.requireNonNull(platform);this.base=platform.catalog();}
    private static final Pattern DETAIL=Pattern.compile("^/(?:it/)?roms/([a-z0-9]{1,16})/([0-9]{1,12})/[^/]{1,512}\\.php$",Pattern.CASE_INSENSITIVE);
    private static final Pattern ANCHOR=Pattern.compile("(?is)<a\\b([^<>]{0,2048})>(.{0,4096}?)</a\\s*>");
    private static final Pattern HREF=Pattern.compile("(?i)(?:^|\\s)href\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'<>]+))");
    public String id(){return "coolrom";}
    public String catalogUrl(){return base.toString();}
    static String read(InputStream in)throws IOException {
        if(in==null)throw new IOException("Cannot read catalog");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1) {
            if(n>MAX_HTML-out.size())throw new IOException("HTML exceeds 2 MiB");
            out.write(b,0,n);
        }
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    static List<String> publicDiscLinks(String html,String detail)throws IOException{
        URI base;
        try{base=URI.create(detail);}catch(IllegalArgumentException e){throw new IOException("Invalid detail URL",e);}
        Matcher detailPath=DETAIL.matcher(base.getPath()==null?"":base.getPath());
        if(!CoolRomAccess.sameOrigin(base)||!detailPath.matches()||!StorePlatform.PS2.matchesSlug(detailPath.group(1)))
            throw new IOException("Unsupported CoolROM detail URL");
        if(html==null||html.length()>MAX_HTML)throw new IOException("Invalid page size");
        String clean=html.replaceAll("(?is)<!--.*?-->|<script\\b[^>]*>.*?</script\\s*>|<style\\b[^>]*>.*?</style\\s*>","");
        LinkedHashSet<String> links=new LinkedHashSet<>();
        Matcher a=ANCHOR.matcher(clean);
        while(a.find()&&links.size()<20){
            Matcher href=HREF.matcher(a.group(1));if(!href.find())continue;
            String raw=href.group(1)!=null?href.group(1):href.group(2)!=null?href.group(2):href.group(3);
            try{
                URI u=base.resolve(raw.replace("&amp;","&")).normalize();
                if(!CoolRomAccess.sameOrigin(u))continue;
                String path=u.getPath().toLowerCase(Locale.ROOT);
                if(path.endsWith(".iso")||path.endsWith(".chd"))links.add(u.toASCIIString());
            }catch(IllegalArgumentException ignored){}
        }
        return new ArrayList<>(links);
    }
    static void persist(File file,String html)throws IOException{new CoolRomProvider().cache(file,html);}
    void cache(File file,String html)throws IOException{
        parse(html);
        byte[] bytes=html.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_HTML)throw new IOException("Catalog too large");
        File tmp=File.createTempFile("coolrom-",".tmp",file.getParentFile());
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
            if(!tmp.renameTo(file))throw new IOException("Cannot cache CoolROM catalog");
        }finally{if(tmp.exists())tmp.delete();}
    }
    public List<Entry> parse(String html)throws IOException {
        if(html==null||html.length()>MAX_HTML)throw new IOException("Invalid catalog size");
        // No JavaScript or remote resources are executed.
        html=html.replaceAll("(?is)<!--.*?-->|<script\\b[^>]*>.*?</script\\s*>|<style\\b[^>]*>.*?</style\\s*>","");
        Map<String,Entry> result=new LinkedHashMap<>();
        Matcher a=ANCHOR.matcher(html);
        while(a.find()&&result.size()<MAX_ENTRIES) {
            Matcher href=HREF.matcher(a.group(1));
            if(!href.find())continue;
            String raw=href.group(1)!=null?href.group(1):href.group(2)!=null?href.group(2):href.group(3);
            URI uri;
            try {uri=base.resolve(raw.replace("&amp;","&")).normalize();}catch(IllegalArgumentException ex){continue;}
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1
                ||!("coolrom.com".equalsIgnoreCase(uri.getHost())||"www.coolrom.com".equalsIgnoreCase(uri.getHost()))
                ||uri.getRawQuery()!=null||uri.getRawFragment()!=null)continue;
            Matcher path=DETAIL.matcher(uri.getPath());
            if(!path.matches()||!platform.matchesSlug(path.group(1)))continue;
            String title=a.group(2).replaceAll("(?s)<[^>]{0,2048}>"," ").replace("&amp;","&")
                .replace("&quot;","\"").replace("&#39;","'").replace("&nbsp;"," ").replaceAll("\\s+"," ").trim();
            if(title.isEmpty()||title.length()>200)continue;
            String id=path.group(2);
            if(!result.containsKey(id))result.put(id,new Entry(id,title,platform.name(),uri.toASCIIString()));
        }
        if(result.isEmpty())throw new IOException("No recognized "+platform.label+" entries. Catalog unavailable, blocked, or layout changed.");
        return new ArrayList<>(result.values());
    }
}
