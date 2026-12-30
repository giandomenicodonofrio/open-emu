package io.openemu.mobile;
/** Layout policy shared by library and favorites. Units are dp. */
final class LibraryPresentation {
    static final int PAGE_SIZE=48, MIN_CARD=132, GAP=8;
    private LibraryPresentation(){}
    static int columns(int availableWidth,boolean grid){
        return grid?Math.max(1,Math.min(5,(Math.max(0,availableWidth)+GAP)/(MIN_CARD+GAP))):1;
    }
    static int nextLimit(int current){return current>Integer.MAX_VALUE-PAGE_SIZE?Integer.MAX_VALUE:Math.max(PAGE_SIZE,current+PAGE_SIZE);}
    static String count(int displayed,int matched,int total,boolean favorites){
        String noun=favorites?" favorites":" games";
        if(displayed<matched)return displayed+" of "+matched+" matching"+noun;
        return matched==total?total+noun:matched+" of "+total+noun;
    }
}
