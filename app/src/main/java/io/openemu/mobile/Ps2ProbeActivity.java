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
    private static final int IMPORT=210,IMPORT_DISC=211,CARD_IMPORT=220,CARD_EXPORT=230;
    private static final ExecutorService WORKER=Ps2NativeProbe.WORKER;
    private TextView report, firmware;
    private Button run, addBios, choose, remove, importDisc, playDisc, cards, inspectPlay, bootPlay, playHle;
    private TextView engineSummary;
    private boolean biosReady;
    private TextView cardSummary;
    private boolean jobBusy, hasResumed;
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
        engineSummary=new TextView(this);engineSummary.setText("Checking PS2 engines…");content.addView(engineSummary);
        inspectPlay=new Button(this);inspectPlay.setText("Inspect Play! core (no BIOS)");
        inspectPlay.setOnClickListener(v->submit(()->Ps2NativeProbe.inspectPlay(getApplicationContext())));content.addView(inspectPlay);
        bootPlay=new Button(this);bootPlay.setText("Test Play! boot (no BIOS, offscreen)");
        bootPlay.setOnClickListener(v->choosePlayDisc());content.addView(bootPlay);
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
        playDisc=new Button(this);playDisc.setText("Play with ARMSX2 (BIOS required)");
        playDisc.setOnClickListener(v->chooseDisc(false));content.addView(playDisc);
        playHle=new Button(this);playHle.setText("Play with Play! (no BIOS, experimental)");
        playHle.setOnClickListener(v->chooseDisc(true));content.addView(playHle);
        cardSummary=new TextView(this);content.addView(cardSummary);
        cards=new Button(this);cards.setText("Manage memory cards");
        cards.setOnClickListener(v->cardMenu());content.addView(cards);
        report=new TextView(this);
        report.setText("ARMSX2 needs a BIOS. The local experimental Play! bundle can attempt gameplay without one.");
        content.addView(report);
        run=new Button(this); run.setText("Prepare resources & run initialization probe");
        run.setOnClickListener(v->submit(()->Ps2NativeProbe.initialize(getApplicationContext())));
        content.addView(run);
        Button close=new Button(this); close.setText("Close");
        close.setOnClickListener(v->finish()); content.addView(close);
        ScrollView scroll=new ScrollView(this); scroll.addView(content); setContentView(scroll);
        submit(()->"Ready. Import an ISO/CHD and select an available engine.");
    }
    @Override protected void onResume(){
        super.onResume();
        if(!alive()||cards==null)return;
        if(hasResumed&&!jobBusy)submit(()->"PS2 inventory refreshed");
        hasResumed=true;
    }
    private Ps2BiosStore store() throws java.io.IOException {
        return new Ps2BiosStore(Ps2NativeProbe.base(getApplicationContext()));
    }
    private boolean alive() { return !isFinishing()&&!isDestroyed(); }
    private void busy(boolean b) { jobBusy=b; run.setEnabled(!b); addBios.setEnabled(!b); choose.setEnabled(!b); remove.setEnabled(!b); importDisc.setEnabled(!b); playDisc.setEnabled(!b&&biosReady); cards.setEnabled(!b); inspectPlay.setEnabled(!b&&Ps2NativeProbe.playBundled(this)); bootPlay.setEnabled(!b&&Ps2NativeProbe.playBundled(this)); playHle.setEnabled(!b&&Ps2NativeProbe.playBundled(this)); }
    private void submit(Job job) {
        busy(true); report.setText("Working…");
        WORKER.execute(()->{
            String message, inventory, cardInfo;
            boolean available=false;
            try { message=job.execute(); }
            catch(Exception|LinkageError e) { message="Failed: "+e.getMessage(); }
            try {
                Ps2BiosStore store=store();
                List<Ps2Bios> all=store.list();
                String selected=store.selected();
                String label=selected.equals("auto")?"Automatic (first valid image)":"Selected BIOS unavailable";
                for(Ps2Bios b:all) if(b.hash.equals(selected)) label=b.label();
                available=selected.equals("auto")?!all.isEmpty():all.stream().anyMatch(b->b.hash.equals(selected));
                inventory="BIOS images: "+all.size()+"\n"+label;
            } catch(Exception e) { inventory="BIOS inventory error: "+e.getMessage(); }
            try{cardInfo=new Ps2MemoryCards(Ps2NativeProbe.base(getApplicationContext())).summary();}
            catch(Exception e){cardInfo="Memory cards: "+e.getMessage();}
            final String result=message, summary=inventory, cardText=cardInfo;
            final boolean ready=available;
            final boolean bundled=Ps2NativeProbe.playBundled(getApplicationContext());
            runOnUiThread(()->{ if(alive()) { report.setText(result); firmware.setText(summary); cardSummary.setText(cardText); biosReady=ready;
                engineSummary.setText("ARMSX2 · "+(ready?"BIOS ready":"BIOS required")+"\nPlay! · "+(bundled?"HLE experimental player and diagnostics":"not bundled; integration in progress"));
                busy(false); } });
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||!alive()) return;
        Uri uri=data.getData();
        if(request==CARD_IMPORT+1||request==CARD_IMPORT+2){
            int slot=request-CARD_IMPORT;
            submit(()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    new Ps2MemoryCards(Ps2NativeProbe.base(getApplicationContext())).importCard(slot,in);
                }
                return "Memory card restored to slot "+slot+". Previous supported card backed up locally.";
            });
            return;
        }
        if(request==CARD_EXPORT+1||request==CARD_EXPORT+2){
            int slot=request-CARD_EXPORT;
            submit(()->{
                try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                    new Ps2MemoryCards(Ps2NativeProbe.base(getApplicationContext())).exportCard(slot,out);
                }
                return "Memory card slot "+slot+" exported";
            });
            return;
        }
        if(request!=IMPORT&&request!=IMPORT_DISC)return;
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
    private void cardMenu(){
        String[] items={"Export slot 1","Export slot 2","Restore slot 1","Restore slot 2"};
        new AlertDialog.Builder(this).setTitle("Shared PS2 memory cards")
            .setItems(items,(dialog,index)->{
                int slot=index%2+1;
                if(index<2){
                    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.putExtra(Intent.EXTRA_TITLE,slot==1?"Mcd001.ps2":"Mcd002.ps2");
                    startActivityForResult(i,CARD_EXPORT+slot);
                }else new AlertDialog.Builder(this).setTitle("Replace slot "+slot+"?")
                    .setMessage("Use a raw 8 MiB PS2 card with spare/ECC bytes. Current supported card will be backed up locally.")
                    .setPositiveButton("Select backup",(d,w)->{
                        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                        startActivityForResult(i,CARD_IMPORT+slot);
                    }).setNegativeButton("Cancel",null).show();
            }).setNegativeButton("Close",null).show();
    }
    private void choosePlayDisc(){
        if(jobBusy||!Ps2NativeProbe.playBundled(this))return;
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
                    if(labels.length==0){report.setText("Import an authorized ISO or CHD first");return;}
                    new AlertDialog.Builder(this).setTitle("Play! HLE boot diagnostic")
                        .setItems(labels,(d,index)->new AlertDialog.Builder(this)
                            .setTitle("Run offscreen boot test?")
                            .setMessage("No BIOS, controls or audio output. This experimental native test can hang; it does not prove gameplay compatibility.")
                            .setPositiveButton("Run test",(confirm,w)->{
                                if(!jobBusy)submit(()->Ps2NativeProbe.bootPlay(getApplicationContext(),games.get(index).getName()));
                            }).setNegativeButton("Cancel",null).show())
                        .setNegativeButton("Cancel",null).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){report.setText("Failed: "+e.getMessage());busy(false);}});}
        });
    }
    private void chooseDisc(boolean hle){
        if(jobBusy)return;
        if(hle&&!Ps2NativeProbe.playBundled(this)){report.setText("Play! experimental core not bundled");return;}
        if(!hle&&!biosReady){report.setText("No valid BIOS for ARMSX2");return;}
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
                    new AlertDialog.Builder(this).setTitle(hle?"Play! HLE (experimental)":"ARMSX2 · Play PS2 game")
                        .setItems(labels,(d,index)->{
                            Intent intent=new Intent(this,Ps2PlayerActivity.class);
                            intent.putExtra("disc",games.get(index).getName());intent.putExtra("core",hle?"play":"armsx2");
                            if(hle)new AlertDialog.Builder(this).setTitle("Start experimental Play! session?")
                                .setMessage("No BIOS required. Compatibility, audio, input and safe teardown are not yet device-validated. Quick states are disabled.")
                                .setPositiveButton("Start",(confirm,w)->startActivity(intent)).setNegativeButton("Cancel",null).show();
                            else startActivity(intent);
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
