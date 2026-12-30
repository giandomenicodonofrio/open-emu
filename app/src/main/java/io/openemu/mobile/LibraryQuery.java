package io.openemu.mobile;

import java.text.Normalizer;
import java.util.Locale;

final class LibraryQuery {
    private LibraryQuery(){}
    static String normalize(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();
    }
    static boolean matches(String query,String title,ConsoleSystem system){
        return matches(query,title,system.label+" "+system.shortLabel+" "+system.id);
    }
    static boolean matches(String query,String title,String console){
        String text=normalize(title+" "+console);
        for(String term:normalize(query).split("\\s+"))if(!text.contains(term))return false;
        return true;
    }
    static int compare(String a,String keyA,long recentA,long playedA,String b,String keyB,long recentB,long playedB,int sort){
        int n=sort==1?Long.compare(recentB,recentA):sort==2?Long.compare(playedB,playedA):0;
        if(n==0)n=normalize(a).compareTo(normalize(b));
        return n==0?keyA.compareTo(keyB):n;
    }
}
