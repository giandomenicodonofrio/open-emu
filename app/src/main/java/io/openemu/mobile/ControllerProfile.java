package io.openemu.mobile;

import java.util.Arrays;
import java.util.HashSet;

/** Pure mapping and digital conversion of analog directions. */
final class ControllerProfile {
    static final int[] BITS={1,2,4,8,16,32,64,128,256,512,1024,2048};
    static final String[] LABELS={"A","B","SELECT","START","Right","Left","Up","Down","L","R","X","Y"};
    static final int OFF=0,LEFT=1,RIGHT=2;
    final int[] keys;
    int deadZone=25,stick=LEFT;
    ControllerProfile(int[] defaults){keys=defaults.clone();}
    static int supported(ConsoleSystem system){
        return system==ConsoleSystem.NINTENDO_DS||system==ConsoleSystem.SNES?4095:system==ConsoleSystem.GAME_BOY_ADVANCE?1023:255;
    }
    int bitFor(int key){
        if(key<=0)return 0;
        for(int i=0;i<keys.length;i++)if(keys[i]==key)return BITS[i];
        return 0;
    }
    void bind(int index,int key){
        if(index<0||index>=keys.length||key<0||key>65535)return;
        if(key!=0)for(int i=0;i<keys.length;i++)if(i!=index&&keys[i]==key)keys[i]=0;
        keys[index]=key;
    }
    String encode(){
        StringBuilder s=new StringBuilder("1,"+deadZone+","+stick);
        for(int key:keys)s.append(',').append(key);
        return s.toString();
    }
    static ControllerProfile decode(String data,int[] defaults){
        ControllerProfile p=new ControllerProfile(defaults);
        if(data==null||data.length()>256)return p;
        try{
            String[] a=data.split(",",-1);
            if(a.length!=15||!a[0].equals("1"))return p;
            int dead=Integer.parseInt(a[1]),stick=Integer.parseInt(a[2]);
            if(dead<10||dead>70||stick<0||stick>2)return p;
            int[] keys=new int[12];HashSet<Integer> seen=new HashSet<>();
            for(int i=0;i<12;i++){
                int k=Integer.parseInt(a[3+i]);
                if(k<0||k>65535||(k!=0&&!seen.add(k)))return p;
                keys[i]=k;
            }
            p=new ControllerProfile(keys);p.deadZone=dead;p.stick=stick;return p;
        }catch(RuntimeException invalid){return p;}
    }
    private static boolean pressed(float value,int bit,int previous,float threshold){
        return value>=(((previous&bit)!=0)?threshold*.75f:threshold);
    }
    static int directions(float x,float y,float threshold,int previous){
        if(Float.isNaN(x)||Float.isInfinite(x))x=0;
        if(Float.isNaN(y)||Float.isInfinite(y))y=0;
        threshold=Math.max(.10f,Math.min(.95f,threshold));
        int mask=0;
        if(pressed(x,16,previous,threshold))mask|=16;
        else if(pressed(-x,32,previous,threshold))mask|=32;
        if(pressed(-y,64,previous,threshold))mask|=64;
        else if(pressed(y,128,previous,threshold))mask|=128;
        return mask;
    }
    /** Keep independent physical sources, including two keys bound to the same action. */
    static final class Held {
        private final java.util.HashMap<Integer,Integer> buttons=new java.util.HashMap<>();
        int stick,hat;
        void down(int key,int bit){if(bit!=0)buttons.put(key,bit);}
        boolean up(int key){return buttons.remove(key)!=null;}
        int mask(){int mask=stick|hat;for(int bit:buttons.values())mask|=bit;return mask;}
    }
}
