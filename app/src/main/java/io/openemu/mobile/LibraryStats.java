package io.openemu.mobile;

import java.util.Locale;

final class LibraryStats {
    private LibraryStats(){}
    static long elapsedMillis(long previousNanos,long nowNanos){
        if(previousNanos<=0||nowNanos<=previousNanos)return 0;
        // Don't count long gaps caused by sleep, suspension or a stalled renderer.
        return Math.min(250,(nowNanos-previousNanos)/1_000_000);
    }
    static String duration(long millis){
        long minutes=Math.max(0,millis)/60000;
        if(minutes==0)return millis>0?"< 1 min":"0 min";
        if(minutes<60)return minutes+" min";
        return (minutes/60)+" h "+(minutes%60)+" min";
    }
    static String fileSize(long bytes){
        if(bytes>=1024*1024)return String.format(Locale.ROOT,"%.1f MB",bytes/1048576.0);
        return String.format(Locale.ROOT,"%.0f KB",bytes/1024.0);
    }
}
