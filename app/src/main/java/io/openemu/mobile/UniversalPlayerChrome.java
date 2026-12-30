package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/** Shared grouped pause panel. Activities retain core ownership. */
final class UniversalPlayerChrome {
    interface Selection {void selected(PlayerMenuModel.Action action);}
    private static int dp(Activity a,int n){return ProductUi.dp(a,n);}
    static Button attachMenu(Activity a,FrameLayout root,View.OnClickListener click){
        Button b=ProductUi.button(a,"Ⅱ",click);b.setTextSize(22);b.setPadding(0,0,0,0);
        b.setBackground(ProductUi.ripple(a,0xd9242a35,DesignTokens.CONTROL_RADIUS,true));
        b.setContentDescription("Pause and open player menu");
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(a,48),dp(a,48),Gravity.TOP|Gravity.RIGHT);
        lp.topMargin=dp(a,4);lp.rightMargin=dp(a,4);root.addView(b,lp);return b;
    }
    static AlertDialog menu(Activity a,String title,String system,PlayerMenuModel.State state,Selection selection){
        List<PlayerMenuModel.Entry> entries=PlayerMenuModel.entries(state);
        final PlayerMenuModel.Action[] action={PlayerMenuModel.Action.CANCEL};
        LinearLayout content=SettingsUi.form(a);
        TextView tag=ProductUi.text(a,system+" · "+(state.ready?"Paused":"Preparing game"),13,DesignTokens.ACCENT,true);content.addView(tag);
        TextView name=ProductUi.text(a,title,24,DesignTokens.TEXT,true);name.setPadding(0,dp(a,6),0,dp(a,12));content.addView(name);
        AlertDialog dialog=new AlertDialog.Builder(a).setView(SettingsUi.scroll(content)).setNegativeButton("Close",null).create();
        for(PlayerMenuModel.Entry e:entries)if(e.action==PlayerMenuModel.Action.RESUME){
            Button resume=ProductUi.button(a,"Resume game",v->{action[0]=e.action;dialog.dismiss();});ProductUi.primary(resume);content.addView(resume,new LinearLayout.LayoutParams(-1,-2));
        }
        String[] groups={"Session","Controls","Audio & video","Diagnostics","Library"};
        for(PlayerMenuModel.Group group:PlayerMenuModel.Group.values()){
            boolean heading=false;
            for(PlayerMenuModel.Entry e:entries){
                if(e.action==PlayerMenuModel.Action.RESUME||PlayerMenuModel.group(e.action)!=group)continue;
                if(!heading){SettingsUi.section(content,groups[group.ordinal()]);heading=true;}
                View item;
                if(e.action==PlayerMenuModel.Action.EXIT){
                    Button exit=ProductUi.button(a,e.label,v->{action[0]=e.action;dialog.dismiss();});ProductUi.danger(exit);item=exit;
                }else item=SettingsUi.row(a,e.label,null,v->{action[0]=e.action;dialog.dismiss();});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(a,4);content.addView(item,lp);
            }
        }
        // Animate only dialog content, never the underlying game surface.
        if(dialog.getWindow()!=null)dialog.getWindow().setWindowAnimations(0);
        dialog.setOnShowListener(d->MotionUi.panel(a,content));
        // Dispatch after dismissal, preserving the previous pause state on cancellation.
        dialog.setOnDismissListener(d->{MotionUi.finish(content);if(!a.isFinishing()&&!a.isDestroyed())selection.selected(action[0]);});
        return dialog;
    }
}
