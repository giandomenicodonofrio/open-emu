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
    private static final int HTML=701, EXPORT=702;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private final RomProvider provider=new CoolRomProvider();
    private final List<RomProvider.Entry> entries=new ArrayList<>();
    private TextView status,results;
    private Button load,download,export,cancel,remove;
    private EditText search,url,sha;
    private CheckBox rights;
    private File selected;
    private boolean busy;
    private volatile Thread downloadThread;
    private volatile boolean cancelRequested;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(20*getResources().getDisplayMetrics().density);root.setPadding(p,p,p,p);
        TextView title=new TextView(this);title.setText("ROM providers");title.setTextSize(24);root.addView(title);
        TextView providerLabel=new TextView(this);providerLabel.setText("CoolROM · PS2 · offline catalog snapshot (experimental)");root.addView(providerLabel);
        load=button(root,"Import catalog HTML",()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("text/html");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,HTML);
        });
        search=field(root,"Filter titles");search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){render();}
            public void afterTextChanged(Editable e){}
        });
        results=new TextView(this);root.addView(results);
        TextView info=new TextView(this);info.setText("Catalog entries are metadata only. For homebrew or files you are authorized to obtain, use a direct HTTPS ISO/CHD URL and its trusted SHA-256.");root.addView(info);
        url=field(root,"Authorized direct HTTPS URL");url.setSingleLine(true);url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        sha=field(root,"Expected SHA-256");sha.setSingleLine(true);
        rights=new CheckBox(this);rights.setText("I have permission to download this file");root.addView(rights);
        status=new TextView(this);root.addView(status);
        download=button(root,"Download and verify",()->startDownload());
        cancel=button(root,"Cancel download",()->{cancelRequested=true;Thread t=downloadThread;if(t!=null)t.interrupt();status.setText("Cancellation requested");});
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
                    if(f.delete()){selected=null;restoreLatest();status.setText("Stored image deleted");}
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
        setBusy(false);render();
    }
    private void restoreLatest(){
        File[] files=folder().listFiles((dir,name)->name.matches("[0-9a-f]{64}\\.(iso|chd)"));
        if(files!=null)for(File f:files)if(selected==null||f.lastModified()>selected.lastModified())selected=f;
    }
    private File folder(){return new File(getFilesDir(),"verified-rom-downloads");}
    private Button button(LinearLayout root,String text,Runnable action){Button b=new Button(this);b.setText(text);b.setOnClickListener(v->action.run());root.addView(b);return b;}
    private EditText field(LinearLayout root,String hint){EditText e=new EditText(this);e.setHint(hint);root.addView(e);return e;}
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void setBusy(boolean b){busy=b;load.setEnabled(!b);download.setEnabled(!b);export.setEnabled(!b&&selected!=null);remove.setEnabled(!b&&selected!=null);cancel.setEnabled(false);}
    private void render(){
        if(results==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        StringBuilder text=new StringBuilder();int matches=0;
        for(RomProvider.Entry e:entries)if(e.title.toLowerCase(Locale.ROOT).contains(q)){
            matches++;if(matches<=100)text.append(e.title).append(" · PS2\n");
        }
        results.setText(matches+" matching titles"+(matches>100?" (first 100)":"")+"\n"+text);
    }
    private void startDownload(){
        if(busy)return;
        if(!rights.isChecked()){status.setText("Confirm download permission first.");return;}
        String link=url.getText().toString().trim(),hash=sha.getText().toString().trim();
        try{AuthorizedRomDownload.validate(link,hash);}catch(IOException e){status.setText(e.getMessage());return;}
        cancelRequested=false;setBusy(true);cancel.setEnabled(true);status.setText("Downloading image…");
        job=worker.submit(()->{
            downloadThread=Thread.currentThread();
            try{
                if(cancelRequested)throw new InterruptedIOException("Download cancelled");
                File f=AuthorizedRomDownload.download(link,hash,folder(),(n,total)->runOnUiThread(()->{
                    if(alive())status.setText("Received "+(n/1048576)+" MiB"+(total>0?" / "+(total/1048576)+" MiB":""));
                }));
                runOnUiThread(()->{if(alive()){selected=f;status.setText("Verified image ready for export. PS2 playback is not yet available.");setBusy(false);}});
            }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Download failed: "+e.getMessage());setBusy(false);}});}
            finally{downloadThread=null;Thread.interrupted();}
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||busy)return;
        Uri uri=data.getData();
        if(request==HTML){
            setBusy(true);
            job=worker.submit(()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    List<RomProvider.Entry> parsed=provider.parse(CoolRomProvider.read(in));
                    runOnUiThread(()->{if(alive()){entries.clear();entries.addAll(parsed);render();status.setText("Imported catalog snapshot");setBusy(false);}});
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
                    runOnUiThread(()->{if(alive()){status.setText("Image exported. Keep the file for future PS2 import.");setBusy(false);}});
                }catch(Exception e){runOnUiThread(()->{if(alive()){status.setText("Export failed; destination may be incomplete: "+e.getMessage());setBusy(false);}});}
            });
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(selected!=null)out.putString("selected",selected.getName());}
    @Override protected void onDestroy(){if(job!=null)job.cancel(true);worker.shutdownNow();super.onDestroy();}
}
