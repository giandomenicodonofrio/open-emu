package io.openemu.mobile;

import java.text.Normalizer;
import java.util.Locale;

/** Stable locale-independent keys for public catalog metadata. */
final class CatalogIndexPolicy {
    static final int PAGE_SIZE=50, MAX_PER_SCOPE=10000, MAX_QUERY=120;
    static String normalize(String text){
        if(text==null)return "";
        return Normalizer.normalize(text,Normalizer.Form.NFKD)
            .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{N}]+"," ").trim().replaceAll(" +"," ");
    }
    static String query(String text){
        if(text==null)return "";
        return normalize(text.length()>MAX_QUERY?text.substring(0,MAX_QUERY):text);
    }
    static boolean provider(String id){return "coolrom".equals(id)||"romsgames".equals(id);}
}
