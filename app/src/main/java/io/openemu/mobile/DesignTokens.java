package io.openemu.mobile;

/** Open Emu design system v1, dark foundation. Semantic colors, never console logic. */
final class DesignTokens {
    private DesignTokens(){}
    static final int BACKGROUND=0xff101217, SURFACE=0xff191d25, ELEVATED=0xff242a35,
        BORDER=0xff303845, TEXT=0xfff3f5fa, SECONDARY=0xffaeb8c9, ACCENT=0xffb5caff,
        ON_ACCENT=0xff101a30, DANGER=0xffffb4ad;
    static final int PAGE=20, SMALL=4, GAP=8, SPACE=12, GROUP=16, SECTION=24,
        CARD_RADIUS=16, CONTROL_RADIUS=12, TARGET=48;
    static final int TITLE=30, HEADING=20, BODY=15, CAPTION=13;
    // WCAG contrast utility for host regression checks; opaque semantic colors.
    private static double channel(int x){double v=x/255.0;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
    private static double luminance(int c){return .2126*channel((c>>16)&255)+.7152*channel((c>>8)&255)+.0722*channel(c&255);}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
}
