package io.openemu.mobile;

import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Explicit foreground catalog/detail requests. No browser impersonation, cookies,
 * JavaScript, redirects, challenge handling, or guessed download endpoints. */
final class CoolRomAccess {
    private static final String AGENT="OpenEmu";
    static boolean sameOrigin(URI uri) {
        return uri!=null && "https".equalsIgnoreCase(uri.getScheme()) &&
            "coolrom.com".equalsIgnoreCase(uri.getHost()) &&
            uri.getUserInfo()==null && uri.getPort()==-1 &&
            uri.getRawQuery()==null && uri.getRawFragment()==null &&
            uri.getRawPath()!=null && uri.getRawPath().startsWith("/") &&
            !uri.getRawPath().contains("%") && uri.normalize().equals(uri);
    }
    private static final class Group {
        final List<String> agents=new ArrayList<>();
        final List<Rule> rules=new ArrayList<>();
        boolean directives;
    }
    private static final class Rule {
        final boolean allow;final String value;
        Rule(boolean allow,String value){this.allow=allow;this.value=value;}
    }
    /** Conservative robots subset: matching product group or *, longest rule,
     * allow wins ties. Reject unfamiliar/malformed policies rather than guessing. */
    static boolean allowed(String robots,String path)throws IOException{
        if(robots==null||robots.length()>CoolRomProvider.MAX_HTML||
           path==null||!path.startsWith("/"))throw new IOException("Invalid robots policy");
        List<Group> groups=new ArrayList<>();Group current=null;
        for(String raw:robots.split("\\r?\\n")){
            int comment=raw.indexOf('#');
            String line=(comment>=0?raw.substring(0,comment):raw).trim();
            if(line.isEmpty())continue;
            int colon=line.indexOf(':');
            if(colon<1)throw new IOException("Unrecognized robots policy");
            String key=line.substring(0,colon).trim().toLowerCase(Locale.ROOT);
            String value=line.substring(colon+1).trim();
            if(key.equals("user-agent")){
                if(value.isEmpty())throw new IOException("Empty robots user-agent");
                if(current==null||current.directives){current=new Group();groups.add(current);}
                current.agents.add(value.toLowerCase(Locale.ROOT));
            }else if(key.equals("allow")||key.equals("disallow")){
                if(current==null)throw new IOException("Robots rule without agent");
                current.directives=true;
                if(!value.isEmpty()){
                    if(!value.startsWith("/")||value.length()>2048||value.contains("%")||value.length()-value.replace("*","").length()>4)
                        throw new IOException("Unsupported robots rule");
                    current.rules.add(new Rule(key.equals("allow"),value));
                }
            }else if(key.equals("crawl-delay")||key.equals("request-rate")){
                // A manual refresh performs only one content request, but cannot
                // guarantee an unfamiliar site-specific rate policy across sessions.
                throw new IOException("Site declares a crawl rate; automatic access disabled");
            }else if(!key.equals("sitemap")&&!key.equals("host")){
                throw new IOException("Unrecognized robots directive: "+key);
            }
        }
        if(groups.isEmpty())throw new IOException("No recognizable robots policy");
        boolean specific=false;
        for(Group g:groups)if(g.agents.contains(AGENT.toLowerCase(Locale.ROOT)))specific=true;
        int longest=-1;boolean allow=true;
        for(Group g:groups){
            if(!g.agents.contains(specific?AGENT.toLowerCase(Locale.ROOT):"*"))continue;
            for(Rule r:g.rules){
                String v=r.value;boolean end=v.endsWith("$");
                if(end)v=v.substring(0,v.length()-1);
                StringBuilder regex=new StringBuilder("^");
                int length=0;
                for(String part:v.split("\\*",-1)){
                    if(regex.length()>1)regex.append(".*");
                    regex.append(Pattern.quote(part));length+=part.length();
                }
                regex.append(end?"$":".*");
                if(path.matches(regex.toString())&&(length>longest||(length==longest&&r.allow))){
                    longest=length;allow=r.allow;
                }
            }
        }
        return allow;
    }
    private static String get(URI uri,boolean robots)throws IOException{
        if(!sameOrigin(uri))throw new IOException("Unverified CoolROM origin or URL");
        HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
        try{
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(12000);c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent",AGENT+"/ROM-Catalog");
            c.setRequestProperty("Accept-Encoding","identity");
            c.setRequestProperty("Accept",robots?"text/plain":"text/html");
            int status=c.getResponseCode();
            if(status!=200)throw new IOException("CoolROM HTTP "+status+"; no redirect or challenge bypass");
            String type=c.getContentType();
            if(type==null||!(robots?type.toLowerCase(Locale.ROOT).startsWith("text/plain"):
                type.toLowerCase(Locale.ROOT).startsWith("text/html")))throw new IOException("Unexpected CoolROM response");
            String encoding=c.getContentEncoding();
            if(encoding!=null&&!encoding.equalsIgnoreCase("identity"))throw new IOException("Unexpected response encoding");
            try(InputStream in=c.getInputStream()){return CoolRomProvider.read(in);}
        }finally{c.disconnect();}
    }
    static URI checkAllowed(String url)throws IOException{
        URI uri;
        try{uri=URI.create(url);}catch(IllegalArgumentException ex){throw new IOException("Invalid CoolROM URL",ex);}
        if(!sameOrigin(uri))throw new IOException("Only the configured public CoolROM origin is supported");
        String robots=get(URI.create("https://coolrom.com/robots.txt"),true);
        if(!allowed(robots,uri.getRawPath()))throw new IOException("CoolROM robots policy does not allow this request");
        return uri;
    }
    static String fetch(String url)throws IOException{return get(checkAllowed(url),false);}
}
