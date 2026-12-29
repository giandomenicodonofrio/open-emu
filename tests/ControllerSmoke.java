package io.openemu.mobile;
public final class ControllerSmoke {
    static void eq(int got,int want){if(got!=want)throw new AssertionError(got+" != "+want);}
    public static void main(String[] args){
        int[] defaults={96,97,109,108,22,21,19,20,102,103,99,100};
        ControllerProfile p=new ControllerProfile(defaults);
        eq(p.bitFor(96),1);p.bind(0,97);eq(p.bitFor(97),1);eq(p.keys[1],0);eq(p.bitFor(96),0);
        p.bind(1,111);p.deadZone=42;p.stick=2;
        ControllerProfile copy=ControllerProfile.decode(p.encode(),defaults);
        eq(copy.bitFor(111),2);eq(copy.deadZone,42);eq(copy.stick,2);
        eq(ControllerProfile.decode("broken",defaults).bitFor(96),1);
        eq(ControllerProfile.decode(p.encode().replace(",42,",",99,"),defaults).deadZone,25);
        eq(ControllerProfile.directions(.12f,-.2f,.25f,0),0);
        eq(ControllerProfile.directions(.8f,-.8f,.25f,0),80);
        eq(ControllerProfile.directions(.20f,0,.25f,16),16);
        eq(ControllerProfile.directions(.10f,0,.25f,16),0);
        eq(ControllerProfile.directions(-1,1,.25f,16),160);
        eq(ControllerProfile.directions(Float.NaN,0,.25f,16),0);
        ControllerProfile.Held h=new ControllerProfile.Held();
        h.down(1,16);h.down(2,16);h.stick=64;h.hat=16;eq(h.mask(),80);
        h.up(1);eq(h.mask(),80);h.up(2);eq(h.mask(),80);
        h.hat=0;eq(h.mask(),64);h.stick=0;eq(h.mask(),0);
        eq(ControllerProfile.supported(ConsoleSystem.GAME_BOY),255);
        eq(ControllerProfile.supported(ConsoleSystem.GAME_BOY_ADVANCE),1023);
        eq(ControllerProfile.supported(ConsoleSystem.SNES),4095);
        System.out.println("Controller profiles, analog dead zones and independent held inputs passed");
    }
}
