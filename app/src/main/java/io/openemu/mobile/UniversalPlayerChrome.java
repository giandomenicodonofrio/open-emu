package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import java.util.List;

/** Shared Android player chrome. Activities keep ownership of core lifecycle. */
final class UniversalPlayerChrome {
    interface Selection {void selected(PlayerMenuModel.Action action);}
    private static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    static Button attachMenu(Activity a,FrameLayout root,View.OnClickListener click){
        Button b=new Button(a);b.setText("⋯");b.setAllCaps(false);b.setTextSize(25);b.setTextColor(Color.WHITE);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);
        b.setBackground(ProductUi.ripple(a,0xd9242a35,DesignTokens.CONTROL_RADIUS,false));
        b.setContentDescription("Player menu: pause, controls, performance and library");
        b.setOnClickListener(click);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(a,48),dp(a,48),Gravity.TOP|Gravity.RIGHT);
        lp.topMargin=dp(a,4);lp.rightMargin=dp(a,4);root.addView(b,lp);return b;
    }
    static AlertDialog menu(Activity a,String title,String system,PlayerMenuModel.State state,Selection selection){
        List<PlayerMenuModel.Entry> entries=PlayerMenuModel.entries(state);
        String[] labels=new String[entries.size()];for(int i=0;i<labels.length;i++)labels[i]=entries.get(i).label;
        final PlayerMenuModel.Action[] action={PlayerMenuModel.Action.CANCEL};
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(title+"\n"+system+" · "+(state.ready?"Paused":"Preparing game"))
            .setItems(labels,(d,i)->action[0]=entries.get(i).action)
            .setNegativeButton("Close",null).create();
        // Dispatch only once and only after the parent dialog has dismissed.
        // Nested settings cannot accidentally resume a game behind the menu.
        dialog.setOnDismissListener(d->{if(!a.isFinishing()&&!a.isDestroyed())selection.selected(action[0]);});
        return dialog;
    }
}
