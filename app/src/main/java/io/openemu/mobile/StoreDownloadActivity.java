package io.openemu.mobile;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Queue history and explicit controls; never displays source URLs. */
public final class StoreDownloadActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LinearLayout rows;
    private TextView status;
    private String previous="";
    private final Runnable tick=new Runnable(){public void run(){render();handler.postDelayed(this,1500);}};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        int p=ProductUi.dp(this,20);root.setPadding(p,p,p,p);root.setBackgroundColor(DesignTokens.BACKGROUND);
        root.addView(ProductUi.text(this,"Download Manager",28,DesignTokens.TEXT,true));
        root.addView(ProductUi.text(this,"Authorized files · All eight systems · One transfer at a time",14,DesignTokens.SECONDARY,false));
        status=ProductUi.text(this,"",13,DesignTokens.SECONDARY,false);root.addView(status);
        Button run=button(root,"Start queued / recover interrupted",()->startQueue());ProductUi.primary(run);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            button(root,"Enable download notifications",()->requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7404));
        button(root,"Clear finished history",()->action(()->StoreDownloadQueue.clearFinished(getFilesDir())));
        rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);root.addView(rows);
        button(root,"Close",this::finish);
        ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);
    }
    private interface Operation{void run()throws IOException;}
    private void action(Operation op){
        try{op.run();previous="";render();}catch(IOException e){status.setText(e.getMessage());}
    }
    private void startQueue(){
        try{StoreDownloadService.start(this);status.setText("Queue start requested");}
        catch(RuntimeException e){status.setText("Android could not start transfer service. Jobs remain queued.");}
    }
    private Button button(LinearLayout parent,String title,Runnable run){
        Button b=ProductUi.button(this,title,v->run.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=ProductUi.dp(this,8);parent.addView(b,lp);return b;
    }
    private void render(){
        try{
            List<StoreDownloadQueue.Job> jobs=StoreDownloadQueue.list(getFilesDir());StringBuilder signature=new StringBuilder();
            for(StoreDownloadQueue.Job j:jobs)signature.append(j.id).append(j.state).append(j.bytes).append(j.total).append(j.message);
            String current=signature.toString();if(current.equals(previous)&&rows.getChildCount()>0)return;previous=current;
            rows.removeAllViews();
            if(jobs.isEmpty()){rows.addView(ProductUi.text(this,"No downloads in the queue",15,DesignTokens.SECONDARY,false));return;}
            for(StoreDownloadQueue.Job j:jobs){
                LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
                int p=ProductUi.dp(this,12);card.setPadding(p,p,p,p);card.setBackground(ProductUi.shape(this,DesignTokens.SURFACE,DesignTokens.CARD_RADIUS,true));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=ProductUi.dp(this,8);rows.addView(card,lp);
                card.addView(ProductUi.text(this,j.title,18,DesignTokens.TEXT,true));
                card.addView(ProductUi.text(this,j.platform.label+" · "+j.state.name(),14,DesignTokens.SECONDARY,false));
                if(j.state==StoreDownloadQueue.State.RUNNING||j.state==StoreDownloadQueue.State.VERIFIED){
                    ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
                    bar.setIndeterminate(j.total<=0);if(j.total>0){bar.setMax(100);bar.setProgress((int)Math.min(100,j.bytes*100/j.total));}card.addView(bar);
                    card.addView(ProductUi.text(this,(j.bytes/1048576)+" MiB"+(j.total>0?" / "+j.total/1048576+" MiB":""),13,DesignTokens.SECONDARY,false));
                }
                if(!j.message.isEmpty())card.addView(ProductUi.text(this,j.message,13,DesignTokens.SECONDARY,false));
                if(j.active())button(card,"Cancel",()->action(()->{StoreDownloadQueue.cancel(getFilesDir(),j.id);StoreDownloadService.interrupt(j.id);}));
                else if(j.state==StoreDownloadQueue.State.VERIFIED){
                    File file=new File(UniversalRomDownload.folder(getFilesDir(),j.platform),j.sha+"."+j.ext);
                    if(file.isFile())button(card,"Open console downloads",()->{
                        Intent i=new Intent(this,RomCatalogActivity.class);i.putExtra("mode","downloads");i.putExtra("platform",j.platform.id);startActivity(i);
                    });
                    else card.addView(ProductUi.text(this,"File imported or removed from downloads",13,DesignTokens.SECONDARY,false));
                }else button(card,"Retry from beginning",()->action(()->{StoreDownloadQueue.retry(getFilesDir(),j.id);startQueue();}));
            }
        }catch(IOException e){status.setText("Queue unavailable: "+e.getMessage());}
    }
    @Override protected void onResume(){super.onResume();previous="";handler.post(tick);}
    @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
}
