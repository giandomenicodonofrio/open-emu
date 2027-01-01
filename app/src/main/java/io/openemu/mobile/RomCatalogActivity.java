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
    private CoolRomProvider provider=new CoolRomProvider();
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
        provider=new CoolRomProvider(platform);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(20*getResources().getDisplayMetrics().density);root.setPadding(p,p,p,p);
        root.setBackgroundColor(DesignTokens.BACKGROUND);
        TextView title=ProductUi.text(this,"Store",30,DesignTokens.TEXT,true);root.addView(title);
        root.addView(ProductUi.text(this,"Browse and download authorized games",15,DesignTokens.SECONDARY,false));
        TextView providerLabel=ProductUi.text(this,"CoolROM",20,DesignTokens.TEXT,true);root.addView(providerLabel);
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
        refreshCool=button(root,"Refresh CoolROM catalog",()->refreshCoolRom());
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
        root.addView(ProductUi.text(this,"PS2 authorized downloads",20,DesignTokens.TEXT,true));
        TextView info=new TextView(this);info.setText("CoolROM direct public disc links, when available, require permission and an independently trusted SHA-256. Protected links and archives are unsupported.");root.addView(info);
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
        addToLibrary=button(root,"Add to PS2 library",()->importSelected());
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
            if(name!=null&&name.matches("[0-9a-f]{64}\\.(iso|chd)")){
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
                platform=next;provider=new CoolRomProvider(next);entries.clear();updateCoverage();
                coolStatus.setText("No cached "+platform.label+" catalog; refresh to check availability.");
                render();restoreCatalogs();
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
        if(discovery==null){coverage.setText("Homepage snapshot (2027-01-01): "+((platform==StorePlatform.PSP||platform==StorePlatform.PS2)?"ROM category listed":"ROM category not listed")+". Refresh to check current coverage.");return;}
        coverage.setText(discovery.roms.containsKey(platform)?"ROM category listed on last checked homepage":discovery.emulators.contains(platform)?"Emulator category only; ROM category not listed":"ROM category not listed on last checked homepage");
    }
    private File coolFile(){return new File(getFilesDir(),"coolrom-"+platform.id+"-catalog.html");}
    private void refreshCoolRom(){
        if(busy)return;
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
                provider.cache(coolFile(),html);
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
    private void selectCoolRom(RomProvider.Entry entry){
        if(busy)return;
        if(!"PS2".equals(entry.platform)){
            new android.app.AlertDialog.Builder(this).setTitle(entry.title)
                .setMessage(platform.label+" · CoolROM metadata\nAuthorized download and library routing for this console are not implemented yet.")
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
        if(!feedFile().isFile()&&!coolFile().isFile())return;
        setBusy(true);
        job=worker.submit(()->{
            List<AuthorizedRomFeed.Entry> savedFeed=Collections.emptyList();
            List<RomProvider.Entry> savedCool=Collections.emptyList();
            String feedError="",coolMessage="No cached "+platform.label+" catalog";
            if(feedFile().isFile())try(InputStream in=new FileInputStream(feedFile())){
                savedFeed=AuthorizedRomFeed.parse(AuthorizedRomFeed.read(in));
            }catch(Exception e){feedError="Saved feed error: "+e.getMessage();}
            if(coolFile().isFile())try(InputStream in=new FileInputStream(coolFile())){
                savedCool=provider.parse(CoolRomProvider.read(in));coolMessage="CoolROM · "+platform.label+": "+savedCool.size()+" cached entries";
            }catch(Exception e){coolMessage="Cached CoolROM error: "+e.getMessage();}
            final List<AuthorizedRomFeed.Entry> f=savedFeed;final List<RomProvider.Entry> c=savedCool;
            final String fm=feedError,cm=coolMessage;
            runOnUiThread(()->{if(alive()){
                feedEntries.clear();feedEntries.addAll(f);entries.clear();entries.addAll(c);
                coolStatus.setText(cm);if(!fm.isEmpty())status.setText(fm);render();setBusy(false);
            }});
        });
    }
    private void chooseStored(){
        File[] list=folder().listFiles((dir,name)->name.matches("[0-9a-f]{64}\\.(iso|chd)")&&new File(dir,name).isFile());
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
        if(busy||selected==null||!BuildConfig.EXPERIMENTAL_PS2)return;
        File source=selected;String label=downloadTitle(source);
        setBusy(true);status.setText("Verifying and moving game into PS2 library…");
        job=worker.submit(()->{
            try{
                File base=new File(getFilesDir(),"ps2-diagnostic");
                File disc=new Ps2DiscStore(base).adoptVerified(source,label);
                new File(folder(),source.getName()+".title").delete();
                runOnUiThread(()->{if(alive()){selected=null;restoreLatest();status.setText("Added to PS2 library: "+label);setBusy(false);}});
            }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Import failed: "+e.getMessage());setBusy(false);}});}
        });
    }
    private void restoreLatest(){
        File[] files=folder().listFiles((dir,name)->name.matches("[0-9a-f]{64}\\.(iso|chd)"));
        if(files!=null)for(File f:files)if(selected==null||f.lastModified()>selected.lastModified())selected=f;
    }
    private File folder(){return new File(getFilesDir(),"verified-rom-downloads");}
    private Button button(LinearLayout root,String text,Runnable action){Button b=ProductUi.button(this,text,v->action.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=ProductUi.dp(this,8);root.addView(b,lp);return b;}
    private EditText field(LinearLayout root,String hint){EditText e=new EditText(this);e.setHint(hint);root.addView(e);return e;}
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void setBusy(boolean b){
        busy=b;platformPicker.setEnabled(!b);load.setEnabled(!b);loadFeed.setEnabled(!b);onlineFeed.setEnabled(!b);refreshCool.setEnabled(!b);download.setEnabled(!b);
        export.setEnabled(!b&&selected!=null);remove.setEnabled(!b&&selected!=null);
        chooseDownload.setEnabled(!b&&selected!=null);
        addToLibrary.setEnabled(!b&&selected!=null&&BuildConfig.EXPERIMENTAL_PS2);
        cancel.setEnabled(false);
        stored.setText(selected==null?"No verified downloads":downloadTitle(selected)+" · "+(selected.length()/1048576)+" MiB");
    }
    private void render(){
        if(results==null||catalogRows==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        catalogRows.removeAllViews();int matches=0;
        for(AuthorizedRomFeed.Entry e:feedEntries)if(platform==StorePlatform.PS2&&e.title.toLowerCase(Locale.ROOT).contains(q)){
            matches++;
            if(matches<=100){
                Button item=button(catalogRows,e.title+" · PS2",()->{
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
            if(matches<=100)button(catalogRows,e.title+" · "+e.platform+" · CoolROM",()->selectCoolRom(e));
        }
        results.setText(matches+" matching titles"+(matches>100?" (first 100)":matches==0?" · Refresh CoolROM or import a catalog":""));
    }
    private void startDownload(){
        if(busy)return;
        if(!rights.isChecked()){status.setText("Confirm download permission first.");return;}
        String link=url.getText().toString().trim(),hash=sha.getText().toString().trim(),label=titleField.getText().toString();
        try{AuthorizedRomDownload.validate(link,hash);}catch(IOException e){status.setText(e.getMessage());return;}
        cancelRequested=false;setBusy(true);cancel.setEnabled(true);status.setText("Downloading image…");
        job=worker.submit(()->{
            downloadThread=Thread.currentThread();
            try{
                if(cancelRequested)throw new InterruptedIOException("Download cancelled");
                java.net.URI requested=java.net.URI.create(link);
                if("coolrom.com".equalsIgnoreCase(requested.getHost())||"www.coolrom.com".equalsIgnoreCase(requested.getHost()))CoolRomAccess.checkAllowed(link);
                if(cancelRequested)throw new InterruptedIOException("Download cancelled");
                File f=AuthorizedRomDownload.download(link,hash,folder(),(n,total)->runOnUiThread(()->{
                    if(alive())status.setText("Received "+(n/1048576)+" MiB"+(total>0?" / "+(total/1048576)+" MiB":""));
                }));
                String message="Verified download ready. Add to PS2 library or export.";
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
                    provider.cache(coolFile(),html);
                    runOnUiThread(()->{if(alive()){entries.clear();entries.addAll(parsed);render();coolStatus.setText("Imported CoolROM snapshot");setBusy(false);}});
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
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("platform",platform.id);if(selected!=null)out.putString("selected",selected.getName());}
    @Override protected void onDestroy(){if(job!=null)job.cancel(true);worker.shutdownNow();super.onDestroy();}
}
