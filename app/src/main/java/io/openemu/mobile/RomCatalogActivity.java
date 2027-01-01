package io.openemu.mobile;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import android.text.TextWatcher;
import android.text.Editable;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Catalog snapshots and authorized file acquisition are independent of the PS2 core. */
public final class RomCatalogActivity extends Activity {
    private static final int HTML=701, EXPORT=702, FEED=703;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private StorePlatform platform=StorePlatform.PS2;
    private RomProvider provider=new CoolRomProvider();
    private Spinner providerPicker;
    private String nextPage="";
    private Button nextPageButton;
    private Spinner platformPicker;
    private CoolRomDiscovery discovery;
    private TextView coverage;
    private final List<RomProvider.Entry> entries=new ArrayList<>();
    private TextView status,results,stored,coolStatus;
    private LinearLayout catalogRows;
    private final List<AuthorizedRomFeed.Entry> feedEntries=new ArrayList<>();
    private Button load,download,export,cancel,remove,loadFeed,onlineFeed,addToLibrary,chooseDownload,refreshCool;
    private EditText search,url,sha,titleField;
    private CheckBox rights;
    private File selected;
    private boolean busy;
    private volatile Thread downloadThread;
    private volatile boolean cancelRequested;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        platform=StorePlatform.fromId(state==null?getIntent().getStringExtra("platform"):state.getString("platform"));
        provider=ProviderRegistry.create(state==null?ProviderRegistry.defaultId(platform):state.getString("provider",ProviderRegistry.defaultId(platform)),platform);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(20*getResources().getDisplayMetrics().density);root.setPadding(p,p,p,p);
        root.setBackgroundColor(DesignTokens.BACKGROUND);
        TextView title=ProductUi.text(this,"Store",30,DesignTokens.TEXT,true);root.addView(title);
        root.addView(ProductUi.text(this,"Browse and download authorized games",15,DesignTokens.SECONDARY,false));
        TextView providerLabel=ProductUi.text(this,"Catalog provider",20,DesignTokens.TEXT,true);root.addView(providerLabel);
        providerPicker=new Spinner(this);
        ArrayAdapter<String> sources=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"ROMsGames","CoolROM"});
        sources.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        providerPicker.setAdapter(sources);providerPicker.setSelection(ProviderRegistry.ROMS.equals(provider.id())?0:1);
        providerPicker.setContentDescription("Select catalog provider");root.addView(providerPicker,new LinearLayout.LayoutParams(-1,ProductUi.dp(this,48)));
        platformPicker=new Spinner(this);
        String[] platforms=new String[StorePlatform.values().length];
        for(int i=0;i<platforms.length;i++)platforms[i]=StorePlatform.values()[i].label;
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,platforms);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        platformPicker.setAdapter(adapter);platformPicker.setSelection(platform.ordinal());
        platformPicker.setContentDescription("Select console catalog");
        root.addView(platformPicker,new LinearLayout.LayoutParams(-1,ProductUi.dp(this,48)));
        coverage=ProductUi.text(this,"CoolROM coverage not yet checked on this device.",13,DesignTokens.SECONDARY,false);root.addView(coverage);
        coolStatus=ProductUi.text(this,"Live access unverified. Refresh checks public access policy.",13,DesignTokens.SECONDARY,false);root.addView(coolStatus);
        refreshCool=button(root,"Refresh catalog",()->refreshCoolRom());
        nextPageButton=button(root,"Load next catalog page",()->refreshRomsPage(nextPage));
        ProductUi.primary(refreshCool);
        load=button(root,"Import catalog HTML",()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("text/html");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,HTML);
        });
        loadFeed=button(root,"Import authorized game feed",()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,FEED);
        });
        onlineFeed=button(root,"Connect publisher feed",()->connectFeed());
        search=field(root,"Search games");search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){render();}
            public void afterTextChanged(Editable e){}
        });
        results=ProductUi.text(this,"",13,DesignTokens.SECONDARY,false);root.addView(results);
        catalogRows=new LinearLayout(this);catalogRows.setOrientation(LinearLayout.VERTICAL);root.addView(catalogRows);
        root.addView(ProductUi.text(this,"Authorized downloads for selected console",20,DesignTokens.TEXT,true));
        TextView info=new TextView(this);info.setText("Use authorized direct HTTPS files or publisher feeds with independently trusted SHA-256. Cartridge ZIPs are supported; PSP and PS2 require direct images. Catalog browsing does not establish download permission.");root.addView(info);
        titleField=field(root,"Game title (optional)");
        url=field(root,"Authorized direct HTTPS URL");url.setSingleLine(true);url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        sha=field(root,"Expected SHA-256");sha.setSingleLine(true);
        rights=new CheckBox(this);rights.setText("I have permission to download this file");root.addView(rights);
        status=new TextView(this);root.addView(status);
        download=button(root,"Download and verify",()->startDownload());
        cancel=button(root,"Cancel download",()->{cancelRequested=true;Thread t=downloadThread;if(t!=null)t.interrupt();status.setText("Cancellation requested");});
        root.addView(ProductUi.text(this,"Verified downloads",20,DesignTokens.TEXT,true));
        stored=ProductUi.text(this,"",13,DesignTokens.SECONDARY,false);root.addView(stored);
        chooseDownload=button(root,"Select downloaded game",()->chooseStored());
        addToLibrary=button(root,"Add to selected console library",()->importSelected());
        export=button(root,"Export verified image",()->{
            if(selected==null)return;
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);
            i.putExtra(Intent.EXTRA_TITLE,selected.getName());startActivityForResult(i,EXPORT);
        });
        remove=button(root,"Delete stored image",()->{
            if(selected==null||busy)return;
            File f=selected;
            new android.app.AlertDialog.Builder(this).setTitle("Delete verified image?")
                .setMessage(f.getName()).setNegativeButton("Cancel",null)
                .setPositiveButton("Delete",(dialog,which)->{
                    if(f.delete()){new File(folder(),f.getName()+".title").delete();selected=null;restoreLatest();status.setText("Stored image deleted");}
                    else status.setText("Cannot delete stored image");
                    setBusy(false);
                }).show();
        });
        button(root,"Close",()->finish());
        ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);
        if(state!=null){
            String name=state.getString("selected");
            if(UniversalRomDownload.stored(platform,name)){
                File f=new File(folder(),name);if(f.isFile())selected=f;
            }
        }
        if(selected==null)restoreLatest();
        setBusy(false);updateCoverage();render();restoreCatalogs();
        platformPicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,android.view.View view,int position,long id){
                StorePlatform next=StorePlatform.values()[position];
                if(next==platform)return;
                if(busy){platformPicker.setSelection(platform.ordinal());return;}
                platform=next;selected=null;restoreLatest();titleField.setText("");url.setText("");sha.setText("");rights.setChecked(false);
                provider=ProviderRegistry.create(ProviderRegistry.defaultId(next),next);
                providerPicker.setSelection(ProviderRegistry.ROMS.equals(provider.id())?0:1);
                entries.clear();nextPage="";updateCoverage();
                coolStatus.setText("No cached "+platform.label+" catalog; refresh to check availability.");
                render();restoreCatalogs();
            }
            public void onNothingSelected(AdapterView<?> parent){}
        });
        providerPicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,android.view.View view,int pos,long id){
                String chosen=pos==0?ProviderRegistry.ROMS:ProviderRegistry.COOL;
                if(chosen.equals(provider.id()))return;
                if(busy){providerPicker.setSelection(ProviderRegistry.ROMS.equals(provider.id())?0:1);return;}
                provider=ProviderRegistry.create(chosen,platform);entries.clear();nextPage="";updateCoverage();render();restoreCatalogs();
            }
            public void onNothingSelected(AdapterView<?> parent){}
        });
        if("downloads".equals(getIntent().getStringExtra("mode")))scroll.post(()->scroll.smoothScrollTo(0,download.getTop()));
    }
    private void connectFeed(){
        EditText field=new EditText(this);field.setSingleLine(true);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        field.setHint("https://publisher.example/catalog.tsv");
        field.setText(getPreferences(0).getString("publisher_feed",""));
        new android.app.AlertDialog.Builder(this).setTitle("Authorized publisher feed")
            .setMessage("Enter the HTTPS address of a publisher's Open Emu TSV feed. Confirm permission to download individual titles separately.")
            .setView(field).setPositiveButton("Refresh",(d,w)->{
                if(busy)return;
                String address=field.getText().toString().trim();
                setBusy(true);status.setText("Refreshing publisher catalog…");
                job=worker.submit(()->{
                    try{
                        String value=AuthorizedRomFeed.fetch(address);
                        List<AuthorizedRomFeed.Entry> parsed=AuthorizedRomFeed.parse(value);
                        AuthorizedRomFeed.persist(feedFile(),value);
                        runOnUiThread(()->{if(alive()){
                            getPreferences(0).edit().putString("publisher_feed",address).apply();
                            feedEntries.clear();feedEntries.addAll(parsed);render();
                            status.setText("Publisher catalog refreshed");setBusy(false);
                        }});
                    }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Feed error: "+e.getMessage());setBusy(false);}});}
                });
            }).setNegativeButton("Cancel",null).show();
    }
    private void updateCoverage(){
        refreshCool.setText("Refresh "+ProviderRegistry.label(provider)+" catalog");
        if(provider instanceof RomsGamesProvider){coverage.setText("ROMsGames homepage snapshot lists this console. Live catalog access unverified.");return;}
        if(discovery==null){coverage.setText("Homepage snapshot (2027-01-01): "+((platform==StorePlatform.PSP||platform==StorePlatform.PS2)?"ROM category listed":"ROM category not listed")+". Refresh to check current coverage.");return;}
        coverage.setText(discovery.roms.containsKey(platform)?"ROM category listed on last checked homepage":discovery.emulators.contains(platform)?"Emulator category only; ROM category not listed":"ROM category not listed on last checked homepage");
    }
    private File coolFile(){return ProviderRegistry.cacheFile(getFilesDir(),provider,platform);}
    private void refreshCoolRom(){
        if(busy)return;
        if(provider instanceof RomsGamesProvider){refreshRomsPage(provider.catalogUrl());return;}
        setBusy(true);coolStatus.setText("Checking CoolROM · "+platform.label+"…");
        job=worker.submit(()->{
            try{
                CoolRomDiscovery found=CoolRomDiscovery.parse(CoolRomAccess.fetch(CoolRomDiscovery.HOME));
                String discovered=found.roms.get(platform);
                runOnUiThread(()->{if(alive()){discovery=found;updateCoverage();}});
                if(discovered==null)throw new IOException("ROM category not listed on current homepage");
                if(!discovered.equals(provider.catalogUrl()))throw new IOException("New category URL layout; parser requires verification");
                String html=CoolRomAccess.fetch(discovered);
                List<RomProvider.Entry> parsed=provider.parse(html);
                ProviderRegistry.persist(coolFile(),provider,html);
                runOnUiThread(()->{if(alive()){
                    entries.clear();entries.addAll(parsed);render();
                    coolStatus.setText("CoolROM · "+platform.label+": "+parsed.size()+" public catalog entries");
                    setBusy(false);
                }});
            }catch(Exception e){runOnUiThread(()->{if(alive()){
                coolStatus.setText("Refresh not completed: "+e.getMessage()+". Cached catalog retained.");
                setBusy(false);
            }});}
        });
    }
    private void refreshRomsPage(String page){
        if(busy||page.isEmpty()||!(provider instanceof RomsGamesProvider))return;
        RomsGamesProvider source=(RomsGamesProvider)provider;
        setBusy(true);coolStatus.setText("Checking ROMsGames catalog…");
        job=worker.submit(()->{
            try{
                String html=RomsGamesAccess.fetch(page);
                List<RomProvider.Entry> parsed=source.parse(html);
                String following=source.nextPage(html);
                ProviderRegistry.persist(coolFile(),source,html);
                runOnUiThread(()->{if(alive()){
                    entries.clear();entries.addAll(parsed);nextPage=following;render();
                    coolStatus.setText("ROMsGames · "+platform.label+": "+parsed.size()+" games on this page");setBusy(false);
                }});
            }catch(Exception e){runOnUiThread(()->{if(alive()){coolStatus.setText("ROMsGames refresh failed: "+e.getMessage()+". Cached page retained.");setBusy(false);}});}
        });
    }
    private void selectRomsGame(RomProvider.Entry entry){
        if(busy)return;
        new android.app.AlertDialog.Builder(this).setTitle(entry.title)
            .setMessage(platform.label+" · ROMsGames metadata. Artwork reference "+(entry.artworkUrl.isEmpty()?"not present":"available")+".\nDownload availability and distribution permission are not verified.")
            .setPositiveButton("Check metadata",(d,w)->{
                if(busy)return;RomsGamesProvider source=(RomsGamesProvider)provider;
                setBusy(true);coolStatus.setText("Checking game metadata…");
                job=worker.submit(()->{
                    try{
                        String title=source.detailTitle(RomsGamesAccess.fetch(entry.sourceUrl),entry.sourceUrl);
                        runOnUiThread(()->{if(alive()){coolStatus.setText("Game metadata: "+title);setBusy(false);}});
                    }catch(Exception e){runOnUiThread(()->{if(alive()){coolStatus.setText("Metadata unavailable: "+e.getMessage());setBusy(false);}});}
                });
            }).setNegativeButton("Close",null).show();
    }
    private void selectCoolRom(RomProvider.Entry entry){
        if(busy)return;
        if(!"PS2".equals(entry.platform)){
            new android.app.AlertDialog.Builder(this).setTitle(entry.title)
                .setMessage(platform.label+" · CoolROM metadata\nUse an authorized publisher feed or direct file for this console. The provider-specific download link is not verified.")
                .setPositiveButton("Close",null).show();return;
        }
        new android.app.AlertDialog.Builder(this).setTitle(entry.title)
            .setMessage("Check the public game page for a direct ISO/CHD link. No protected download flows are supported.")
            .setPositiveButton("Check public links",(dialog,which)->{
                if(busy)return;
                setBusy(true);coolStatus.setText("Checking public game page…");
                job=worker.submit(()->{
                    try{
                        List<String> links=CoolRomProvider.publicDiscLinks(CoolRomAccess.fetch(entry.sourceUrl),entry.sourceUrl);
                        runOnUiThread(()->{if(alive()){
                            setBusy(false);
                            if(links.isEmpty()){
                                coolStatus.setText("No supported public disc link on this page.");
                                return;
                            }
                            String[] values=links.toArray(new String[0]);
                            new android.app.AlertDialog.Builder(this).setTitle("Public disc links")
                                .setItems(values,(d,i)->{
                                    titleField.setText(entry.title);url.setText(values[i]);sha.setText("");rights.setChecked(false);
                                    status.setText("Supply the trusted SHA-256 and confirm download permission.");
                                    sha.requestFocus();
                                }).setNegativeButton("Cancel",null).show();
                        }});
                    }catch(Exception e){runOnUiThread(()->{if(alive()){
                        coolStatus.setText("CoolROM detail unavailable: "+e.getMessage());setBusy(false);
                    }});}
                });
            }).setNegativeButton("Cancel",null).show();
    }
    private File feedFile(){return new File(getFilesDir(),"authorized-rom-feed.tsv");}
    private void restoreCatalogs(){
        if(!feedFile().isFile()&&!coolFile().isFile()){
            nextPage="";feedEntries.clear();coolStatus.setText("No cached "+ProviderRegistry.label(provider)+" catalog for "+platform.label+".");render();setBusy(false);return;
        }
        setBusy(true);
        job=worker.submit(()->{
            List<AuthorizedRomFeed.Entry> savedFeed=Collections.emptyList();
            List<RomProvider.Entry> savedCool=Collections.emptyList();
            String feedError="",coolMessage="No cached "+platform.label+" catalog",following="";
            if(feedFile().isFile())try(InputStream in=new FileInputStream(feedFile())){
                savedFeed=AuthorizedRomFeed.parse(AuthorizedRomFeed.read(in));
            }catch(Exception e){feedError="Saved feed error: "+e.getMessage();}
            if(coolFile().isFile())try(InputStream in=new FileInputStream(coolFile())){
                String html=CoolRomProvider.read(in);savedCool=provider.parse(html);
                if(provider instanceof RomsGamesProvider)following=((RomsGamesProvider)provider).nextPage(html);
                coolMessage=ProviderRegistry.label(provider)+" · "+platform.label+": "+savedCool.size()+" cached entries";
            }catch(Exception e){coolMessage="Cached CoolROM error: "+e.getMessage();}
            final List<AuthorizedRomFeed.Entry> f=savedFeed;final List<RomProvider.Entry> c=savedCool;
            final String fm=feedError,cm=coolMessage,np=following;
            runOnUiThread(()->{if(alive()){
                feedEntries.clear();feedEntries.addAll(f);entries.clear();entries.addAll(c);nextPage=np;
                coolStatus.setText(cm);if(!fm.isEmpty())status.setText(fm);render();setBusy(false);
            }});
        });
    }
    private void chooseStored(){
        File[] list=folder().listFiles((dir,name)->UniversalRomDownload.stored(platform,name)&&new File(dir,name).isFile());
        if(list==null||list.length==0)return;
        Arrays.sort(list,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        String[] labels=new String[list.length];
        for(int i=0;i<list.length;i++)labels[i]=downloadTitle(list[i]);
        new android.app.AlertDialog.Builder(this).setTitle("Verified downloads").setItems(labels,(d,i)->{selected=list[i];setBusy(false);}).setNegativeButton("Cancel",null).show();
    }
    private String downloadTitle(File file){
        File meta=new File(folder(),file.getName()+".title");
        if(meta.isFile()&&meta.length()<=1024)try(InputStream in=new FileInputStream(meta)){
            byte[] data=new byte[(int)meta.length()];new DataInputStream(in).readFully(data);
            String name=new String(data,java.nio.charset.StandardCharsets.UTF_8);if(!name.isEmpty())return name;
        }catch(IOException ignored){}
        return file.getName();
    }
    private void rememberTitle(File file,String name)throws IOException{
        String label=name.replaceAll("[\\p{Cntrl}]"," ").trim();
        if(label.length()>180)label=label.substring(0,180);
        if(label.isEmpty())return;
        File tmp=File.createTempFile("title-",".tmp",folder());
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(label.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}
            if(!tmp.renameTo(new File(folder(),file.getName()+".title")))throw new IOException("Cannot save download title");
        }finally{if(tmp.exists())tmp.delete();}
    }
    private void importSelected(){
        if(busy||selected==null||!canImport())return;
        File source=selected;String label=downloadTitle(source);StorePlatform target=platform;
        setBusy(true);status.setText("Verifying and importing into "+target.label+" library…");
        job=worker.submit(()->{
            try{
                if(target==StorePlatform.PS2){
                    new Ps2DiscStore(new File(getFilesDir(),"ps2-diagnostic")).adoptVerified(source,label);
                }else if(target==StorePlatform.PSP){
                    new PspLinks(this).addOwned(source,label);
                }else{
                    File game=UniversalRomDownload.installCartridge(getFilesDir(),target,source);
                    String id=game.getName().substring(0,64);
                    android.content.SharedPreferences prefs=getSharedPreferences("MainActivity",MODE_PRIVATE);
                    if(!prefs.contains("name_"+id)&&!prefs.edit().putString("name_"+id,label).commit())
                        throw new IOException("Game installed, but title could not be saved");
                    source.delete();
                }
                if(!source.exists())new File(folder(),source.getName()+".title").delete();
                runOnUiThread(()->{if(alive()){selected=null;restoreLatest();status.setText("Added to "+target.label+" library: "+label);setBusy(false);}});
            }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Import failed: "+e.getMessage());setBusy(false);}});}
        });
    }
    private boolean canImport(){return platform==StorePlatform.PS2?BuildConfig.EXPERIMENTAL_PS2:platform==StorePlatform.PSP?BuildConfig.EMBEDDED_PSP:true;}
    private void restoreLatest(){
        File[] files=folder().listFiles((dir,name)->UniversalRomDownload.stored(platform,name)&&new File(dir,name).isFile());
        if(files!=null)for(File f:files)if(selected==null||f.lastModified()>selected.lastModified())selected=f;
    }
    private File folder(){return UniversalRomDownload.folder(getFilesDir(),platform);}
    private Button button(LinearLayout root,String text,Runnable action){Button b=ProductUi.button(this,text,v->action.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=ProductUi.dp(this,8);root.addView(b,lp);return b;}
    private EditText field(LinearLayout root,String hint){EditText e=new EditText(this);e.setHint(hint);root.addView(e);return e;}
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void setBusy(boolean b){
        busy=b;platformPicker.setEnabled(!b);providerPicker.setEnabled(!b);nextPageButton.setEnabled(!b&&provider instanceof RomsGamesProvider&&!nextPage.isEmpty());load.setEnabled(!b);loadFeed.setEnabled(!b);onlineFeed.setEnabled(!b);refreshCool.setEnabled(!b);download.setEnabled(!b);
        export.setEnabled(!b&&selected!=null);remove.setEnabled(!b&&selected!=null);
        chooseDownload.setEnabled(!b&&selected!=null);
        addToLibrary.setEnabled(!b&&selected!=null&&canImport());
        addToLibrary.setText("Add to "+platform.label+" library");
        cancel.setEnabled(false);
        stored.setText(selected==null?"No verified downloads":downloadTitle(selected)+" · "+(selected.length()/1048576)+" MiB");
    }
    private void render(){
        if(results==null||catalogRows==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        catalogRows.removeAllViews();int matches=0;
        for(AuthorizedRomFeed.Entry e:feedEntries)if(platform==e.platform&&e.title.toLowerCase(Locale.ROOT).contains(q)){
            matches++;
            if(matches<=100){
                Button item=button(catalogRows,e.title+" · "+e.platform.name(),()->{
                    if(busy)return;
                    titleField.setText(e.title);url.setText(e.url);sha.setText(e.sha);rights.setChecked(false);
                    status.setText("Publisher-declared terms: "+e.license+". Verify permission before downloading.");
                    url.requestFocus();
                });
                item.setContentDescription(e.title+", select authorized download");
            }
        }
        for(RomProvider.Entry e:entries)if(e.title.toLowerCase(Locale.ROOT).contains(q)){
            matches++;
            if(matches<=100)button(catalogRows,e.title+" · "+e.platform+" · "+ProviderRegistry.label(provider),()->{if(provider instanceof RomsGamesProvider)selectRomsGame(e);else selectCoolRom(e);});
        }
        results.setText(matches+" matching titles"+(matches>100?" (first 100)":matches==0?" · Refresh provider or import a catalog":""));
    }
    private void startDownload(){
        if(busy)return;
        if(!rights.isChecked()){status.setText("Confirm download permission first.");return;}
        String link=url.getText().toString().trim(),hash=sha.getText().toString().trim(),label=titleField.getText().toString();
        try{UniversalRomDownload.validate(platform,link,hash);}catch(IOException e){status.setText(e.getMessage());return;}
        cancelRequested=false;setBusy(true);cancel.setEnabled(true);status.setText("Downloading image…");
        job=worker.submit(()->{
            downloadThread=Thread.currentThread();
            try{
                if(cancelRequested)throw new InterruptedIOException("Download cancelled");
                java.net.URI requested=java.net.URI.create(link);
                if("coolrom.com".equalsIgnoreCase(requested.getHost())||"www.coolrom.com".equalsIgnoreCase(requested.getHost()))CoolRomAccess.checkAllowed(link);
                if("www.romsgames.net".equalsIgnoreCase(requested.getHost())||"romsgames.net".equalsIgnoreCase(requested.getHost()))throw new IOException("Direct ROMsGames file distribution is not verified. Use an authorized publisher feed or file source.");
                if(cancelRequested)throw new InterruptedIOException("Download cancelled");
                File f=UniversalRomDownload.download(platform,link,hash,folder(),(n,total)->runOnUiThread(()->{
                    if(alive())status.setText("Received "+(n/1048576)+" MiB"+(total>0?" / "+(total/1048576)+" MiB":""));
                }));
                String message="Verified download ready. Add to selected console library or export.";
                try{rememberTitle(f,label);}catch(IOException e){message="Verified download ready; title could not be saved.";}
                final String result=message;
                runOnUiThread(()->{if(alive()){selected=f;status.setText(result);setBusy(false);}});
            }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Download failed: "+e.getMessage());setBusy(false);}});}
            finally{downloadThread=null;Thread.interrupted();}
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||busy)return;
        Uri uri=data.getData();
        if(request==FEED){
            setBusy(true);
            job=worker.submit(()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    String value=AuthorizedRomFeed.read(in);
                    List<AuthorizedRomFeed.Entry> parsed=AuthorizedRomFeed.parse(value);
                    AuthorizedRomFeed.persist(feedFile(),value);
                    runOnUiThread(()->{if(alive()){feedEntries.clear();feedEntries.addAll(parsed);render();status.setText("Authorized feed imported. Confirm rights for each download.");setBusy(false);}});
                }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Feed error: "+e.getMessage());setBusy(false);}});}
            });
        }else if(request==HTML){
            setBusy(true);
            job=worker.submit(()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    String html=CoolRomProvider.read(in);
                    List<RomProvider.Entry> parsed=provider.parse(html);
                    ProviderRegistry.persist(coolFile(),provider,html);
                    String following=provider instanceof RomsGamesProvider?((RomsGamesProvider)provider).nextPage(html):"";
                    runOnUiThread(()->{if(alive()){entries.clear();entries.addAll(parsed);nextPage=following;render();coolStatus.setText("Imported "+ProviderRegistry.label(provider)+" snapshot");setBusy(false);}});
                }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Catalog error: "+e.getMessage());setBusy(false);}});}
            });
        }else if(request==EXPORT&&selected!=null){
            File source=selected;setBusy(true);
            job=worker.submit(()->{
                try{
                    String name=source.getName(),expected=name.substring(0,64);
                    if(!AuthorizedRomDownload.hash(source).equals(expected))throw new IOException("Stored image integrity mismatch");
                    try(InputStream in=new FileInputStream(source);OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                        if(out==null)throw new IOException("Cannot open destination");
                        byte[] b=new byte[128*1024];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Export cancelled");out.write(b,0,n);}
                    }
                    runOnUiThread(()->{if(alive()){status.setText("Image exported.");setBusy(false);}});
                }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Export failed; destination may be incomplete: "+e.getMessage());setBusy(false);}});}
            });
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("platform",platform.id);out.putString("provider",provider.id());if(selected!=null)out.putString("selected",selected.getName());}
    @Override protected void onDestroy(){if(job!=null)job.cancel(true);worker.shutdownNow();super.onDestroy();}
}
