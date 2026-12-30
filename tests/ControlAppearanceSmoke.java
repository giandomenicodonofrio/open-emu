package io.openemu.mobile;
public final class ControlAppearanceSmoke{
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(ControlAppearance.alpha(0xff123456,0)==0x00123456);
        check(ControlAppearance.alpha(0xff123456,100)==0xff123456);
        check((ControlAppearance.fill(false,65)>>>24)==166);
        check((ControlAppearance.fill(true,45)>>>24)>=216);
        check(ControlAppearance.label(true)==DesignTokens.ON_ACCENT);
        check(ControlAppearance.directional(64,64,65)==ControlAppearance.fill(true,65));
        check(ControlAppearance.directional(64,128,65)==ControlAppearance.fill(false,65));
        System.out.println("Shared control appearance and directional feedback passed");
    }
}
