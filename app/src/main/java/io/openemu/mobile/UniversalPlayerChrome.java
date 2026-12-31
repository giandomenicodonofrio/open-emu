package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Compact game-first pause dashboard. Only the chosen action reaches the player. */
final class UniversalPlayerChrome {
    interface TabSelection {void accept(int tab);}
    interface Selection {void selected(PlayerMenuModel.Action action);}
    private static int dp(Activity a,int n){return ProductUi.dp(a,n);}
    static Button attachMenu(Activity a,FrameLayout root,View.OnClickListener click){
        Button b=ProductUi.button(a,"Ⅱ",click);b.setTextSize(22);b.setPadding(0,0,0,0);
        b.setBackground(ProductUi.ripple(a,0xff242a35,DesignTokens.CONTROL_RADIUS,true));
        b.setContentDescription("Pause and open player menu");
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(a,48),dp(a,48),Gravity.TOP|Gravity.RIGHT);
        lp.topMargin=dp(a,4);lp.rightMargin=dp(a,4);root.addView(b,lp);return b;
    }
    private static LinearLayout vertical(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private static LinearLayout row(Activity a){LinearLayout l=new LinearLayout(a);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private static int rank(PlayerMenuModel.Action action,PlayerMenuModel.Action[] priority){
        for(int i=0;i<priority.length;i++)if(action==priority[i])return i;
        return priority.length;
    }
    private static String detail(PlayerMenuModel.Action action){
        switch(action){
            case EDIT:return "Move or resize the screen and buttons";
            case LAYOUT:return "Switch display and touch-control arrangement";
            case TOUCH:return "Use a physical controller or touch buttons";
            case SAVES:return "Manage game progress";
            case QUICK_SAVE:return "Store the current game in slot 1";
            case QUICK_LOAD:return "Restore slot 1 after confirmation";
            case SETTINGS:return "Tune display or touch response";
            case REPORT:return "Inspect recent performance measurements";
            case VIDEO:return "Switch GPU presentation path";
            default:return null;
        }
    }
    static AlertDialog menu(Activity a,String title,String system,PlayerMenuModel.State state,Selection selection){
        List<PlayerMenuModel.Entry> entries=PlayerMenuModel.entries(state);
        final PlayerMenuModel.Action[] action={PlayerMenuModel.Action.CANCEL};
        LinearLayout content=vertical(a);content.setPadding(dp(a,12),dp(a,10),dp(a,12),dp(a,10));
        content.setBackground(ProductUi.shape(a,DesignTokens.BACKGROUND,20,true));
        LinearLayout header=row(a),words=vertical(a);
        TextView tag=ProductUi.text(a,system+"  ·  "+(state.ready?"PAUSED":"PREPARING"),12,DesignTokens.ACCENT,true);
        TextView name=ProductUi.text(a,title,20,DesignTokens.TEXT,true);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(tag);words.addView(name);header.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        AlertDialog dialog=new AlertDialog.Builder(a).setView(content).create();
        Button close=ProductUi.button(a,"×",v->dialog.dismiss());close.setTextSize(22);close.setContentDescription("Close pause menu");
        header.addView(close,new LinearLayout.LayoutParams(dp(a,48),dp(a,48)));content.addView(header);
        LinearLayout tabs=row(a);HorizontalScrollView strip=new HorizontalScrollView(a);strip.setHorizontalScrollBarEnabled(false);strip.addView(tabs);
        LinearLayout.LayoutParams stripLp=new LinearLayout.LayoutParams(-1,-2);stripLp.topMargin=dp(a,8);content.addView(strip,stripLp);
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);LinearLayout items=vertical(a);scroll.addView(items);
        int height=a.getResources().getConfiguration().screenHeightDp;
        int available=Math.max(76,Math.min(340,height-192));
        LinearLayout.LayoutParams scrollLp=new LinearLayout.LayoutParams(-1,dp(a,available));scrollLp.topMargin=dp(a,8);content.addView(scroll,scrollLp);
        final String[] names={"Quick","Controls","Audio/video","Advanced"};
        final ArrayList<Button> chips=new ArrayList<>();
        final TabSelection render=tab->{
            for(int i=0;i<chips.size();i++){Button b=chips.get(i);boolean active=i==tab;b.setSelected(active);b.setTextColor(active?DesignTokens.ON_ACCENT:DesignTokens.SECONDARY);b.setBackground(ProductUi.ripple(a,active?DesignTokens.ACCENT:DesignTokens.SURFACE,12,false));}
            items.removeAllViews();
            List<PlayerMenuModel.Entry> ordered=new ArrayList<>(entries);
            if(tab==0){
                final PlayerMenuModel.Action[] priority={PlayerMenuModel.Action.QUICK_SAVE,PlayerMenuModel.Action.QUICK_LOAD,PlayerMenuModel.Action.SAVES,PlayerMenuModel.Action.LAYOUT,PlayerMenuModel.Action.EDIT,PlayerMenuModel.Action.TOUCH,PlayerMenuModel.Action.AUDIO,PlayerMenuModel.Action.PAUSE};
                java.util.Collections.sort(ordered,(x,y)->Integer.compare(rank(x.action,priority),rank(y.action,priority)));
            }
            for(PlayerMenuModel.Entry e:ordered){
                if(e.action==PlayerMenuModel.Action.RESUME||e.action==PlayerMenuModel.Action.EXIT)continue;
                PlayerMenuModel.Group group=PlayerMenuModel.group(e.action);
                boolean visible=tab==0?PlayerMenuModel.quick(e.action):tab==1?group==PlayerMenuModel.Group.CONTROLS:tab==2?group==PlayerMenuModel.Group.AUDIO_VIDEO:group==PlayerMenuModel.Group.DIAGNOSTICS||group==PlayerMenuModel.Group.SESSION&&!PlayerMenuModel.quick(e.action);
                if(!visible)continue;
                View item=SettingsUi.row(a,e.label,tab==0?null:detail(e.action),v->{action[0]=e.action;dialog.dismiss();});
                item.setMinimumHeight(dp(a,48));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(a,4);items.addView(item,lp);
            }
            if(items.getChildCount()==0)items.addView(ProductUi.text(a,state.ready?"No options in this section":"Game is still preparing.",14,DesignTokens.SECONDARY,false));
            scroll.scrollTo(0,0);
        };
        for(int i=0;i<names.length;i++){final int index=i;Button b=ProductUi.button(a,names[i],v->render.accept(index));b.setContentDescription(names[i]+" pause menu options");chips.add(b);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(a,48));lp.rightMargin=dp(a,4);tabs.addView(b,lp);}
        render.accept(0);
        LinearLayout footer=row(a);LinearLayout.LayoutParams footLp=new LinearLayout.LayoutParams(-1,-2);footLp.topMargin=dp(a,8);
        Button exit=ProductUi.button(a,"Library",v->{action[0]=PlayerMenuModel.Action.EXIT;dialog.dismiss();});ProductUi.danger(exit);exit.setContentDescription("Return to library");
        footer.addView(exit,new LinearLayout.LayoutParams(dp(a,96),-2));
        if(state.ready){Button resume=ProductUi.button(a,"▶  Resume game",v->{action[0]=PlayerMenuModel.Action.RESUME;dialog.dismiss();});ProductUi.primary(resume);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(a,8);footer.addView(resume,lp);}
        content.addView(footer,footLp);
        dialog.setOnShowListener(d->{
            Window window=dialog.getWindow();
            if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setWindowAnimations(0);window.setDimAmount(.60f);
                int width=a.getResources().getConfiguration().screenWidthDp;
                window.setLayout(dp(a,Math.max(220,Math.min(560,width-20))),-2);}
            MotionUi.panel(a,content);
        });
        dialog.setOnDismissListener(d->{MotionUi.finish(content);if(!a.isFinishing()&&!a.isDestroyed())selection.selected(action[0]);});
        return dialog;
    }
}
