package io.openemu.mobile;
public final class DesignTokensSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        for(int bg:new int[]{DesignTokens.BACKGROUND,DesignTokens.SURFACE,DesignTokens.ELEVATED}){
            check(DesignTokens.contrast(DesignTokens.TEXT,bg)>=4.5,"primary text contrast");
            check(DesignTokens.contrast(DesignTokens.SECONDARY,bg)>=4.5,"secondary text contrast");
            check(DesignTokens.contrast(DesignTokens.ACCENT,bg)>=4.5,"accent text contrast");
        }
        check(DesignTokens.contrast(DesignTokens.ON_ACCENT,DesignTokens.ACCENT)>=4.5,"primary action contrast");
        check(DesignTokens.contrast(DesignTokens.DANGER,DesignTokens.SURFACE)>=4.5,"danger text contrast");
        check(DesignTokens.TARGET>=48,"touch target");
        System.out.println("Design token contrast and touch-target baseline passed");
    }
}
