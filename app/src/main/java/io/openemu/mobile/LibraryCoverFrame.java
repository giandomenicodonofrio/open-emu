package io.openemu.mobile;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
/** Measures artwork at 3:4, independent of title height and card count. */
final class LibraryCoverFrame extends FrameLayout {
    LibraryCoverFrame(Context c,View artwork){
        super(c);setBackground(ProductUi.shape(c,DesignTokens.ELEVATED,12,false));setClipToOutline(true);
        addView(artwork,new FrameLayout.LayoutParams(-1,-1));
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int w=MeasureSpec.getSize(widthSpec);
        if(MeasureSpec.getMode(widthSpec)==MeasureSpec.UNSPECIFIED)w=ProductUi.dp(getContext(),132);
        super.onMeasure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.round(w*4f/3),MeasureSpec.EXACTLY));
    }
}
