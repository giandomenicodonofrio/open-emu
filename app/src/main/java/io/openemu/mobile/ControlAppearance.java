package io.openemu.mobile;
/** Shared visual policy; input masks and geometry remain owned by the players. */
final class ControlAppearance {
    private ControlAppearance(){}
    static int alpha(int color,int opacity){return (Math.round(255*Math.max(0,Math.min(100,opacity))/100f)<<24)|(color&0xffffff);}
    static int fill(boolean pressed,int opacity){return alpha(pressed?DesignTokens.ACCENT:DesignTokens.ELEVATED,pressed?Math.max(85,opacity):opacity);}
    static int stroke(boolean pressed,int opacity){return alpha(pressed?DesignTokens.ACCENT:DesignTokens.SECONDARY,pressed?95:Math.max(35,opacity*65/100));}
    static int label(boolean pressed){return pressed?DesignTokens.ON_ACCENT:DesignTokens.TEXT;}
    static int directional(int mask,int bit,int opacity){return fill((mask&bit)!=0,opacity);}
}
