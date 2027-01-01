package io.openemu.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

/** Native metadata screen. Only explicit public metadata refresh; no
 * automatic acquisition or permission inference from provider listing. */
public final class StoreGameActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private TextView title,status,metadata;
    private Button refresh;
    private StorePlatform platform;
    private String source,page;
    static Intent intent(android.content.Context c,StorePlatform p,String provider,String title,String url){
        Intent i=new Intent(c,StoreGameActivity.class);
        i.putExtra("platform",p.id);i.putExtra("provider",provider);i.putExtra("title",title);i.putExtra("page",url);
        return i;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        platform=StorePlatform.fromId(getIntent().getStringExtra("platform"));source=getIntent().getStringExtra("provider");
        page=getIntent().getStringExtra("page");if(page==null)page="";
        String name=getIntent().getStringExtra("title");if(name==null||name.isEmpty())name="Game details";
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        int p=ProductUi.dp(this,20);root.setPadding(p,p,p,p);root.setBackgroundColor(DesignTokens.BACKGROUND);
        root.addView(ProductUi.text(this,"Game details",18,DesignTokens.SECONDARY,true));
        title=ProductUi.text(this,name,28,DesignTokens.TEXT,true);root.addView(title);
        root.addView(ProductUi.text(this,platform.label+" · "+(ProviderRegistry.ROMS.equals(source)?"ROMsGames":"CoolROM"),15,DesignTokens.SECONDARY,false));
        LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);info.setPadding(p,p,p,p);
        info.setBackground(ProductUi.shape(this,DesignTokens.SURFACE,DesignTokens.CARD_RADIUS,true));
        metadata=ProductUi.text(this,"Region / language: Not verified\nFile size: Not verified\nRating: Not verified",16,DesignTokens.TEXT,false);info.addView(metadata);
        root.addView(info,new LinearLayout.LayoutParams(-1,-2));
        status=ProductUi.text(this,"Catalog metadata only. File availability and distribution permission are not verified.",13,DesignTokens.SECONDARY,false);root.addView(status);
        refresh=ProductUi.button(this,"Refresh public metadata",v->refresh());ProductUi.primary(refresh);root.addView(refresh);
        boolean supported=ProviderRegistry.ROMS.equals(source)&&new RomsGamesProvider(platform).acceptsDetail(page);
        refresh.setEnabled(supported);
        if(!supported)status.setText("Detail refresh unavailable for this source or older index entry. Refresh its catalog first.");
        root.addView(ProductUi.button(this,"Browse console",v->{
            Intent i=new Intent(this,RomCatalogActivity.class);i.putExtra("platform",platform.id);i.putExtra("provider",source);startActivity(i);
        }));
        root.addView(ProductUi.button(this,"Close",v->finish()));
        ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);
    }
    private void refresh(){
        RomsGamesProvider provider=new RomsGamesProvider(platform);
        if(!ProviderRegistry.ROMS.equals(source)||!provider.acceptsDetail(page))return;
        refresh.setEnabled(false);status.setText("Reading public metadata…");
        job=worker.submit(()->{
            try{
                StoreGameMetadata m=StoreGameMetadata.parseRomsGames(RomsGamesAccess.fetch(page),provider,page);
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    title.setText(m.title);
                    metadata.setText("Region / language: "+value(m.locale)+"\nFile size: "+value(m.size)+"\nRating: "+
                        (m.rating.isEmpty()?"Not provided":m.rating+" / 5"+(m.votes.isEmpty()?"":" ("+m.votes+" ratings)")));
                    status.setText("Provider-reported metadata. File availability and permission are not verified.");
                    refresh.setEnabled(true);
                });
            }catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){status.setText("Metadata unavailable. Existing title retained.");refresh.setEnabled(true);}});}
        });
    }
    private static String value(String v){return v.isEmpty()?"Not provided":v;}
    @Override protected void onDestroy(){if(job!=null)job.cancel(true);worker.shutdownNow();super.onDestroy();}
}
