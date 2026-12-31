package io.openemu.mobile;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Platform feedback respects the view and Android touch feedback settings. */
final class TouchHapticUi {
    private TouchHapticUi(){}
    static void play(View view,int event){
        if(event==TouchHaptics.NONE)return;
        int effect=event==TouchHaptics.CLICK?HapticFeedbackConstants.VIRTUAL_KEY:
            event==TouchHaptics.RELEASE&&Build.VERSION.SDK_INT>=27?HapticFeedbackConstants.VIRTUAL_KEY_RELEASE:
            HapticFeedbackConstants.CLOCK_TICK;
        try{view.performHapticFeedback(effect);}catch(RuntimeException ignored){}
    }
}
