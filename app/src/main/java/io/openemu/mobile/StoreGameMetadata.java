package io.openemu.mobile;

import java.io.*;
import java.util.regex.*;

/** Bounded extraction of public, displayed metadata. No forms, scripts or
 * download-button attributes are inspected. Missing fields stay empty. */
final class StoreGameMetadata {
    final String title,locale,size,rating,votes;
    StoreGameMetadata(String title,String locale,String size,String rating,String votes){
        this.title=title;this.locale=locale;this.size=size;this.rating=rating;this.votes=votes;
    }
    private static String text(String html){
        return html.replaceAll("(?s)<[^>]{0,8192}>"," ").replace("&amp;","&").replace("&nbsp;"," ")
            .replace("&#39;","'").replace("&quot;","\"").replaceAll("\\s+"," ").trim();
    }
    static StoreGameMetadata parseRomsGames(String html,RomsGamesProvider provider,String url)throws IOException{
        String title=provider.detailTitle(html,url);
        String clean=html.replaceAll("(?is)<!--.*?-->|<script\\b[^>]*>.*?</script\\s*>|<style\\b[^>]*>.*?</style\\s*>|<svg\\b[^>]*>.*?</svg\\s*>","");
        Matcher h=Pattern.compile("(?is)<h1\\b[^>]*itemprop\\s*=\\s*['\"]name['\"][^>]*>.*?</h1\\s*>").matcher(clean);
        if(!h.find())return new StoreGameMetadata(title,"","","","");
        // Only inspect a small region adjacent to the primary game heading.
        String section=clean.substring(h.end(),Math.min(clean.length(),h.end()+12000));
        int end=section.toLowerCase(java.util.Locale.ROOT).indexOf("<button");
        if(end>=0)section=section.substring(0,end);
        String locale="",size="",rating="",votes="";
        Matcher r=Pattern.compile("(?is)<span\\b[^>]*class\\s*=\\s*['\"][^'\"]*\\brating-total-display\\b[^'\"]*['\"][^>]*>(.{0,1024}?)</span\\s*>\\s*([0-9,]+)\\s*</span\\s*>").matcher(section);
        if(r.find()){
            String value=text(r.group(1)).replace("|","").trim();
            if(value.matches("[0-5](?:\\.[0-9]{1,2})?")&&Double.parseDouble(value)<=5)rating=value;
            if(r.group(2).matches("[0-9][0-9,]{0,15}"))votes=r.group(2);
        }
        Matcher flag=Pattern.compile("(?is)<img\\b[^>]*src\\s*=\\s*['\"]https://www\\.romsgames\\.net/image/[a-z0-9-]+-flag\\.png['\"][^>]*>\\s*([^<>]{1,120})\\s*</div\\s*>").matcher(section);
        if(flag.find())locale=text(flag.group(1));
        Matcher bytes=Pattern.compile("(?is)<div\\b[^>]*>\\s*([0-9]+(?:\\.[0-9]{1,2})?\\s*(?:KB|MB|GB))\\s*</div\\s*>").matcher(section);
        if(bytes.find())size=bytes.group(1);
        return new StoreGameMetadata(title,locale,size,rating,votes);
    }
}
