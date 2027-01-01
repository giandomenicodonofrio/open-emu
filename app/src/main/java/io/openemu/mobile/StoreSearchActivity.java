package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.*;
import android.text.*;
import android.view.View;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.*;

/** Offline metadata search, independent of provider network availability. */
public final class StoreSearchActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService artworkWorker=Executors.newSingleThreadExecutor();
    private Future<?> artworkJob;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private StoreCatalogDatabase database;
    private Spinner source,system;
    private EditText search;
    private LinearLayout rows;
    private TextView status;
    private Button previous,next;
    private int offset,generation;
    private boolean ready,closed;
    private int seedFailures;
    private final Runnable debounce=()->request(true);
    @Override public void onCreate(Bundle state){
        super.onCreate(state);database=new StoreCatalogDatabase(this);
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(DesignTokens.BACKGROUND);
        int p=ProductUi.dp(this,20);shell.setPadding(p,p,p,p);
        shell.addView(ProductUi.text(this,"Search Store",28,DesignTokens.TEXT,true));
        shell.addView(ProductUi.text(this,"Search locally indexed pages across providers and consoles. Availability is not verified.",14,DesignTokens.SECONDARY,false));
        search=new EditText(this);search.setSingleLine(true);search.setHint("Search titles");search.setContentDescription("Search catalog titles");
        search.setTextColor(DesignTokens.TEXT);search.setHintTextColor(DesignTokens.SECONDARY);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(CatalogIndexPolicy.MAX_QUERY)});
        shell.addView(search);
        source=picker(shell,new String[]{"All providers","ROMsGames","CoolROM"},"Filter provider");
        String[] consoles=new String[StorePlatform.values().length+1];consoles[0]="All consoles";
        for(int i=1;i<consoles.length;i++)consoles[i]=StorePlatform.values()[i-1].label;
        system=picker(shell,consoles,"Filter console");
        status=ProductUi.text(this,"Indexing saved pages…",13,DesignTokens.SECONDARY,false);shell.addView(status);
        ScrollView scroll=new ScrollView(this);rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);
        previous=ProductUi.button(this,"Previous",v->{if(offset>=CatalogIndexPolicy.PAGE_SIZE){offset-=CatalogIndexPolicy.PAGE_SIZE;request(false);}});
        next=ProductUi.button(this,"Next",v->{offset+=CatalogIndexPolicy.PAGE_SIZE;request(false);});
        nav.addView(previous,new LinearLayout.LayoutParams(0,-2,1));nav.addView(next,new LinearLayout.LayoutParams(0,-2,1));shell.addView(nav);
        shell.addView(ProductUi.button(this,"Close",v->finish()));setContentView(shell);previous.setEnabled(false);next.setEnabled(false);
        if(state!=null){search.setText(state.getString("query",""));source.setSelection(state.getInt("source",0));system.setSelection(state.getInt("system",0));}
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){schedule();}
            public void afterTextChanged(Editable e){}
        });
        AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){schedule();}
            public void onNothingSelected(AdapterView<?> parent){}
        };
        source.setOnItemSelectedListener(listener);system.setOnItemSelectedListener(listener);
        worker.execute(()->{
            int failed=database.seed(getFilesDir());
            runOnUiThread(()->{if(!closed){ready=true;seedFailures=failed;request(true);}});
        });
    }
    private Spinner picker(LinearLayout root,String[] labels,String desc){
        Spinner picker=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);picker.setAdapter(a);picker.setContentDescription(desc);
        root.addView(picker,new LinearLayout.LayoutParams(-1,ProductUi.dp(this,48)));return picker;
    }
    private void schedule(){
        if(closed)return;generation++;previous.setEnabled(false);next.setEnabled(false);
        handler.removeCallbacks(debounce);handler.postDelayed(debounce,250);
    }
    private void request(boolean reset){
        if(closed||!ready)return;if(reset)offset=0;
        int token=++generation,skip=offset,sp=source.getSelectedItemPosition(),sy=system.getSelectedItemPosition();
        String id=sp==1?ProviderRegistry.ROMS:sp==2?ProviderRegistry.COOL:null;
        StorePlatform platform=sy>0?StorePlatform.values()[sy-1]:null;
        String q=search.getText().toString();
        previous.setEnabled(false);next.setEnabled(false);
        worker.execute(()->{
            try{
                List<StoreCatalogDatabase.Hit> hits=database.search(q,id,platform,skip);
                runOnUiThread(()->{if(!closed&&generation==token)show(hits,skip);});
            }catch(RuntimeException e){runOnUiThread(()->{if(!closed&&generation==token){rows.removeAllViews();status.setText("Catalog index unavailable. Refresh a provider and try again.");previous.setEnabled(skip>0);}});}
        });
    }
    private void show(List<StoreCatalogDatabase.Hit> hits,int skip){
        if(artworkJob!=null)artworkJob.cancel(true);
        rows.removeAllViews();int count=Math.min(hits.size(),CatalogIndexPolicy.PAGE_SIZE);
        List<ImageView> covers=new ArrayList<>();int token=generation;
        status.setText((count==0?"No indexed results. Browse and refresh a console catalog first.":"Results "+(skip+1)+"–"+(skip+count)+" · Cached metadata")+(seedFailures>0?" · "+seedFailures+" saved pages could not be indexed":""));
        for(int i=0;i<count;i++){
            StoreCatalogDatabase.Hit hit=hits.get(i);
            String label=ProviderRegistry.ROMS.equals(hit.provider)?"ROMsGames":"CoolROM";
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int p=ProductUi.dp(this,12);card.setPadding(p,p,p,p);card.setBackground(ProductUi.shape(this,DesignTokens.SURFACE,DesignTokens.CARD_RADIUS,true));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=ProductUi.dp(this,8);rows.addView(card,lp);
            ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageResource(android.R.drawable.ic_menu_gallery);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            image.setBackground(ProductUi.shape(this,DesignTokens.ELEVATED,DesignTokens.CONTROL_RADIUS,false));
            LinearLayout.LayoutParams imageLp=new LinearLayout.LayoutParams(ProductUi.dp(this,64),ProductUi.dp(this,80));imageLp.rightMargin=ProductUi.dp(this,12);card.addView(image,imageLp);covers.add(image);
            LinearLayout text=new LinearLayout(this);text.setOrientation(LinearLayout.VERTICAL);card.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            text.addView(ProductUi.text(this,hit.title,16,DesignTokens.TEXT,true));
            text.addView(ProductUi.text(this,hit.platform.label+" · "+label,13,DesignTokens.SECONDARY,false));
            card.setContentDescription(hit.title+", "+hit.platform.label+", "+label+", cached metadata");
            card.setFocusable(true);card.setOnClickListener(v->startActivity(StoreGameActivity.intent(this,hit.platform,hit.provider,hit.title,hit.sourceUrl,hit.artwork)));
        }
        artworkJob=artworkWorker.submit(()->{
            for(int i=0;i<covers.size()&&!Thread.currentThread().isInterrupted();i++){
                StoreCatalogDatabase.Hit hit=hits.get(i);ImageView target=covers.get(i);
                android.graphics.Bitmap bitmap=StoreArtworkCache.cached(this,hit.provider,hit.artwork,160);
                if(bitmap!=null)runOnUiThread(()->{
                    if(!closed&&generation==token)target.setImageBitmap(bitmap);else bitmap.recycle();
                });
            }
        });
        previous.setEnabled(skip>0);next.setEnabled(hits.size()>CatalogIndexPolicy.PAGE_SIZE);
    }
    @Override protected void onResume(){super.onResume();if(ready)schedule();}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("query",search.getText().toString());out.putInt("source",source.getSelectedItemPosition());out.putInt("system",system.getSelectedItemPosition());
    }
    @Override protected void onDestroy(){
        closed=true;if(artworkJob!=null)artworkJob.cancel(true);artworkWorker.shutdownNow();handler.removeCallbacksAndMessages(null);worker.execute(()->database.close());worker.shutdown();super.onDestroy();
    }
}
