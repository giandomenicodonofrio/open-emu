package io.openemu.mobile;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
/** Reusable settings rows and scrollable forms for all screen heights. */
final class SettingsUi {
    private SettingsUi(){}
    static LinearLayout form(Context c){
        LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(ProductUi.dp(c,20),ProductUi.dp(c,12),ProductUi.dp(c,20),ProductUi.dp(c,16));l.setBackgroundColor(DesignTokens.BACKGROUND);return l;
    }
    static ScrollView scroll(LinearLayout form){ScrollView s=new ScrollView(form.getContext());s.setFillViewport(false);s.addView(form);return s;}
    static void section(LinearLayout parent,String name){
        Context c=parent.getContext();TextView t=ProductUi.text(c,name,16,DesignTokens.ACCENT,true);
        t.setPadding(0,ProductUi.dp(c,16),0,ProductUi.dp(c,8));parent.addView(t);
    }
    static View row(Context c,String title,String description,View.OnClickListener action){
        LinearLayout line=new LinearLayout(c);line.setGravity(Gravity.CENTER_VERTICAL);line.setMinimumHeight(ProductUi.dp(c,64));
        line.setPadding(ProductUi.dp(c,12),ProductUi.dp(c,8),ProductUi.dp(c,12),ProductUi.dp(c,8));
        line.setBackground(ProductUi.ripple(c,DesignTokens.SURFACE,DesignTokens.CONTROL_RADIUS,false));line.setFocusable(true);line.setOnClickListener(action);
        LinearLayout words=new LinearLayout(c);words.setOrientation(LinearLayout.VERTICAL);
        words.addView(ProductUi.text(c,title,15,DesignTokens.TEXT,true));
        if(description!=null&&!description.isEmpty())words.addView(ProductUi.text(c,description,13,DesignTokens.SECONDARY,false));
        line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=ProductUi.text(c,"›",22,DesignTokens.SECONDARY,false);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);line.addView(arrow);return line;
    }
}
