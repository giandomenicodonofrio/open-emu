package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import android.view.View;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;

/** Runs in :ps2. BIOS operations and native diagnostic share one worker. */
public final class Ps2ProbeActivity extends Activity {
    private static final int IMPORT=210,IMPORT_DISC=211,CARD_IMPORT=220,CARD_EXPORT=230,
        PLAY_CARD_IMPORT=240,PLAY_CARD_EXPORT=250,PLAY_PREVIOUS_EXPORT=260;
    private static final ExecutorService WORKER=Ps2NativeProbe.WORKER;
    private TextView report, firmware;
    private Button run, addBios, choose, remove, importDisc, playDisc, cards, inspectPlay, bootPlay, playHle, playAuto, corePreferences, playCards;
    private TextView engineSummary, engineDetails;
    private boolean biosReady;
    private TextView cardSummary;
    private boolean jobBusy, hasResumed;
    private LinearLayout library, advanced;
    private TextView libraryCount;
    private ProgressBar progress;
    private Button advancedToggle;
    private boolean showAdvanced;
    private final java.util.ArrayList<Button> gameButtons=new java.util.ArrayList<>();
    private interface Job { String execute() throws Exception; }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2) { finish(); return; }
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(DesignTokens.BACKGROUND);
        int p=ProductUi.dp(this,DesignTokens.PAGE);
        root.setPadding(p,p,p,0);
        LinearLayout toolbar=new LinearLayout(this);toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button back=ProductUi.button(this,"‹",v->finish());back.setContentDescription("Back");
        toolbar.addView(back,new LinearLayout.LayoutParams(ProductUi.dp(this,48),ProductUi.dp(this,48)));
        TextView heading=ProductUi.text(this,"PlayStation 2",26,DesignTokens.TEXT,true);
        heading.setPadding(ProductUi.dp(this,12),0,0,0);
        toolbar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));root.addView(toolbar);
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(ProductUi.dp(this,16),ProductUi.dp(this,14),ProductUi.dp(this,16),ProductUi.dp(this,14));
        hero.setBackground(ProductUi.shape(this,DesignTokens.SURFACE,DesignTokens.CARD_RADIUS,true));
        hero.addView(ProductUi.text(this,"YOUR PS2 COLLECTION",12,0xffc7b5ee,true));
        engineSummary=ProductUi.text(this,"Checking availability…",16,DesignTokens.TEXT,true);
        add(hero,engineSummary);
        hero.addView(ProductUi.text(this,"Choose a game to start playing.",13,DesignTokens.SECONDARY,false));
        add(root,hero);
        report=ProductUi.text(this,"Loading your PS2 library…",14,DesignTokens.TEXT,false);
        report.setMaxLines(4);
        report.setBackground(ProductUi.shape(this,DesignTokens.SURFACE,DesignTokens.CONTROL_RADIUS,true));
        report.setPadding(ProductUi.dp(this,12),ProductUi.dp(this,8),ProductUi.dp(this,12),ProductUi.dp(this,8));
        report.setOnClickListener(v->showMessage("PS2 status",report.getText().toString()));
        add(root,report);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);progress.setVisibility(View.GONE);
        root.addView(progress,new LinearLayout.LayoutParams(-1,ProductUi.dp(this,4)));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        importDisc=action(content,"+ Add PS2 game",v->pickDisc());
        ProductUi.primary(importDisc);
        libraryCount=ProductUi.text(this,"Library",DesignTokens.HEADING,DesignTokens.TEXT,true);
        add(content,libraryCount);
        library=new LinearLayout(this);library.setOrientation(LinearLayout.VERTICAL);content.addView(library);
        playAuto=action(content,"Browse all games",v->chooseManagedDisc(false));playAuto.setVisibility(View.GONE);
        SettingsUi.section(content,"Game settings");
        playCards=action(content,"Saved games & backups",v->playCardMenu());
        advancedToggle=action(content,"Advanced settings & diagnostics",v->{
            showAdvanced=!showAdvanced;
            advanced.setVisibility(showAdvanced?View.VISIBLE:View.GONE);
            advancedToggle.setText(showAdvanced?"Hide advanced settings":"Advanced settings & diagnostics");
        });
        advanced=new LinearLayout(this);advanced.setOrientation(LinearLayout.VERTICAL);
        advanced.setVisibility(View.GONE);content.addView(advanced);
        engineDetails=ProductUi.text(this,"",13,DesignTokens.SECONDARY,false);add(advanced,engineDetails);
        SettingsUi.section(advanced,"Emulator");
        corePreferences=action(advanced,"Choose emulator per game",v->chooseManagedDisc(true));
        inspectPlay=action(advanced,"Inspect Play! core (no BIOS)",v->submit(()->Ps2NativeProbe.inspectPlay(getApplicationContext()),true));
        bootPlay=action(advanced,"Test Play! offscreen boot",v->choosePlayDisc());
        SettingsUi.section(advanced,"Optional BIOS (ARMSX2 only)");
        firmware=ProductUi.text(this,"Loading BIOS inventory…",14,DesignTokens.SECONDARY,false);add(advanced,firmware);
        addBios=action(advanced,"Import BIOS for ARMSX2",v->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,IMPORT);
        });
        choose=action(advanced,"Select BIOS",v->chooseBios(false));
        remove=action(advanced,"Remove BIOS",v->chooseBios(true));
        playDisc=action(advanced,"Play once with ARMSX2",v->chooseDisc(false));
        playHle=action(advanced,"Play once with Play!",v->chooseDisc(true));
        SettingsUi.section(advanced,"Memory cards & diagnostics");
        cardSummary=ProductUi.text(this,"",14,DesignTokens.SECONDARY,false);add(advanced,cardSummary);
        cards=action(advanced,"ARMSX2 memory cards",v->cardMenu());
        run=action(advanced,"ARMSX2 initialization probe",v->submit(()->Ps2NativeProbe.initialize(getApplicationContext()),true));
        content.setPadding(0,0,0,ProductUi.dp(this,20));
        setContentView(root);
        submit(()->"Ready. Choose a game or import an ISO/CHD.");
    }
    private void add(LinearLayout parent,View view){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=ProductUi.dp(this,8);
        parent.addView(view,lp);
    }
    private Button action(LinearLayout parent,String text,View.OnClickListener click){
        Button b=ProductUi.button(this,text,click);add(parent,b);return b;
    }
    private void showMessage(String title,String message){
        if(!alive())return;
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("OK",null).setNeutralButton("Copy",(d,w)->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("PS2 status",message));
            }).show();
    }
    private void emptyLibrary(){
        report.setText("No PS2 games imported. Import an ISO or CHD first.");
        new AlertDialog.Builder(this).setTitle("Your PS2 library is empty")
            .setMessage("Play! does not need a BIOS, but it does need a game image. Select an ISO or CHD you are authorized to use. ZIP and RAR archives are not supported here.")
            .setPositiveButton("Import game",(d,w)->pickDisc()).setNegativeButton("Cancel",null).show();
    }
    private void pickDisc(){
        if(jobBusy)return;
        try{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,IMPORT_DISC);
        }catch(android.content.ActivityNotFoundException e){showMessage("Import unavailable","No Android document picker is installed.");}
    }
    private void renderLibrary(java.util.List<String> ids,java.util.List<String> labels,String error){
        library.removeAllViews();gameButtons.clear();
        libraryCount.setText("Your games · "+ids.size());
        playAuto.setVisibility(ids.size()>50?View.VISIBLE:View.GONE);
        if(error!=null){add(library,ProductUi.text(this,error,14,DesignTokens.DANGER,false));return;}
        if(ids.isEmpty()){
            LinearLayout empty=new LinearLayout(this);empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(android.view.Gravity.CENTER);empty.setPadding(ProductUi.dp(this,20),ProductUi.dp(this,22),ProductUi.dp(this,20),ProductUi.dp(this,22));
            empty.setBackground(ProductUi.shape(this,DesignTokens.SURFACE,DesignTokens.CARD_RADIUS,true));
            TextView mark=ProductUi.text(this,"PS2",26,0xffc7b5ee,true);mark.setGravity(android.view.Gravity.CENTER);
            mark.setBackground(ProductUi.shape(this,DesignTokens.ELEVATED,12,false));empty.addView(mark,new LinearLayout.LayoutParams(ProductUi.dp(this,72),ProductUi.dp(this,72)));
            TextView title=ProductUi.text(this,"Your library is empty",18,DesignTokens.TEXT,true);title.setGravity(android.view.Gravity.CENTER);add(empty,title);
            TextView help=ProductUi.text(this,"Add a PlayStation 2 game file (ISO or CHD). A BIOS is not needed when using Play!.",14,DesignTokens.SECONDARY,false);
            help.setGravity(android.view.Gravity.CENTER);add(empty,help);add(library,empty);return;
        }
        for(int i=0;i<Math.min(ids.size(),50);i++){
            final String id=ids.get(i);
            String raw=labels.get(i),title=raw.replaceFirst("(?i)[.](iso|chd)$","");
            if(title.trim().isEmpty())title=raw;
            final String gameTitle=title;
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(ProductUi.dp(this,12),ProductUi.dp(this,12),ProductUi.dp(this,12),ProductUi.dp(this,12));
            card.setBackground(ProductUi.shape(this,DesignTokens.SURFACE,DesignTokens.CARD_RADIUS,true));
            LinearLayout row=new LinearLayout(this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView cover=ProductUi.text(this,"PS2",18,0xffc7b5ee,true);cover.setGravity(android.view.Gravity.CENTER);
            cover.setBackground(ProductUi.shape(this,DesignTokens.ELEVATED,10,false));
            row.addView(cover,new LinearLayout.LayoutParams(ProductUi.dp(this,60),ProductUi.dp(this,70)));
            LinearLayout text=new LinearLayout(this);text.setOrientation(LinearLayout.VERTICAL);text.setPadding(ProductUi.dp(this,12),0,0,0);
            TextView name=ProductUi.text(this,gameTitle,16,DesignTokens.TEXT,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);text.addView(name);
            text.addView(ProductUi.text(this,"PlayStation 2 · "+(id.endsWith(".chd")?"CHD":"ISO"),13,DesignTokens.SECONDARY,false));
            row.addView(text,new LinearLayout.LayoutParams(0,-2,1));card.addView(row);
            LinearLayout actions=new LinearLayout(this);
            Button play=ProductUi.button(this,"Play",v->resolveLaunch(id,null));ProductUi.primary(play);
            play.setContentDescription("Play "+gameTitle);actions.addView(play,new LinearLayout.LayoutParams(0,ProductUi.dp(this,48),1));
            Button settings=ProductUi.button(this,"Options",v->editPreference(id,gameTitle));
            LinearLayout.LayoutParams opt=new LinearLayout.LayoutParams(ProductUi.dp(this,96),ProductUi.dp(this,48));opt.leftMargin=ProductUi.dp(this,8);actions.addView(settings,opt);
            add(card,actions);add(library,card);gameButtons.add(play);gameButtons.add(settings);
        }
        if(ids.size()>50)add(library,ProductUi.text(this,"Showing 50 games. Browse all games to see the rest.",13,DesignTokens.SECONDARY,false));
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
    private void busy(boolean b) { jobBusy=b; progress.setVisibility(b?View.VISIBLE:View.GONE); for(Button game:gameButtons)game.setEnabled(!b); run.setEnabled(!b); addBios.setEnabled(!b); choose.setEnabled(!b); remove.setEnabled(!b); importDisc.setEnabled(!b); playDisc.setEnabled(!b&&biosReady&&Ps2NativeProbe.armsx2Bundled(this)); playAuto.setEnabled(!b); corePreferences.setEnabled(!b); cards.setEnabled(!b); playCards.setEnabled(!b&&Ps2NativeProbe.playBundled(this)); inspectPlay.setEnabled(!b&&Ps2NativeProbe.playBundled(this)); bootPlay.setEnabled(!b&&Ps2NativeProbe.playBundled(this)); playHle.setEnabled(!b&&Ps2NativeProbe.playBundled(this)); }
    private void submit(Job job) { submit(job,false); }
    private void submit(Job job,boolean details) {
        if(jobBusy)return;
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
            catch(Exception e){cardInfo="ARMSX2 memory cards: "+e.getMessage();}
            if(Ps2NativeProbe.playBundled(getApplicationContext())){
                try{cardInfo+="\n\n"+new PlayMemoryCards(getApplicationContext().getFilesDir()).summary();}
                catch(Exception e){cardInfo+="\nPlay! virtual cards: "+e.getMessage();}
            }
            java.util.ArrayList<String> ids=new java.util.ArrayList<>(),labels=new java.util.ArrayList<>();
            String libraryError=null;
            try{
                Ps2DiscStore discs=new Ps2DiscStore(Ps2NativeProbe.base(getApplicationContext()));
                for(java.io.File file:discs.list()){
                    if(file.isFile()){ids.add(file.getName());labels.add(discs.title(file));}
                }
            }catch(Exception e){libraryError="Library error: "+e.getMessage();}
            final String listError=libraryError;
            final String result=message, summary=inventory, cardText=cardInfo;
            final boolean ready=available;
            final boolean bundled=Ps2NativeProbe.playBundled(getApplicationContext());
            final boolean arms=Ps2NativeProbe.armsx2Bundled(getApplicationContext());
            runOnUiThread(()->{ if(alive()) { report.setText(result); firmware.setText(summary); cardSummary.setText(cardText); biosReady=ready;
                Ps2CoreManager.Core automatic=Ps2CoreManager.select(Ps2CoreManager.Choice.AUTO,arms,ready,bundled);
                engineSummary.setText(automatic==Ps2CoreManager.Core.PLAY?"Play! · No BIOS needed":
                    automatic==Ps2CoreManager.Core.ARMSX2?"ARMSX2 · BIOS ready":"Emulator unavailable");
                engineDetails.setText("Automatic · "+(automatic==null?"no eligible engine":automatic.label)+
                    "\nARMSX2 · "+(!arms?"not bundled":ready?"BIOS ready":"BIOS required")+
                    "\nPlay! · "+(bundled?"Experimental player available":"not bundled"));
                renderLibrary(ids,labels,listError);
                busy(false);
                if(details||result.startsWith("Failed:"))showMessage(result.startsWith("Failed:")?"Operation failed":"Diagnostic result",result);
            } });
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||!alive()) return;
        Uri uri=data.getData();
        if(request==PLAY_CARD_IMPORT||request==PLAY_CARD_IMPORT+1){
            if(!Ps2NativeProbe.playBundled(this))return;
            int slot=request-PLAY_CARD_IMPORT;
            submit(()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    new PlayMemoryCards(getFilesDir()).restoreCard(slot,in);
                }
                return "Play! slot "+(slot+1)+" restored. Previous directory retained when present.";
            });return;
        }
        if(request==PLAY_CARD_EXPORT||request==PLAY_CARD_EXPORT+1||
           request==PLAY_PREVIOUS_EXPORT||request==PLAY_PREVIOUS_EXPORT+1){
            if(!Ps2NativeProbe.playBundled(this))return;
            boolean previous=request>=PLAY_PREVIOUS_EXPORT;
            int slot=request-(previous?PLAY_PREVIOUS_EXPORT:PLAY_CARD_EXPORT);
            submit(()->{
                try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                    new PlayMemoryCards(getFilesDir()).exportCard(slot,previous,out);
                }
                return "Play! "+(previous?"previous ":"")+"slot "+(slot+1)+" exported";
            });return;
        }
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
                    final long total=size;
                    return "Imported disc: "+discs.title(discs.importDisc(in,name,size,bytes->runOnUiThread(()->{
                        if(alive()&&jobBusy)report.setText("Importing game · "+(bytes/1048576)+" MiB"+(total>0?" / "+(total/1048576)+" MiB":""));
                    })));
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
    private void playCardMenu(){
        if(jobBusy||!Ps2NativeProbe.playBundled(this))return;
        new AlertDialog.Builder(this).setTitle("Play! virtual memory cards")
            .setItems(new String[]{"Slot 1 (mc0)","Slot 2 (mc1)"},(d,slot)->{
                String[] actions={"Export current ZIP","Restore Open Emu Play! ZIP","Export previous ZIP","Clear previous backup"};
                new AlertDialog.Builder(this).setTitle("Play! slot "+(slot+1))
                    .setItems(actions,(dialog,index)->{
                        if(index==0||index==2){
                            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            i.setType("application/zip");i.addCategory(Intent.CATEGORY_OPENABLE);
                            i.putExtra(Intent.EXTRA_TITLE,"OpenEmu-Play-mc"+slot+(index==2?"-previous":"")+".zip");
                            startActivityForResult(i,(index==2?PLAY_PREVIOUS_EXPORT:PLAY_CARD_EXPORT)+slot);
                        }else if(index==1){
                            new AlertDialog.Builder(this).setTitle("Replace virtual memory card?")
                                .setMessage("Only Open Emu Play! ZIP backups for this slot are supported. The current directory is preserved; an existing previous backup must be exported and cleared first.")
                                .setPositiveButton("Select ZIP",(confirm,w)->{
                                    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                                    i.setType("application/zip");i.addCategory(Intent.CATEGORY_OPENABLE);
                                    startActivityForResult(i,PLAY_CARD_IMPORT+slot);
                                }).setNegativeButton("Cancel",null).show();
                        }else new AlertDialog.Builder(this).setTitle("Delete previous Play! backup?")
                            .setMessage("Export it first if you want to retain it. The current virtual card is not deleted.")
                            .setPositiveButton("Delete",(confirm,w)->submit(()->{
                                new PlayMemoryCards(getFilesDir()).clearPrevious(slot);return "Previous Play! backup cleared";
                            })).setNegativeButton("Cancel",null).show();
                    }).setNegativeButton("Cancel",null).show();
            }).setNegativeButton("Close",null).show();
    }
    private void cardMenu(){
        String[] items={"Export slot 1","Export slot 2","Restore slot 1","Restore slot 2"};
        new AlertDialog.Builder(this).setTitle("ARMSX2 raw memory cards")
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
                    if(labels.length==0){emptyLibrary();return;}
                    new AlertDialog.Builder(this).setTitle("Play! HLE boot diagnostic")
                        .setItems(labels,(d,index)->new AlertDialog.Builder(this)
                            .setTitle("Run offscreen boot test?")
                            .setMessage("No BIOS, controls or audio output. This experimental native test can hang; it does not prove gameplay compatibility.")
                            .setPositiveButton("Run test",(confirm,w)->{
                                if(!jobBusy)submit(()->Ps2NativeProbe.bootPlay(getApplicationContext(),games.get(index).getName()),true);
                            }).setNegativeButton("Cancel",null).show())
                        .setNegativeButton("Cancel",null).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){report.setText("Failed: "+e.getMessage());busy(false);showMessage("Operation failed",report.getText().toString());}});}
        });
    }
    /** List all games even when neither engine is available: users can reset
     * an unavailable preference without importing a BIOS or reinstalling. */
    private void chooseManagedDisc(boolean edit){
        listGames(edit,null);
    }
    private void chooseDisc(boolean hle){
        listGames(false,hle?Ps2CoreManager.Choice.PLAY:Ps2CoreManager.Choice.ARMSX2);
    }
    private void listGames(boolean edit,Ps2CoreManager.Choice once){
        if(jobBusy)return;
        busy(true);
        WORKER.execute(()->{
            try{
                Ps2DiscStore discs=new Ps2DiscStore(Ps2NativeProbe.base(getApplicationContext()));
                Ps2CorePreferences prefs=new Ps2CorePreferences(Ps2NativeProbe.base(getApplicationContext()));
                List<java.io.File> games=discs.list();
                String[] labels=new String[games.size()],ids=new String[games.size()];
                for(int i=0;i<labels.length;i++){
                    ids[i]=games.get(i).getName();
                    String preference;
                    try{preference=Ps2CoreManager.label(prefs.get(ids[i]));}
                    catch(java.io.IOException e){preference="Invalid preference; reset in settings";}
                    labels[i]=discs.title(games.get(i))+"\nEngine: "+preference;
                }
                runOnUiThread(()->{
                    if(!alive())return;
                    busy(false);
                    if(labels.length==0){emptyLibrary();return;}
                    new AlertDialog.Builder(this).setTitle(edit?"Game engine preferences":once==null?"Play PS2 game":"Play once · "+Ps2CoreManager.label(once))
                        .setItems(labels,(d,index)->{
                            if(edit)editPreference(ids[index],labels[index]);
                            else resolveLaunch(ids[index],once);
                        }).setNegativeButton("Cancel",null).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){report.setText("Failed: "+e.getMessage());busy(false);showMessage("Operation failed",report.getText().toString());}});}
        });
    }
    private void editPreference(String disc,String label){
        if(jobBusy)return;
        Ps2CoreManager.Choice[] options={Ps2CoreManager.Choice.AUTO,Ps2CoreManager.Choice.ARMSX2,Ps2CoreManager.Choice.PLAY};
        String[] names={"Automatic (ARMSX2 with BIOS, otherwise Play!)","Always ARMSX2 (requires BIOS)","Always Play! (no BIOS, experimental)"};
        new AlertDialog.Builder(this).setTitle("Engine preference · "+label)
            .setItems(names,(d,index)->{
                if(!jobBusy)submit(()->{
                    new Ps2DiscStore(Ps2NativeProbe.base(getApplicationContext())).resolve(disc);
                    new Ps2CorePreferences(Ps2NativeProbe.base(getApplicationContext())).set(disc,options[index]);
                    return "Engine preference saved: "+Ps2CoreManager.label(options[index]);
                });
            }).setNegativeButton("Cancel",null).show();
    }
    private void resolveLaunch(String disc,Ps2CoreManager.Choice once){
        if(jobBusy)return;
        busy(true);
        WORKER.execute(()->{
            try{
                android.content.Context app=getApplicationContext();
                new Ps2DiscStore(Ps2NativeProbe.base(app)).resolve(disc);
                Ps2CoreManager.Choice preference=once==null?
                    new Ps2CorePreferences(Ps2NativeProbe.base(app)).get(disc):once;
                boolean arms=Ps2NativeProbe.armsx2Bundled(app),play=Ps2NativeProbe.playBundled(app),bios=false;
                // An invalid BIOS inventory is not eligible. It must not block
                // the independent HLE path.
                if(arms&&preference!=Ps2CoreManager.Choice.PLAY){
                    try{bios=Ps2NativeProbe.selectedBiosAvailable(app);}catch(java.io.IOException ignored){}
                }
                Ps2CoreManager.Core selected=Ps2CoreManager.select(preference,arms,bios,play);
                String unavailable=Ps2CoreManager.unavailable(preference,arms,bios,play);
                runOnUiThread(()->{
                    if(!alive())return;
                    busy(false);
                    if(selected==null){report.setText(unavailable);showMessage("Engine unavailable",unavailable);return;}
                    Intent intent=new Intent(this,Ps2PlayerActivity.class);
                    intent.putExtra("disc",disc);intent.putExtra("core",selected.id);
                    if(selected==Ps2CoreManager.Core.PLAY&&!getPreferences(MODE_PRIVATE).getBoolean("play_warning_seen",false))
                        new AlertDialog.Builder(this).setTitle("Play with Play!?")
                            .setMessage("No BIOS is needed. This emulator is experimental; some games may not work. In-game memory card saves are separate from ARMSX2.")
                            .setPositiveButton("Play",(confirm,w)->{if(alive()&&!jobBusy){
                                getPreferences(MODE_PRIVATE).edit().putBoolean("play_warning_seen",true).apply();startActivity(intent);
                            }}).setNegativeButton("Cancel",null).show();
                    else startActivity(intent);
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){report.setText("Failed: "+e.getMessage());busy(false);showMessage("Operation failed",report.getText().toString());}});}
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
                runOnUiThread(()->{ if(alive()) { report.setText("Failed: "+e.getMessage()); busy(false);showMessage("Operation failed",report.getText().toString()); } });
            }
        });
    }
}
