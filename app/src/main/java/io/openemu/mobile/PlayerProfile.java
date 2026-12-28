package io.openemu.mobile;

/** Preferences and transformations shared by UI, renderer and host tests. */
final class PlayerProfile {
    static final int CLASSIC=0, GRAPHITE=1, OCEAN=2, PEARL=3;
    static final int ORIGINAL=0, GRAY=1, AMBER=2, SMOOTH=3, SCANLINES=4;
    final int theme, size, opacity, filter;
    final boolean leftHanded,haptics,swapAB,swapXY;
    PlayerProfile(int theme,int size,int opacity,int filter,boolean leftHanded,boolean haptics,boolean swapAB,boolean swapXY){
        this.theme=clamp(theme,0,3);this.size=clamp(size,80,125);
        this.opacity=clamp(opacity,45,100);this.filter=clamp(filter,0,4);
        this.leftHanded=leftHanded;this.haptics=haptics;this.swapAB=swapAB;this.swapXY=swapXY;
    }
    static PlayerProfile defaults(){return new PlayerProfile(CLASSIC,100,100,ORIGINAL,false,false,false,false);}
    static int clamp(int x,int a,int b){return Math.max(a,Math.min(b,x));}
    int mapController(int bits){
        if(swapAB)bits=(bits&~3)|((bits&1)<<1)|((bits&2)>>1);
        if(swapXY)bits=(bits&~3072)|((bits&1024)<<1)|((bits&2048)>>1);
        return bits;
    }
    int blend(int color,int background){
        if(opacity==100)return color;
        int n=100-opacity;
        int r=(((color>>>16)&255)*opacity+((background>>>16)&255)*n+50)/100;
        int g=(((color>>>8)&255)*opacity+((background>>>8)&255)*n+50)/100;
        int b=((color&255)*opacity+(background&255)*n+50)/100;
        return 0xff000000|(r<<16)|(g<<8)|b;
    }
}
