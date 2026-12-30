package io.openemu.mobile;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Short, interruptible UI-only entrance motion. Never called by emulation loops. */
final class MotionUi {
    static final String PREFERENCE="reduce_motion";
    private MotionUi(){}
    static boolean reduced(Activity a){
        // PSP is a separate process: pass the preference at launch rather than
        // relying on multi-process SharedPreferences coherence.
        return a instanceof PspPlayerActivity?a.getIntent().getBooleanExtra(PREFERENCE,false):a.getPreferences(0).getBoolean(PREFERENCE,false);
    }
    static boolean enabled(Activity a){
        if(reduced(a))return false;
        try{
            boolean active=Build.VERSION.SDK_INT<26||ValueAnimator.areAnimatorsEnabled();
            float animator=Settings.Global.getFloat(a.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f);
            float transition=Settings.Global.getFloat(a.getContentResolver(),Settings.Global.TRANSITION_ANIMATION_SCALE,1f);
            return MotionPolicy.enabled(false,active,animator,transition);
        }catch(RuntimeException ignored){return false;}
    }
    static void finish(View v){
        if(v==null)return;
        v.animate().cancel();v.setAlpha(1f);v.setTranslationY(0);
    }
    private static void enter(Activity a,View v,int duration,int offset,float alpha){
        finish(v);
        if(!enabled(a)||!v.isAttachedToWindow()||a.isFinishing()||a.isDestroyed())return;
        v.setAlpha(alpha);v.setTranslationY(ProductUi.dp(a,offset));
        // No animation-dependent navigation, input, or lifecycle callback.
        v.animate().alpha(1f).translationY(0).setDuration(duration)
            .setInterpolator(new DecelerateInterpolator()).start();
    }
    static void page(Activity a,View v){enter(a,v,MotionPolicy.PAGE_MS,MotionPolicy.PAGE_DP,.80f);}
    static void panel(Activity a,View v){enter(a,v,MotionPolicy.PANEL_MS,MotionPolicy.PANEL_DP,.82f);}
    static void results(Activity a,View v){enter(a,v,MotionPolicy.RESULT_MS,0,.84f);}
}
