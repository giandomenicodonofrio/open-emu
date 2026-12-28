package io.openemu.mobile;
public class LibrarySmoke {
    public static void main(String[] args){
        if(LibraryStats.elapsedMillis(1000000000L,1016000000L)!=16)throw new AssertionError("frame interval");
        if(LibraryStats.elapsedMillis(1000000000L,5000000000L)!=250)throw new AssertionError("suspension cap");
        if(LibraryStats.elapsedMillis(0,1000000000L)!=0||LibraryStats.elapsedMillis(100,50)!=0)throw new AssertionError("invalid timestamps");
        if(!LibraryStats.duration(3600000+120000).equals("1 h 2 min"))throw new AssertionError("duration");
        if(!LibraryStats.fileSize(4194304).equals("4.0 MB"))throw new AssertionError("size");
        System.out.println("Library statistics passed");
    }
}
