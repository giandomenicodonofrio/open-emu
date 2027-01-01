package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;

/** Runs in :ps2. BIOS operations and native diagnostic share one worker. */
public final class Ps2ProbeActivity extends Activity {
    private static final int IMPORT=210,IMPORT_DISC=211;
    private static final ExecutorService WORKER=Ps2NativeProbe.WORKER;
    private TextView report, firmware;
    private Button run, addBios, choose, remove, importDisc, playDisc;
    private interface Job { String execute() throws Exception; }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2) { finish(); return; }
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(24*getResources().getDisplayMetrics().density);
        content.setPadding(p,p,p,p);
        TextView title=new TextView(this);
        title.setText("PlayStation 2"); title.setTextSize(24); content.addView(title);
        firmware=new TextView(this); firmware.setText("Loading BIOS inventory…"); content.addView(firmware);
        addBios=new Button(this); addBios.setText("Import BIOS from your console");
        addBios.setOnClickListener(v->{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("*/*"); intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(intent,IMPORT);
        }); content.addView(addBios);
        choose=new Button(this); choose.setText("Select BIOS");
        choose.setOnClickListener(v->chooseBios(false)); content.addView(choose);
        remove=new Button(this); remove.setText("Remove BIOS");
        remove.setOnClickListener(v->chooseBios(true)); content.addView(remove);
        importDisc=new Button(this);importDisc.setText("Import ISO or CHD");
        importDisc.setOnClickListener(v->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,IMPORT_DISC);
        });content.addView(importDisc);
        playDisc=new Button(this);playDisc.setText("Play imported game (experimental)");
        playDisc.setOnClickListener(v->chooseDisc());content.addView(playDisc);
        report=new TextView(this);
        report.setText("Experimental PS2 player. Import a valid BIOS and an ISO/CHD before starting.");
        content.addView(report);
        run=new Button(this); run.setText("Prepare resources & run initialization probe");
        run.setOnClickListener(v->submit(()->Ps2NativeProbe.initialize(getApplicationContext())));
        content.addView(run);
        Button close=new Button(this); close.setText("Close");
        close.setOnClickListener(v->finish()); content.addView(close);
        ScrollView scroll=new ScrollView(this); scroll.addView(content); setContentView(scroll);
        submit(()->"Ready. Import a lawfully dumped retail PS2 BIOS if available.");
    }
    private Ps2BiosStore store() throws java.io.IOException {
        return new Ps2BiosStore(Ps2NativeProbe.base(getApplicationContext()));
    }
    private boolean alive() { return !isFinishing()&&!isDestroyed(); }
    private void busy(boolean b) { run.setEnabled(!b); addBios.setEnabled(!b); choose.setEnabled(!b); remove.setEnabled(!b); importDisc.setEnabled(!b); playDisc.setEnabled(!b); }
    private void submit(Job job) {
        busy(true); report.setText("Working…");
        WORKER.execute(()->{
            String message, inventory;
            try { message=job.execute(); }
            catch(Exception|LinkageError e) { message="Failed: "+e.getMessage(); }
            try {
                Ps2BiosStore store=store();
                List<Ps2Bios> all=store.list();
                String selected=store.selected();
                String label=selected.equals("auto")?"Automatic (first valid image)":"Selected BIOS unavailable";
                for(Ps2Bios b:all) if(b.hash.equals(selected)) label=b.label();
                inventory="BIOS images: "+all.size()+"\n"+label;
            } catch(Exception e) { inventory="BIOS inventory error: "+e.getMessage(); }
            final String result=message, summary=inventory;
            runOnUiThread(()->{ if(alive()) { report.setText(result); firmware.setText(summary); busy(false); } });
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if((request!=IMPORT&&request!=IMPORT_DISC)||result!=RESULT_OK||data==null||data.getData()==null||!alive()) return;
        Uri uri=data.getData();
        if(request==IMPORT_DISC) {
            submit(()->{
                String name=null;long size=-1;
                try(android.database.Cursor cursor=getContentResolver().query(uri,
                        new String[]{android.provider.OpenableColumns.DISPLAY_NAME,android.provider.OpenableColumns.SIZE},null,null,null)){
                    if(cursor!=null&&cursor.moveToFirst()){
                        name=cursor.getString(0);if(!cursor.isNull(1))size=cursor.getLong(1);
                    }
                }
                if(name==null)throw new java.io.IOException("Document provider did not supply a filename");
                Ps2DiscStore discs=new Ps2DiscStore(Ps2NativeProbe.base(getApplicationContext()));
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    return "Imported disc: "+discs.title(discs.importDisc(in,name,size));
                }
            });
            return;
        }
        submit(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)) {
                if(in==null) throw new java.io.IOException("Cannot open BIOS");
                return "Imported: "+store().importBios(in).label();
            }
        });
    }
    private void chooseDisc(){
        busy(true);
        WORKER.execute(()->{
            try{
                Ps2DiscStore discs=new Ps2DiscStore(Ps2NativeProbe.base(getApplicationContext()));
                List<java.io.File> games=discs.list();
                String[] labels=new String[games.size()];
                for(int i=0;i<labels.length;i++)labels[i]=discs.title(games.get(i));
                runOnUiThread(()->{
                    if(!alive())return;
                    busy(false);
                    if(labels.length==0){report.setText("Import an ISO or CHD first");return;}
                    new AlertDialog.Builder(this).setTitle("Play PS2 game")
                        .setItems(labels,(d,index)->{
                            Intent intent=new Intent(this,Ps2PlayerActivity.class);
                            intent.putExtra("disc",games.get(index).getName());startActivity(intent);
                        }).setNegativeButton("Cancel",null).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){report.setText("Failed: "+e.getMessage());busy(false);}});}
        });
    }
    private void chooseBios(boolean deleting) {
        busy(true);
        WORKER.execute(()->{
            try {
                Ps2BiosStore store=store();
                List<Ps2Bios> all=store.list();
                String current=store.selected();
                int offset=deleting?0:1;
                String[] labels=new String[all.size()+offset], ids=new String[labels.length];
                if(!deleting) { labels[0]="Automatic"; ids[0]="auto"; } int checked=0;
                for(int i=0;i<all.size();i++) {
                    labels[i+offset]=all.get(i).label(); ids[i+offset]=all.get(i).hash;
                    if(ids[i+offset].equals(current)) checked=i+offset;
                }
                final int selected=checked;
                runOnUiThread(()->{
                    if(!alive()) return;
                    busy(false);
                    if(deleting) {
                        if(labels.length==0) { report.setText("No BIOS images to remove"); return; }
                        new AlertDialog.Builder(this).setTitle("Remove BIOS")
                            .setItems(labels,(dialog,index)->new AlertDialog.Builder(this)
                                .setTitle("Remove this BIOS?").setMessage(labels[index])
                                .setPositiveButton("Remove",(confirm,which)->submit(()->{
                                    store().remove(ids[index]); return "BIOS removed";
                                })).setNegativeButton("Cancel",null).show())
                            .setNegativeButton("Cancel",null).show();
                        return;
                    }
                    new AlertDialog.Builder(this).setTitle("PS2 BIOS")
                        .setSingleChoiceItems(labels,selected,(dialog,index)->{
                            dialog.dismiss(); submit(()->{ store().select(ids[index]); return "BIOS selection saved"; });
                        }).setNegativeButton("Cancel",null).show();
                });
            } catch(Exception e) {
                runOnUiThread(()->{ if(alive()) { report.setText("Failed: "+e.getMessage()); busy(false); } });
            }
        });
    }
}
