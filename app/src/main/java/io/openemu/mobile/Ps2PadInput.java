package io.openemu.mobile;

/** Independent physical and touch sources. Releasing either never clears the other. */
final class Ps2PadInput {
    static int mergeAxis(int touch,int physical){return Math.abs(touch)>0?touch:physical;}
    static int axis(float raw,float deadzone){
        if(Float.isNaN(raw)||Float.isInfinite(raw))return 0;
        float v=Math.max(-1f,Math.min(1f,raw)),d=Math.max(0.05f,Math.min(0.5f,deadzone));
        if(Math.abs(v)<=d)return 0;
        return Math.round(Math.copySign((Math.abs(v)-d)/(1-d),v)*32767);
    }
    static int hat(float x,float y){
        int m=0;
        if(x<-.5f)m|=1<<6;
        if(x>.5f)m|=1<<7;
        if(y<-.5f)m|=1<<4;
        if(y>.5f)m|=1<<5;
        return m;
    }
}
