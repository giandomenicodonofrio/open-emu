package io.openemu.mobile;
/** Motion tokens and route policy, independent of Android. */
final class MotionPolicy {
    static final int PAGE_MS=180, PANEL_MS=160, RESULT_MS=120;
    static final int PAGE_DP=8, PANEL_DP=6;
    private MotionPolicy(){}
    static boolean enabled(boolean reduced,boolean animatorEnabled,float animatorScale,float transitionScale){
        return !reduced&&animatorEnabled&&Float.isFinite(animatorScale)&&animatorScale>0&&Float.isFinite(transitionScale)&&transitionScale>0;
    }
    static boolean routeChanged(String previous,String next){
        return previous!=null&&next!=null&&!previous.equals(next)&&!previous.equals("player");
    }
}
