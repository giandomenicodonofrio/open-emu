package io.openemu.mobile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native reusable components, no external dependencies. */
final class ProductUi {
    private ProductUi(){}
    static int dp(Context c,float v){return Math.round(v*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable shape(Context c,int color,int radius,boolean border){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(c,radius));
        if(border)g.setStroke(dp(c,1),DesignTokens.BORDER);
        return g;
    }
    static RippleDrawable ripple(Context c,int color,int radius,boolean border){
        return new RippleDrawable(ColorStateList.valueOf(0x24ffffff),shape(c,color,radius,border),shape(c,Color.WHITE,radius,false));
    }
    static TextView text(Context c,String label,int size,int color,boolean bold){
        TextView t=new TextView(c);t.setText(label);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setIncludeFontPadding(true);return t;
    }
    static Button button(Context c,String label,View.OnClickListener click){
        Button b=new Button(c);b.setText(label);b.setAllCaps(false);b.setTextColor(DesignTokens.TEXT);
        b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(c,48));b.setMinimumHeight(dp(c,48));
        b.setPadding(dp(c,8),dp(c,4),dp(c,8),dp(c,4));b.setBackground(ripple(c,DesignTokens.ELEVATED,DesignTokens.CONTROL_RADIUS,false));b.setOnClickListener(click);return b;
    }
    static void primary(Button b){b.setBackground(ripple(b.getContext(),DesignTokens.ACCENT,DesignTokens.CONTROL_RADIUS,false));b.setTextColor(DesignTokens.ON_ACCENT);}
    static void danger(Button b){b.setTextColor(DesignTokens.DANGER);}
    static LinearLayout navItem(Context c,int tab,String label,boolean selected,View.OnClickListener click){
        LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);l.setGravity(Gravity.CENTER);
        l.setPadding(dp(c,2),dp(c,4),dp(c,2),dp(c,4));
        l.setBackground(ripple(c,selected?DesignTokens.ELEVATED:DesignTokens.SURFACE,DesignTokens.CONTROL_RADIUS,false));
        l.setClickable(true);l.setFocusable(true);l.setSelected(selected);l.setContentDescription(label+(selected?", selected":""));
        l.setOnClickListener(click);
        int color=selected?DesignTokens.ACCENT:DesignTokens.SECONDARY;
        l.addView(new NavIcon(c,tab,color),new LinearLayout.LayoutParams(dp(c,22),dp(c,22)));
        TextView t=text(c,label,12,color,selected);t.setGravity(Gravity.CENTER);t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        l.addView(t,new LinearLayout.LayoutParams(-1,-2));return l;
    }
    private static final class NavIcon extends View {
        final int tab;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        NavIcon(Context c,int tab,int color){super(c);this.tab=tab;p.setColor(color);p.setStrokeWidth(1.7f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/24f,getHeight()/24f);
            Path path=new Path();
            if(tab==0){path.moveTo(3,10);path.lineTo(12,3);path.lineTo(21,10);path.lineTo(21,21);path.lineTo(15,21);path.lineTo(15,14);path.lineTo(9,14);path.lineTo(9,21);path.lineTo(3,21);path.close();c.drawPath(path,p);}
            else if(tab==1){for(int y=0;y<2;y++)for(int x=0;x<2;x++)c.drawRoundRect(3+x*10,3+y*10,10+x*10,10+y*10,1.5f,1.5f,p);}
            else if(tab==2){for(int i=0;i<10;i++){double a=-Math.PI/2+i*Math.PI/5;float r=i%2==0?10:4.7f;float x=12+(float)Math.cos(a)*r,y=12+(float)Math.sin(a)*r;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}path.close();c.drawPath(path,p);}
            else if(tab==4){c.drawRoundRect(4,8,20,21,2,2,p);path.moveTo(8,9);path.lineTo(8,6);path.cubicTo(8,2,16,2,16,6);path.lineTo(16,9);c.drawPath(path,p);}
            else{c.drawLine(4,6,20,6,p);c.drawLine(4,12,20,12,p);c.drawLine(4,18,20,18,p);p.setStyle(Paint.Style.FILL);c.drawCircle(9,6,2.6f,p);c.drawCircle(15,12,2.6f,p);c.drawCircle(8,18,2.6f,p);p.setStyle(Paint.Style.STROKE);}
            c.restore();
        }
    }
}
