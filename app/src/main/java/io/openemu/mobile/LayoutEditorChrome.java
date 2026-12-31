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
        tools.addView(button(a,target.customLayout()?"Game layout":"Console layout","Current layout source",v->new AlertDialog.Builder(a).setTitle("Layout profile").setMessage(target.customLayout()?"This game has a custom layout. Done lets you keep the override, change the console default or return to inheritance.":"This game inherits the console layout. Done lets you save a game-only override or change the default.").setPositiveButton("OK",null).show()));
        tools.addView(button(a,"Select","Select layout element",v->new AlertDialog.Builder(a).setTitle("Select layout element").setItems(target.names(),(d,i)->target.select(i)).show()));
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
