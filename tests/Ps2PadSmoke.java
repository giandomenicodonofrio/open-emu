package io.openemu.mobile;
public final class Ps2PadSmoke{
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(Ps2PadInput.axis(.1f,.15f)==0);
        check(Ps2PadInput.axis(1,.15f)==32767&&Ps2PadInput.axis(-1,.15f)==-32767);
        check(Ps2PadInput.axis(Float.NaN,.15f)==0);
        check(Ps2PadInput.axis(.6f,.2f)>16000);
        check(Ps2PadInput.hat(-1,1)==((1<<6)|(1<<5)));
        check(Ps2PadInput.mergeAxis(0,1500)==1500&&Ps2PadInput.mergeAxis(-1000,1500)==-1000);
        System.out.println("PS2 pad fixture passed");
    }
}
