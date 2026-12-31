package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

/** Shared editor tools, independent of stored layout format and renderer. */
final class LayoutEditorChrome {
    interface Target {
        String[] names();
        void select(int i);
        void resize(float factor);
        void maximizeVideo();
        void nudge(int dx,int dy);
        ControlTuning tuning();
        void tuning(ControlTuning value);
        boolean preview();
        void preview(boolean enabled);
        void align(int axis,int alignment);
        int grid();
        void grid(int divisions);
        void undo();void redo();void reset();
        boolean gameProfileAvailable();boolean customLayout();
        void finish(LayoutProfile.Scope scope);
    }
    private static int dp(Activity a,int v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
    private static Button button(Activity a,String label,String description,View.OnClickListener click){
        Button b=new Button(a);b.setText(label);b.setContentDescription(description);b.setTextSize(12);b.setAllCaps(false);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(a,8),0,dp(a,8),0);
        b.setTextColor(DesignTokens.TEXT);b.setBackground(ProductUi.ripple(a,DesignTokens.ELEVATED,DesignTokens.CONTROL_RADIUS,false));b.setOnClickListener(click);return b;
    }
    static LinearLayout attach(Activity a,FrameLayout root,Target target){
        LinearLayout bar=new LinearLayout(a);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xea161e2a);bar.setPadding(dp(a,3),dp(a,2),dp(a,3),dp(a,2));
        LinearLayout tools=new LinearLayout(a);
        HorizontalScrollView scroll=new HorizontalScrollView(a);scroll.setHorizontalScrollBarEnabled(true);scroll.addView(tools);
        bar.addView(scroll,new LinearLayout.LayoutParams(0,dp(a,48),1));
        tools.addView(button(a,"Max video","Maximize video without resizing or moving buttons",v->target.maximizeVideo()));
        tools.addView(button(a,target.customLayout()?"Game layout":"Console layout","Current layout source",v->new AlertDialog.Builder(a).setTitle("Layout profile").setMessage(target.customLayout()?"This game has a custom layout. Done lets you keep the override, change the console default or return to inheritance.":"This game inherits the console layout. Done lets you save a game-only override or change the default.").setPositiveButton("OK",null).show()));
        tools.addView(button(a,"Select","Select layout element",v->new AlertDialog.Builder(a).setTitle("Select layout element").setItems(target.names(),(d,i)->target.select(i)).show()));
        tools.addView(button(a,"Precision","Fine position and size",v->precision(a,target)));
        tools.addView(button(a,"Tuning","Control and video area settings",v->tuning(a,target)));
        tools.addView(button(a,"−","Decrease selected size",v->target.resize(1/1.1f)));
        tools.addView(button(a,"+","Increase selected size",v->target.resize(1.1f)));
        Button grid=button(a,gridLabel(target.grid()),"Grid precision",v->{
            final int[] values={0,20,50,100,200};
            final String[] labels={"Free · no snap","Coarse · 5%","Medium · 2%","Fine · 1%","Ultra fine · 0.5%"};
            int selected=3;for(int i=0;i<values.length;i++)if(values[i]==target.grid())selected=i;
            new AlertDialog.Builder(a).setTitle("Positioning precision").setSingleChoiceItems(labels,selected,(dialog,i)->{
                target.grid(values[i]);((Button)v).setText(gridLabel(values[i]));dialog.dismiss();
            }).setNegativeButton("Cancel",null).show();
        });
        tools.addView(grid);
        tools.addView(button(a,"Align","Align selected element",v->new AlertDialog.Builder(a).setTitle("Align selected element")
            .setItems(new String[]{"Left","Horizontal center","Right","Top","Vertical center","Bottom","Center both"},(d,i)->{
                if(i==6)target.align(2,0);else target.align(i/3,i%3-1);
            }).show()));
        tools.addView(button(a,"Undo","Undo layout change",v->target.undo()));
        tools.addView(button(a,"Redo","Redo layout change",v->target.redo()));
        tools.addView(button(a,"Reset","Restore default layout",v->new AlertDialog.Builder(a).setTitle("Restore default layout?").setMessage("You can undo this change before saving.").setPositiveButton("Reset",(d,w)->target.reset()).setNegativeButton("Cancel",null).show()));
        bar.addView(button(a,"Cancel","Discard layout changes",v->target.finish(LayoutProfile.Scope.CANCEL)),new LinearLayout.LayoutParams(dp(a,64),dp(a,48)));
        Button done=button(a,"Done","Save layout changes",v->chooseScope(a,target));ProductUi.primary(done);
        bar.addView(done,new LinearLayout.LayoutParams(dp(a,58),dp(a,48)));
        root.addView(bar,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        MotionUi.panel(a,bar);
        return bar;
    }
    private static void precision(Activity a,Target target){
        LinearLayout form=SettingsUi.form(a);
        form.addView(ProductUi.text(a,"Move a control by 1 dp or change its size by 2%. Video enlargement preserves button size and position. It stops at the available space. Undo restores the previous layout.",14,DesignTokens.SECONDARY,false));
        for(String[] labels:new String[][]{{"←","↑","↓","→"},{"− 2%","+ 2%","Fit"}}){
            LinearLayout row=new LinearLayout(a);
            for(String label:labels){
                Button b=ProductUi.button(a,label,v->{
                    switch(label){case "←":target.nudge(-1,0);break;case "→":target.nudge(1,0);break;case "↑":target.nudge(0,-1);break;case "↓":target.nudge(0,1);break;case "− 2%":target.resize(1/1.02f);break;case "+ 2%":target.resize(1.02f);break;default:target.resize(100f);}
                });
                b.setContentDescription(label.equals("Fit")?"Fit selected element to its zone":label);row.addView(b,new LinearLayout.LayoutParams(0,dp(a,48),1));
            }form.addView(row);
        }
        new AlertDialog.Builder(a).setTitle("Precision controls").setView(SettingsUi.scroll(form)).setPositiveButton("Done",null).show();
    }
    private static android.widget.SeekBar slider(Activity a,LinearLayout form,String label,int min,int max,int value,String unit){
        android.widget.TextView text=ProductUi.text(a,label+" · "+value+unit,15,DesignTokens.TEXT,true);form.addView(text);
        android.widget.SeekBar bar=new android.widget.SeekBar(a);bar.setMax(max-min);bar.setProgress(value-min);bar.setContentDescription(label);form.addView(bar,new LinearLayout.LayoutParams(-1,dp(a,48)));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(android.widget.SeekBar b,int n,boolean user){text.setText(label+" · "+(n+min)+unit);}public void onStartTrackingTouch(android.widget.SeekBar b){}public void onStopTrackingTouch(android.widget.SeekBar b){}});
        return bar;
    }
    // Android view IDs are opaque; preference values are independent of them.
    private static int selectedHapticMode(android.widget.RadioButton[] options){
        for(int i=0;i<options.length;i++)if(options[i].isChecked())return i;
        return TouchHaptics.NORMAL;
    }
    private static void tuning(Activity a,Target target){
        ControlTuning old=target.tuning();LinearLayout form=SettingsUi.form(a);
        form.addView(ProductUi.text(a,"Max video preserves your controls. Manually changing side zone width can resize and reposition controls; use this only if you want to change their layout.",14,DesignTokens.SECONDARY,false));
        android.widget.SeekBar rail=slider(a,form,"Side zone width",ControlTuning.MIN_RAIL,ControlTuning.MAX_RAIL,old.railPercent,"%");
        android.widget.SeekBar hit=slider(a,form,"Touch forgiveness",0,12,old.hitDp," dp");
        form.addView(ProductUi.text(a,"0 = exact targets; higher values expand acquisition and stabilize a held button. Slide onto another button to switch.",13,DesignTokens.SECONDARY,false));
        android.widget.Switch thumb=new android.widget.Switch(a);thumb.setText("Thumb contact assistance");thumb.setTextColor(DesignTokens.TEXT);thumb.setChecked(old.thumbAssist);form.addView(thumb);
        form.addView(ProductUi.text(a,"Optional: recover near misses on action buttons using the reported finger contact size. Exact hits win; ambiguous touches are ignored. Requires nonzero touch forgiveness and compatible touchscreen data.",13,DesignTokens.SECONDARY,false));
        android.widget.SeekBar flash=slider(a,form,"Short-tap highlight",0,150,old.flashMs," ms");
        android.widget.Switch floatingPad=new android.widget.Switch(a);floatingPad.setText("Floating D-pad");floatingPad.setTextColor(DesignTokens.TEXT);floatingPad.setChecked(old.floatingDpad);form.addView(floatingPad);
        form.addView(ProductUi.text(a,"Touch near the D-pad to set a neutral origin, then move your thumb. The direction stays owned by that finger until release.",13,DesignTokens.SECONDARY,false));
        android.widget.SeekBar dead=slider(a,form,"D-pad dead zone",5,20,old.dpadDead,"%");
        android.widget.Switch floatingStick=new android.widget.Switch(a);floatingStick.setText("Floating analog stick (PSP)");floatingStick.setTextColor(DesignTokens.TEXT);floatingStick.setChecked(old.floatingStick);
        if(a instanceof PspPlayerActivity)form.addView(floatingStick);
        form.addView(ProductUi.text(a,"Touch haptics",15,DesignTokens.TEXT,true));
        android.widget.RadioGroup haptic=new android.widget.RadioGroup(a);
        String[] modes={"Standard · click and lighter transitions","Subtle · light ticks only","Off"};
        android.widget.RadioButton[] hapticOptions=new android.widget.RadioButton[modes.length];
        for(int i=0;i<modes.length;i++){
            android.widget.RadioButton item=new android.widget.RadioButton(a);
            item.setId(View.generateViewId());
            item.setText(modes[i]);item.setTextColor(DesignTokens.TEXT);item.setMinHeight(dp(a,48));
            hapticOptions[i]=item;haptic.addView(item);
        }
        haptic.check(hapticOptions[old.hapticMode].getId());form.addView(haptic);
        android.widget.Switch release=new android.widget.Switch(a);release.setText("Feedback on release");release.setTextColor(DesignTokens.TEXT);release.setChecked(old.hapticRelease);form.addView(release);
        form.addView(ProductUi.text(a,"Uses Android touch feedback. The console vibration setting remains the master switch. No repeated vibration while holding or moving the analog stick.",13,DesignTokens.SECONDARY,false));
        Button tryHaptic=ProductUi.button(a,"Test feedback",v->{int mode=selectedHapticMode(hapticOptions);if(mode!=TouchHaptics.OFF)TouchHapticUi.play(v,mode==TouchHaptics.SOFT?TouchHaptics.TICK:TouchHaptics.CLICK);});form.addView(tryHaptic);
        android.widget.Switch preview=new android.widget.Switch(a);preview.setText("Show touch target outlines");preview.setTextColor(DesignTokens.TEXT);preview.setChecked(target.preview());form.addView(preview);
        new AlertDialog.Builder(a).setTitle("Layout tuning").setView(SettingsUi.scroll(form))
            .setNegativeButton("Cancel",null).setNeutralButton("Defaults",(x,y)->{target.tuning(ControlTuning.DEFAULT);target.preview(preview.isChecked());})
            .setPositiveButton("Apply",(x,y)->{target.tuning(new ControlTuning(ControlTuning.MIN_RAIL+rail.getProgress(),hit.getProgress(),flash.getProgress(),floatingPad.isChecked(),floatingStick.isChecked(),5+dead.getProgress(),selectedHapticMode(hapticOptions),release.isChecked(),thumb.isChecked()));target.preview(preview.isChecked());}).show();
    }
    static void hitGuide(Canvas canvas,Paint paint,PspSeparatedLayout.Rect r,PspSeparatedLayout.Rect lane,float requested,float density,boolean circle){
        float margin=SmartTouch.acquire(new SmartTouch.Target(circle?SmartTouch.STICK:1,r),requested,density);
        canvas.save();canvas.clipRect(lane.left,lane.top,lane.right,lane.bottom);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f);paint.setColor(0xdda6efd0);
        if(circle)canvas.drawCircle(r.cx(),r.cy(),r.width()/2+margin,paint);
        else canvas.drawRoundRect(r.left-margin,r.top-margin,r.right+margin,r.bottom+margin,margin,margin,paint);
        paint.setStyle(Paint.Style.FILL);canvas.restore();
    }
    private static void chooseScope(Activity a,Target target){
        if(!target.gameProfileAvailable()){target.finish(LayoutProfile.Scope.CONSOLE);return;}
        new AlertDialog.Builder(a).setTitle("Save layout")
            .setItems(new String[]{"This game only","Console default · use for this game too","Use console default · discard edits"},(d,i)->{
                if(i==0)target.finish(LayoutProfile.Scope.GAME);
                else if(i==1)new AlertDialog.Builder(a).setTitle("Change console default?")
                    .setMessage("Games without their own layout will inherit this layout. This game's override will be removed; other games' overrides are kept.")
                    .setPositiveButton("Save default",(x,y)->target.finish(LayoutProfile.Scope.CONSOLE)).setNegativeButton("Cancel",null).show();
                else new AlertDialog.Builder(a).setTitle("Use console default?")
                    .setMessage("Discard current edits and remove this game's layout override. Other games and the console default are unchanged.")
                    .setPositiveButton("Use default",(x,y)->target.finish(LayoutProfile.Scope.INHERIT)).setNegativeButton("Cancel",null).show();
            }).setNegativeButton("Keep editing",null).show();
    }
    private static String gridLabel(int n){return n==0?"Grid: Free":n==20?"Grid: 5%":n==50?"Grid: 2%":n==200?"Grid: 0.5%":"Grid: 1%";}
    static void grid(Canvas canvas,Paint paint,int w,int h,int divisions,float cx,float cy){
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);
        int n=LayoutEditModel.grid(divisions);
        if(n>0){
            // Fine lines remain subtle; major guides every 10% stay readable.
            for(int i=1;i<n;i++){
                boolean major=i%(n/10)==0;paint.setColor(major?0x487fa7d9:n>=100?0x167fa7d9:0x287fa7d9);
                float x=(float)w*i/n,y=(float)h*i/n;
                if(major||w/(float)n>=2)canvas.drawLine(x,0,x,h,paint);
                if(major||h/(float)n>=2)canvas.drawLine(0,y,w,y,paint);
            }
        }
        if(cx>=0&&cy>=0){paint.setColor(0x99a9c7ff);canvas.drawLine(cx,0,cx,h,paint);canvas.drawLine(0,cy,w,cy,paint);}
        paint.setStyle(Paint.Style.FILL);
    }
}
