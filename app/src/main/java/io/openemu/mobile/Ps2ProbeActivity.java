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
import java.util.concurrent.Executors;

/** Runs in :ps2. BIOS operations and native diagnostic share one worker. */
public final class Ps2ProbeActivity extends Activity {
    private static final int IMPORT=210;
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private TextView report, firmware;
    private Button run, addBios, choose, remove;
    private interface Job { String execute() throws Exception; }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2) { finish(); return; }
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(24*getResources().getDisplayMetrics().density);
        content.setPadding(p,p,p,p);
        TextView title=new TextView(this);
        title.setText("PlayStation 2 diagnostics"); title.setTextSize(24); content.addView(title);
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
        report=new TextView(this);
        report.setText("Initialization only. No BIOS boot, rendering or game execution.");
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
    private void busy(boolean b) { run.setEnabled(!b); addBios.setEnabled(!b); choose.setEnabled(!b); remove.setEnabled(!b); }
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
        if(request!=IMPORT||result!=RESULT_OK||data==null||data.getData()==null||!alive()) return;
        Uri uri=data.getData();
        submit(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)) {
                if(in==null) throw new java.io.IOException("Cannot open BIOS");
                return "Imported: "+store().importBios(in).label();
            }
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
