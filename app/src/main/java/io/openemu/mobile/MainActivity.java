package io.openemu.mobile;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.text.TextWatcher;
import android.text.Editable;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

public final class MainActivity extends Activity {
    static { System.loadLibrary("openemu"); }
    private static native int coreOpen(byte[] rom, byte[] save);
    private static native int coreAudioCount();
    private static native boolean coreFrame(int keys,int[] frame,short[] audio);
    private static native byte[] coreSave();
    private static native void coreClose();
    private static native byte[] coreSnapshot();
    private static native boolean coreRestore(byte[] data,int[] frame);
    private static final int PICK=20, EXPORT=21, IMPORT_SAVE=22, PICK_COVER=23, BACKUP_FULL=24, BACKUP_DATA=25, RESTORE_LIBRARY=26, LIMIT=32*1024*1024, STATE_LIMIT=2*1024*1024+32;
    private static final long PERIOD=16742706L;
    private static final int BG=0xff0d1118, PANEL=0xff1a2230, FG=0xfff3f6fc, SUB=0xffa9b5c8, ACCENT=0xffa9c7ff;
    private static final ConsoleSystem DMG=ConsoleSystem.GAME_BOY;
    private final EmulationCore dmgCore=new EmulationCore(){
        public int open(byte[] rom,byte[] save){return coreOpen(rom,save);}
        public boolean frame(int keys,int[] video,short[] audio){return coreFrame(keys,video,audio);}
        public byte[] save(){return coreSave();}
        public byte[] snapshot(){return coreSnapshot();}
        public boolean restore(byte[] data,int[] video){return coreRestore(data,video);}
        public void close(){coreClose();}
        public int width(){return 160;}
        public int height(){return 144;}
        public int audioCount(){return coreAudioCount();}
        public int sampleRate(){return 32768;}
        public long framePeriod(){return PERIOD;}
    };
    private final CoreManager coreManager=new CoreManager(dmgCore,new SameBoyCore(),new MgbaCore(),new NdsCore(),new NesCore(),new SnesCore());
    private EmulationCore core=dmgCore;
    private ConsoleSystem activeSystem=DMG;
    private int[] frame=new int[160*144];
    private short[] sound=new short[dmgCore.audioCount()];
    private Bitmap bitmap=Bitmap.createBitmap(core.width(),core.height(),Bitmap.Config.ARGB_8888);
    private int touchKeys, gamepadKeys, speed=1;
    private final InputLatch inputLatch=new InputLatch();
    private ControllerHub controllers;
    private String pendingGame;
    private byte[] pendingExport;
    private long nextFrame,lastSave;
    private boolean loaded,paused,foreground,muted,importing;
    private boolean backupBusy,coverBusy;
    private String gameId;
    private byte[] lastRam=new byte[0];
    private AudioTrack audio;
    private PspAudioOutput dsAudio;
    private PerformanceTelemetry telemetry;
    private TextView performanceOverlay;
    private boolean showPerformance;
    private long audioShortWrites,audioDroppedSamples;
    private String playerTitle;
    private GameSurface screen;
    private FrameLayout playerRoot;
    private Button playerMenu;
    private LinearLayout editorBar;
    private boolean resumeAfterEdit;
    private PlayerProfile profile=PlayerProfile.defaults();
    private boolean immersive=true;
    private File library, saves, states;
    private ConsoleSystem selected=DMG;
    private boolean playing,home=true,favoritesOnly;
    private boolean returnHome=true;
    private ConsoleSystem libraryFilter;
    private boolean pspOnly;
    private PspLinks psp;
    private ScrollView libraryScroll;
    private int libraryScrollY;
    private LinearLayout gameList;
    private String query="";
    private TextView countLabel;
    private File detailsGame, pendingCover;
    private int sortMode;
    private long playMillis, previousTick;
    private boolean newSession;
    private final android.util.LruCache<String,Bitmap> coverCache=new android.util.LruCache<String,Bitmap>(4*1024*1024){
        @Override protected int sizeOf(String key,Bitmap value){return value.getByteCount();}
    };
    private final Choreographer.FrameCallback tick=this::tick;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        telemetry=new PerformanceTelemetry(this);
        showPerformance=getPreferences(0).getBoolean("show_performance",false);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        library=new File(getFilesDir(),"roms"); library.mkdirs();
        psp=new PspLinks(this);
        if(b!=null){String pending=b.getString("cover_target");if(pending!=null){for(ConsoleSystem system:ConsoleSystem.values()){if(!system.enabled)continue;for(File game:games(system))if(gameKey(game).equals(pending))pendingCover=game;}}}
        saves=new File(getFilesDir(),"saves"); saves.mkdirs();
        states=new File(getFilesDir(),"states"); states.mkdirs();
        immersive=getPreferences(0).getBoolean("player_immersive",true);
        controllers=new ControllerHub(this,getPreferences(0),(mask,resetPending)->{
            gamepadKeys=mask;
            if(resetPending)inputLatch.reset();
            updateInput();
        });
        showHome();
    }

    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private LinearLayout page(){
        LinearLayout l=vertical();l.setBackgroundColor(BG);l.setPadding(dp(18),dp(12),dp(18),dp(10));return l;
    }
    private LinearLayout card(){
        LinearLayout l=vertical();l.setBackground(shape(PANEL,18));l.setPadding(dp(14),dp(12),dp(14),dp(12));return l;
    }
    private void add(LinearLayout parent,View child,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(margin);parent.addView(child,lp);
    }
    private TextView heading(String label,int size){TextView t=text(label,size);t.setTypeface(null,Typeface.BOLD);return t;}
    private TextView secondary(String label){TextView t=text(label,13);t.setTextColor(SUB);return t;}
    private TextView section(String label){TextView t=heading(label,16);t.setPadding(0,dp(9),0,dp(8));return t;}
    private void scrollPage(LinearLayout body){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);sv.setBackgroundColor(BG);sv.addView(body);setContentView(sv);
    }
    private void browsePage(LinearLayout body,int activeTab){
        LinearLayout shell=vertical();shell.setBackgroundColor(BG);
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);sv.setBackgroundColor(BG);sv.addView(body);
        shell.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=row();nav.setBackgroundColor(PANEL);nav.setPadding(dp(8),dp(4),dp(8),dp(4));
        String[] names={"Home","Library","Favorites"};
        for(int i=0;i<names.length;i++){
            final int tab=i;
            Button b=button(names[i],v->{if(tab==0)showHome();else openLibrary(null,tab==2);});
            b.setContentDescription(names[i]+(i==activeTab?", selected":""));
            b.setTextColor(i==activeTab?ACCENT:SUB);
            b.setBackgroundTintList(ColorStateList.valueOf(i==activeTab?0xff26364e:PANEL));
            nav.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));
        }
        shell.addView(nav,new LinearLayout.LayoutParams(-1,-2));setContentView(shell);
        libraryScroll=activeTab==0?null:sv;
        if(libraryScroll!=null){final int y=libraryScrollY;sv.post(()->sv.scrollTo(0,y));}
    }
    private void rememberBrowse(){
        if(detailsGame!=null||playing)return;
        returnHome=home;
        if(!home&&libraryScroll!=null)libraryScrollY=libraryScroll.getScrollY();
    }
    private void returnToBrowse(){
        if(returnHome)showHome();else showLibrary();
    }
    private void openLibrary(ConsoleSystem system,boolean onlyFavorites){
        libraryFilter=system;pspOnly=false;favoritesOnly=onlyFavorites;query="";libraryScrollY=0;
        sortMode=getPreferences(0).getInt("library_sort",1);
        showLibrary();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(pendingCover!=null)out.putString("cover_target",gameKey(pendingCover));
        super.onSaveInstanceState(out);
    }
    private void leavePlayer(){
        playing=false;paused=true;clearInput();stopLoop();saveGame();
        if(getRequestedOrientation()!=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyPlayerInsets();
    }
    private void showHome(){
        leavePlayer();detailsGame=null;home=true;selected=DMG;returnHome=true;libraryScroll=null;
        LinearLayout root=page();
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=heading("Open Emu",30);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        Button quick=button("+ Import",v->pick());quick.setTextColor(BG);quick.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        top.addView(quick,new LinearLayout.LayoutParams(dp(96),dp(48)));add(root,top,4);
        int count=0;long duration=0;
        for(ConsoleSystem system:ConsoleSystem.values())if(system.enabled)for(File f:games(system)){count++;duration+=played(f);}
        int pspCount=psp.games().size();count+=pspCount;
        add(root,secondary(count+" games  •  "+LibraryStats.duration(duration)+" internal play time"),14);
        if(count==0){LinearLayout empty=card();add(empty,heading("Your games, one place",22),8);add(empty,secondary("Import your own game files. Open Emu detects the console automatically and keeps your saves on this device."),12);add(empty,button("Choose game files",v->pick()),0);add(root,empty,12);}
        else add(root,button("Browse all "+count+" games  ›",v->openLibrary(null,false)),12);
        File recent=recentGame();
        if(recent!=null){
            add(root,section("Continue playing"),0);
            LinearLayout hero=card();
            add(hero,secondary(systemOf(recent).label.toUpperCase(Locale.ROOT)),4);
            LinearLayout featured=row();featured.setGravity(Gravity.CENTER_VERTICAL);
            featured.addView(coverView(recent),new LinearLayout.LayoutParams(dp(76),dp(92)));
            LinearLayout words=vertical();words.setPadding(dp(12),0,0,0);
            words.addView(heading(displayName(recent),22));words.addView(secondary(LibraryStats.duration(played(recent))+" played"));
            featured.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(hero,featured,6);
            add(hero,secondary(loaded&&systemOf(recent)==activeSystem&&id(recent).equals(gameId)?"Session paused • resume where you left off":"Resume from in-game save or load a save state"),8);
            Button play=button("▶  Play",v->openGame(recent));play.setTextColor(BG);play.setBackgroundTintList(ColorStateList.valueOf(ACCENT));add(hero,play,0);add(root,hero,12);
        }
        ArrayList<File> recentGames=new ArrayList<>();
        for(ConsoleSystem system:ConsoleSystem.values())if(system.enabled)for(File f:games(system))if(lastPlayed(f)>0&&!f.equals(recent))recentGames.add(f);
        Collections.sort(recentGames,(a,b)->Long.compare(lastPlayed(b),lastPlayed(a)));
        if(!recentGames.isEmpty()){
            add(root,section("Recently played"),0);
            for(int i=0;i<Math.min(3,recentGames.size());i++){
                File game=recentGames.get(i);
                LinearLayout tile=card();add(tile,heading(displayName(game),16),4);
                add(tile,secondary(systemOf(game).label+"  •  "+LibraryStats.duration(played(game))),0);
                tile.setOnClickListener(v->openGame(game));tile.setOnLongClickListener(v->{showDetails(game);return true;});add(root,tile,8);
            }
        }
        add(root,section("Browse systems"),0);
        ConsoleSystem[] systems=ConsoleSystem.values();
        for(int i=0;i<systems.length;i+=2){
            LinearLayout pair=row();
            for(int k=i;k<Math.min(i+2,systems.length);k++){
                ConsoleSystem system=systems[k];
                LinearLayout tile=card();
                TextView mark=heading(system.shortLabel,22);mark.setTextColor(system.accent);
                add(tile,mark,10);
                TextView name=heading(system.label,14);name.setMinLines(2);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);add(tile,name,6);
                add(tile,secondary(gameCount(system)+" games"),0);
                tile.setContentDescription(system.label+", "+gameCount(system)+" games");
                tile.setOnClickListener(v->showSystem(system));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
                if(k==i)lp.rightMargin=dp(8);pair.addView(tile,lp);
            }
            add(root,pair,8);
        }
        LinearLayout portable=card();
        TextView pspMark=heading("PSP",22);pspMark.setTextColor(ACCENT);add(portable,pspMark,6);
        add(portable,heading("PlayStation Portable",17),4);
        add(portable,secondary(pspCount+" linked games · "+(BuildConfig.EMBEDDED_PSP?"Internal PSP (experimental)":"Internal core not included")),4);
        portable.setOnClickListener(v->{libraryFilter=null;pspOnly=true;favoritesOnly=false;query="";libraryScrollY=0;sortMode=getPreferences(0).getInt("library_sort",1);showLibrary();});
        add(root,portable,8);
        add(root,section("Settings"),0);
        add(root,button("Backup & restore",v->showBackupMenu()),8);
        add(root,button("Controller settings",v->chooseControllerConsole()),8);
        add(root,secondary("Game files stay on your device. No ROMs are included."),8);
        browsePage(root,0);
    }
    private File recentGame(){
        String previous=getPreferences(0).getString("last",null);
        if(previous==null||!previous.matches("[0-9a-f]{64}"))return null;
        String lastSystem=getPreferences(0).getString("last_system","gb");
        ConsoleSystem system=lastSystem.equals("snes")?ConsoleSystem.SNES:lastSystem.equals("nes")?ConsoleSystem.NES:lastSystem.equals("nds")?ConsoleSystem.NINTENDO_DS:lastSystem.equals("gba")?ConsoleSystem.GAME_BOY_ADVANCE:lastSystem.equals("gbc")?ConsoleSystem.GAME_BOY_COLOR:DMG;
        File f=new File(romDir(system),previous+"."+system.extension);return f.isFile()?f:null;
    }
    private File romDir(ConsoleSystem system){
        // Keep v0.1/v0.2 paths intact for Game Boy. New cores get their own namespace.
        return system==DMG?library:new File(getFilesDir(),"roms/"+system.id);
    }
    private ConsoleSystem systemOf(File f){return f.getName().endsWith(".sfc")?ConsoleSystem.SNES:f.getName().endsWith(".nes")?ConsoleSystem.NES:f.getName().endsWith(".nds")?ConsoleSystem.NINTENDO_DS:f.getName().endsWith(".gba")?ConsoleSystem.GAME_BOY_ADVANCE:f.getName().endsWith(".gbc")?ConsoleSystem.GAME_BOY_COLOR:DMG;}
    private File scoped(File base,ConsoleSystem system){File dir=system==DMG?base:new File(base,system.id);dir.mkdirs();return dir;}
    private File saveFile(String suffix){return new File(scoped(saves,activeSystem),gameId+suffix);}
    private File[] games(ConsoleSystem system){
        File[] fs=romDir(system).listFiles((d,n)->system.isStoredRom(n));
        return fs==null?new File[0]:fs;
    }
    private int gameCount(ConsoleSystem system){return games(system).length;}
    private String displayName(File f){
        String raw=name(f);return raw.replaceFirst("(?i)\\.(gb|gbc|gba|nds|nes|sfc|smc)$","");
    }
    private String gameKey(File f){return systemOf(f).id+"_"+id(f);}
    private boolean favorite(File f){return getPreferences(0).getBoolean("favorite_"+gameKey(f),false);}
    private long played(File f){return getPreferences(0).getLong("played_"+gameKey(f),0);}
    private long lastPlayed(File f){return getPreferences(0).getLong("recent_"+gameKey(f),0);}
    private int sessions(File f){return getPreferences(0).getInt("sessions_"+gameKey(f),0);}
    private String activeKey(){return activeSystem.id+"_"+gameId;}
    private void recordPlay(){
        if(gameId==null||playMillis<=0)return;
        String key=activeKey();
        SharedPreferences p=getPreferences(0);
        SharedPreferences.Editor e=p.edit().putLong("played_"+key,p.getLong("played_"+key,0)+playMillis)
            .putLong("recent_"+key,System.currentTimeMillis()).putString("last",gameId).putString("last_system",activeSystem.id);
        if(newSession){e.putInt("sessions_"+key,p.getInt("sessions_"+key,0)+1);newSession=false;}
        e.apply();playMillis=0;
    }
    private File coverFile(File f){return new File(scoped(new File(getFilesDir(),"covers"),systemOf(f)),id(f)+".jpg");}
    private View coverView(File f){
        String key=gameKey(f);File file=coverFile(f);
        Bitmap cover=coverCache.get(key);
        if(cover==null&&file.isFile()){
            cover=BitmapFactory.decodeFile(file.getAbsolutePath());
            if(cover!=null)coverCache.put(key,cover);
        }
        if(cover!=null){
            ImageView image=new ImageView(this);image.setImageBitmap(cover);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(shape(BG,10));image.setClipToOutline(true);image.setContentDescription("Cover for "+displayName(f));return image;
        }
        TextView icon=heading(systemOf(f).shortLabel,18);icon.setGravity(Gravity.CENTER);icon.setTextColor(systemOf(f).accent);icon.setBackground(shape(BG,10));return icon;
    }
    private void chooseCover(File f){
        pendingCover=f;Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent,PICK_COVER);
    }
    private void coverResult(int result,Intent data){
        File f=pendingCover;pendingCover=null;
        if(f==null||result!=RESULT_OK||data==null||data.getData()==null)return;
        if(backupBusy||coverBusy){toast("Another library operation is running");return;}
        coverBusy=true;
        Uri uri=data.getData();
        new Thread(()->{
            try{
                byte[] source;
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    if(in==null)throw new IOException("Cannot read image");
                    source=readBounded(in,12*1024*1024);
                }
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(source,0,source.length,opts);
                if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>16000||opts.outHeight>16000)throw new IOException("Invalid image dimensions");
                opts.inJustDecodeBounds=false;opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>768)opts.inSampleSize*=2;
                Bitmap decoded=BitmapFactory.decodeByteArray(source,0,source.length,opts);
                if(decoded==null)throw new IOException("Unsupported image");
                Bitmap small=null;
                try{
                    int w=decoded.getWidth(),h=decoded.getHeight();float scale=Math.min(1f,480f/Math.max(w,h));
                    small=Bitmap.createScaledBitmap(decoded,Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),true);
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    if(!small.compress(Bitmap.CompressFormat.JPEG,88,out))throw new IOException("Image encoding failed");
                    if(!f.isFile())throw new IOException("Game no longer in library");
                    atomicWrite(coverFile(f),out.toByteArray());
                }finally{if(small!=null&&small!=decoded)small.recycle();decoded.recycle();}
                runOnUiThread(()->{coverBusy=false;if(isDestroyed())return;coverCache.remove(gameKey(f));
                    if(!playing&&f.equals(detailsGame))showDetails(f);else if(!playing&&!home&&detailsGame==null)renderGames();
                    toast("Cover updated");
                });
            }catch(Exception e){runOnUiThread(()->{coverBusy=false;if(!isDestroyed())toast("Cover import failed: "+e.getMessage());});}
        },"cover-import").start();
    }
    private void showDetails(File f){
        rememberBrowse();
        if(!f.isFile()){returnToBrowse();return;}
        leavePlayer();home=false;selected=systemOf(f);detailsGame=f;
        LinearLayout root=page();add(root,button("‹ Back",v->returnToBrowse()),8);
        LinearLayout hero=card();LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(coverView(f),new LinearLayout.LayoutParams(dp(110),dp(138)));
        LinearLayout words=vertical();words.setPadding(dp(14),0,0,0);
        add(words,secondary(selected.label.toUpperCase(Locale.ROOT)),4);
        add(words,heading(displayName(f),23),8);
        add(words,secondary(LibraryStats.fileSize(f.length())),2);
        r.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(hero,r,12);
        Button play=button(loaded&&activeSystem==systemOf(f)&&id(f).equals(gameId)?"Resume game":"Play game",v->openGame(f));
        play.setTextColor(BG);play.setBackgroundTintList(ColorStateList.valueOf(ACCENT));add(hero,play,4);
        add(hero,button(favorite(f)?"★ Remove favorite":"☆ Add favorite",v->{getPreferences(0).edit().putBoolean("favorite_"+gameKey(f),!favorite(f)).apply();showDetails(f);}),0);
        add(root,hero,10);
        add(root,section("Activity"),0);
        LinearLayout stats=card();
        add(stats,heading(LibraryStats.duration(played(f))+" played",21),6);
        add(stats,secondary(sessions(f)+" sessions  •  "+(lastPlayed(f)>0?"Last played "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT).format(new Date(lastPlayed(f))):"Not played yet")),8);
        File ram=new File(scoped(saves,systemOf(f)),id(f)+".sav");
        int slots=0;for(int i=0;i<3;i++)if(new File(scoped(states,systemOf(f)),id(f)+"-"+i+".state").isFile())slots++;
        add(stats,secondary((ram.isFile()?"Cartridge save stored":"No cartridge save yet")+(selected==ConsoleSystem.NINTENDO_DS?"  •  DS states not yet available":"  •  "+slots+"/3 state slots")),0);
        add(root,stats,10);
        add(root,section("Manage game"),0);
        add(root,button("Rename game",v->renameGame(f)),4);
        add(root,button("Choose cover image",v->chooseCover(f)),4);
        if(coverFile(f).isFile())add(root,button("Remove cover",v->{new AtomicFile(coverFile(f)).delete();coverCache.remove(gameKey(f));showDetails(f);}),4);
        add(root,button("Remove from library",v->removeGame(f)),4);
        add(root,secondary("Removing a ROM keeps its saves and play history. Reimport the same ROM to restore the entry."),8);
        scrollPage(root);
    }
    private void removeGame(File f){
        new AlertDialog.Builder(this).setTitle("Remove game?").setMessage("Remove only the local ROM for "+displayName(f)+"? Saves and metadata will be retained. Any live session will end.")
            .setPositiveButton("Remove",(d,w)->{
                if(loaded&&systemOf(f)==activeSystem&&id(f).equals(gameId)){
                    if(!saveGame())return;
                    stopLoop();core.close();loaded=false;clearInput();
                }
                if(!f.delete()){toast("Could not remove ROM");return;}
                SharedPreferences p=getPreferences(0);
                if(id(f).equals(p.getString("last",""))&&systemOf(f).id.equals(p.getString("last_system","gb")))p.edit().remove("last").remove("last_system").apply();
                returnToBrowse();toast("Game removed; saves retained");
            }).setNegativeButton("Cancel",null).show();
    }
    private void showSystem(ConsoleSystem system){openLibrary(system,false);}
    private ArrayList<File> libraryFiles(){
        ArrayList<File> all=new ArrayList<>();
        if(!pspOnly)for(ConsoleSystem system:ConsoleSystem.values())if(system.enabled&&(libraryFilter==null||libraryFilter==system))Collections.addAll(all,games(system));
        return all;
    }
    private void showLibrary(){
        leavePlayer();detailsGame=null;home=false;returnHome=false;
        LinearLayout root=page();
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(heading(favoritesOnly?"Favorites":"Library",30),new LinearLayout.LayoutParams(0,-2,1));
        Button addGame=button("+ Import",v->pick());addGame.setTextColor(BG);addGame.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        top.addView(addGame,new LinearLayout.LayoutParams(dp(96),dp(48)));add(root,top,12);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(FG);search.setHintTextColor(SUB);search.setTextSize(15);
        search.setHint("Search titles or consoles");search.setPadding(dp(14),dp(10),dp(14),dp(10));search.setBackground(shape(PANEL,12));search.setText(query);
        add(root,search,8);
        LinearLayout filters=row();
        Spinner systemFilter=new Spinner(this);String[] systemNames=new String[ConsoleSystem.values().length+2];systemNames[0]="All systems";systemNames[systemNames.length-1]="PSP";
        for(ConsoleSystem system:ConsoleSystem.values())systemNames[system.ordinal()+1]=system.shortLabel;
        ArrayAdapter<String> systemAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,systemNames);
        systemAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);systemFilter.setAdapter(systemAdapter);
        systemFilter.setSelection(pspOnly?systemNames.length-1:libraryFilter==null?0:libraryFilter.ordinal()+1);systemFilter.setContentDescription("Filter by console");
        filters.addView(systemFilter,new LinearLayout.LayoutParams(0,dp(48),1));
        Spinner sort=new Spinner(this);
        ArrayAdapter<String> sortAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"Name A–Z","Recently played","Most played"});
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);sort.setAdapter(sortAdapter);
        sort.setSelection(Math.max(0,Math.min(2,sortMode)));sort.setContentDescription("Sort games");
        filters.addView(sort,new LinearLayout.LayoutParams(0,dp(48),1));add(root,filters,8);
        countLabel=secondary("");add(root,countLabel,8);
        gameList=vertical();root.addView(gameList);
        final LinearLayout currentList=gameList;
        systemFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                if(gameList!=currentList||home||playing||detailsGame!=null)return;
                boolean external=position==systemNames.length-1;
                ConsoleSystem next=position==0||external?null:ConsoleSystem.values()[position-1];
                if(libraryFilter!=next||pspOnly!=external){libraryFilter=next;pspOnly=external;libraryScrollY=0;renderGames();}
            }
            public void onNothingSelected(AdapterView<?> parent){}
        });
        sort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                if(gameList!=currentList||home||playing||detailsGame!=null)return;
                if(sortMode!=position){sortMode=position;getPreferences(0).edit().putInt("library_sort",position).apply();renderGames();}
            }
            public void onNothingSelected(AdapterView<?> parent){}
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(gameList==currentList&&!home&&!playing&&detailsGame==null){query=s.toString();libraryScrollY=0;renderGames();}}
            public void afterTextChanged(Editable e){}
        });
        root.setFocusableInTouchMode(true);root.requestFocus();
        renderGames();browsePage(root,favoritesOnly?2:1);
    }
    private void renderGames(){
        if(gameList==null||home||playing||detailsGame!=null)return;
        gameList.removeAllViews();
        ArrayList<Object> entries=new ArrayList<>(libraryFiles());
        if(libraryFilter==null)entries.addAll(psp.games());
        Collections.sort(entries,(x,y)->LibraryQuery.compare(browseTitle(x),browseKey(x),browseRecent(x),browsePlayed(x),browseTitle(y),browseKey(y),browseRecent(y),browsePlayed(y),sortMode));
        int shown=0,total=0;
        for(Object entry:entries){
            if(entry instanceof PspLinks.Game){
                PspLinks.Game game=(PspLinks.Game)entry;
                if(favoritesOnly&&!game.favorite)continue;
                total++;
                String text=LibraryQuery.normalize(game.title()+" PSP PlayStation Portable");
                boolean match=true;
                for(String term:LibraryQuery.normalize(query).split("\\s+"))if(!text.contains(term)){match=false;break;}
                if(!match)continue;
                shown++;add(gameList,pspTile(game),8);continue;
            }
            File f=(File)entry;
            if(favoritesOnly&&!favorite(f))continue;
            total++;
            ConsoleSystem system=systemOf(f);
            if(!LibraryQuery.matches(query,displayName(f),system))continue;
            shown++;
            LinearLayout tile=card();LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(coverView(f),new LinearLayout.LayoutParams(dp(60),dp(76)));
            LinearLayout words=vertical();words.setPadding(dp(12),0,dp(4),0);
            TextView label=heading(displayName(f),16);label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(label);
            TextView platform=secondary(system.shortLabel+"  •  "+(played(f)>0?LibraryStats.duration(played(f))+" played":"Ready to play"));words.addView(platform);
            r.addView(words,new LinearLayout.LayoutParams(0,-2,1));
            Button star=button(favorite(f)?"★":"☆",v->{getPreferences(0).edit().putBoolean("favorite_"+gameKey(f),!favorite(f)).apply();renderGames();});
            star.setContentDescription(favorite(f)?"Remove favorite":"Add favorite");star.setTextColor(ACCENT);r.addView(star,new LinearLayout.LayoutParams(dp(44),dp(48)));
            Button info=button("⋯",v->showDetails(f));info.setContentDescription("Game details for "+displayName(f));r.addView(info,new LinearLayout.LayoutParams(dp(44),dp(48)));
            tile.addView(r);tile.setOnClickListener(v->openGame(f));tile.setOnLongClickListener(v->{showDetails(f);return true;});
            add(gameList,tile,8);
        }
        countLabel.setText(shown+" of "+total+(favoritesOnly?" favorites":" games"));
        if(shown==0){
            LinearLayout empty=card();
            add(empty,heading(total==0?(favoritesOnly?"No favorites yet":"No games here"):"No matching games",18),6);
            add(empty,secondary(total==0?(favoritesOnly?"Tap the star beside a game to keep it here.":pspOnly?"Import an ISO, CSO or PBP file to link a PSP game.":"Import game files to start playing."):"Try a different title or console."),8);
            if(favoritesOnly)add(empty,button("Browse library",v->openLibrary(null,false)),0);
            else if(total==0)add(empty,button("Import games",v->pick()),0);
            else add(empty,button("Clear filters",v->openLibrary(null,false)),0);
            add(gameList,empty,8);
        }
    }
    private String browseTitle(Object entry){return entry instanceof File?displayName((File)entry):((PspLinks.Game)entry).title();}
    private String browseKey(Object entry){return entry instanceof File?gameKey((File)entry):"psp_"+((PspLinks.Game)entry).id;}
    private long browseRecent(Object entry){return entry instanceof File?lastPlayed((File)entry):((PspLinks.Game)entry).recent;}
    private long browsePlayed(Object entry){return entry instanceof File?played((File)entry):0;}
    private View pspTile(PspLinks.Game game){
        LinearLayout tile=card(),r=row();r.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon=heading("PSP",16);icon.setTextColor(ACCENT);icon.setGravity(Gravity.CENTER);icon.setBackground(shape(BG,10));
        r.addView(icon,new LinearLayout.LayoutParams(dp(60),dp(76)));
        LinearLayout words=vertical();words.setPadding(dp(12),0,dp(4),0);
        TextView label=heading(game.title(),16);label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(label);
        words.addView(secondary(BuildConfig.EMBEDDED_PSP?"PSP · Internal core (experimental)":"PSP · Native build required"));r.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        Button star=button(game.favorite?"★":"☆",v->{psp.favorite(game);renderGames();});star.setTextColor(ACCENT);star.setContentDescription(game.favorite?"Remove favorite":"Add favorite");
        r.addView(star,new LinearLayout.LayoutParams(dp(44),dp(48)));
        Button info=button("⋯",v->pspOptions(game));info.setContentDescription("Options for "+game.title());r.addView(info,new LinearLayout.LayoutParams(dp(44),dp(48)));
        tile.addView(r);tile.setOnClickListener(v->launchPsp(game));tile.setOnLongClickListener(v->{pspOptions(game);return true;});
        return tile;
    }
    private void pspOptions(PspLinks.Game game){
        new AlertDialog.Builder(this).setTitle(game.title()).setItems(new String[]{"Play in Open Emu","Performance settings","PSP diagnostics","Vulkan diagnostic","Remove library link"},(d,i)->{
            if(i==0)launchPsp(game);
            else if(i==1)showPspPerformance(game);
            else if(i==2)showPspDiagnostics();
            else if(i==3)startActivity(new Intent(this,PspVulkanProbeActivity.class));
            else new AlertDialog.Builder(this).setTitle("Remove PSP link?").setMessage("Only the Open Emu library entry will be removed. Your original game file and PSP saves stay unchanged.")
                .setPositiveButton("Remove",(x,y)->{psp.remove(game);renderGames();}).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Cancel",null).show();
    }
    private void showPspPerformance(PspLinks.Game game){
        LinearLayout form=vertical();form.setPadding(dp(18),dp(10),dp(18),dp(10));form.setBackgroundColor(BG);
        add(form,secondary("Settings apply next launch. OpenGL uses the GPU; JIT accelerates PSP CPU execution. Compatibility uses the previous software interpreter. After an interrupted session the next launch can fall back to a safer mode."),10);
        Spinner mode=profileChoice(form,"Emulation mode",new String[]{"Compatibility (software + interpreter)","Fast CPU (software + JIT)","Hardware (OpenGL + JIT)","Experimental (Vulkan + JIT, 1×)"},Math.max(0,Math.min(3,getPreferences(0).getInt("psp_mode_"+game.id,2))));
        Spinner skip=profileChoice(form,"Frame skipping",new String[]{"Off (recommended)","Skip 1 frame","Skip 2 frames"},Math.max(0,Math.min(2,getPreferences(0).getInt("psp_skip_"+game.id,0))));
        Spinner scale=profileChoice(form,"Internal resolution",new String[]{"1× · 480 × 272 (native)","2× · 960 × 544","3× · 1440 × 816","4× · 1920 × 1088"},Math.max(0,Math.min(3,getPreferences(0).getInt("psp_scale_"+game.id,1)-1)));
        add(form,secondary("OpenGL supports 1×–4×. Vulkan is experimental, uses 1× and may require reopening after a surface change or driver error. Run Vulkan diagnostic first. Software uses 1×. Changes apply on reopening."),8);
        add(form,secondary("Frame skipping can improve emulation speed but reduces visual smoothness. Try hardware mode first."),8);
        new AlertDialog.Builder(this).setTitle("PSP performance").setView(form).setPositiveButton("Apply",(d,w)->{
            getPreferences(0).edit().putInt("psp_mode_"+game.id,mode.getSelectedItemPosition()).putInt("psp_skip_"+game.id,skip.getSelectedItemPosition()).putInt("psp_scale_"+game.id,scale.getSelectedItemPosition()+1).apply();
            toast("PSP settings saved");
        }).setNegativeButton("Cancel",null).show();
    }
    private void showPspDiagnostics(){
        String report=PspDiagnostics.report(this);
        new AlertDialog.Builder(this).setTitle("PSP diagnostics").setMessage(report)
            .setPositiveButton("Copy report",(d,w)->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("Open Emu PSP diagnostics",report));toast("Report copied");}
            }).setNegativeButton("Close",null).show();
    }
    private void launchPsp(PspLinks.Game game){
        if(!BuildConfig.EMBEDDED_PSP){
            new AlertDialog.Builder(this).setTitle("Internal PSP build required")
                .setMessage("This development build excludes PSP. Install the default ARM64 Open Emu APK from the Android APK workflow. No separate emulator app is needed.")
                .setPositiveButton("OK",null).show();return;
        }
        if(backupBusy||importing||coverBusy){toast("Another library operation is running");return;}
        if(!saveGame())return;
        if(!psp.hasGrant(game.uri)){toast("File access expired. Import the original file again.");return;}
        try{
            Intent intent=new Intent(this,PspPlayerActivity.class);
            intent.setData(game.uri);intent.putExtra("name",game.name);intent.putExtra("gameKey",game.id);
            intent.putExtra("pspMode",getPreferences(0).getInt("psp_mode_"+game.id,2));
            intent.putExtra("pspSkip",getPreferences(0).getInt("psp_skip_"+game.id,0));
            intent.putExtra("pspScale",getPreferences(0).getInt("psp_scale_"+game.id,1));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);psp.launched(game);renderGames();
        }catch(Exception e){toast("Cannot open PSP player: "+e.getMessage());}
    }
    private void renameGame(File f){
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(displayName(f));
        new AlertDialog.Builder(this).setTitle("Rename game").setView(input).setPositiveButton("Save",(d,w)->{
            String value=input.getText().toString().trim();if(value.isEmpty())return;
            getPreferences(0).edit().putString("name_"+id(f),value).apply();if(f.equals(detailsGame))showDetails(f);else renderGames();
        }).setNegativeButton("Cancel",null).show();
    }
    private void showPlayer(File f){
        rememberBrowse();
        playing=true;home=false;selected=activeSystem;detailsGame=null;playerTitle=displayName(f);
        applyGameOrientation();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyPlayerInsets();
        profile=loadProfile(activeSystem);
        playerRoot=new FrameLayout(this);playerRoot.setBackgroundColor(0xff000000);
        screen=new GameSurface(this,activeSystem,bitmap,profile,getPreferences(0),mask->{touchKeys=mask;updateInput();});
        if(activeSystem==ConsoleSystem.NINTENDO_DS){
            final EmulationCore dsCore=core;
            screen.setStylus(new GameSurface.Stylus(){
                public void changed(int x,int y,boolean down){
                    if(playing&&loaded&&foreground&&!paused&&hasWindowFocus()&&core==dsCore){dsCore.touch(x,y,down);telemetry.input();}
                    else dsCore.resetTouch();
                }
                public void cancelled(){dsCore.resetTouch();}
            });
        }
        playerRoot.addView(screen,new FrameLayout.LayoutParams(-1,-1));
        performanceOverlay=PerformanceTelemetry.attach(this,playerRoot);
        PerformanceTelemetry.display(performanceOverlay,showPerformance,telemetry.overlay());
        playerMenu=button("⋯",v->showPlayerMenu(v));
        playerMenu.setContentDescription("Player menu: pause, saves and settings");
        playerMenu.setTextSize(25);playerMenu.setBackgroundTintList(ColorStateList.valueOf(0xbb253044));
        FrameLayout.LayoutParams menuParams=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.RIGHT);
        menuParams.topMargin=dp(4);menuParams.rightMargin=dp(4);
        playerRoot.addView(playerMenu,menuParams);editorBar=null;
        setContentView(playerRoot);syncLoop();
    }
    private void togglePause(){
        if(!loaded)return;
        paused=!paused;if(paused)saveGame();syncLoop();
    }
    private void editLayout(){
        if(!loaded||screen==null||screen.isEditing())return;
        resumeAfterEdit=!paused;paused=true;saveGame();syncLoop();screen.beginEdit();
        if(!screen.isEditing()){paused=!resumeAfterEdit;syncLoop();return;}
        playerMenu.setVisibility(View.GONE);
        PerformanceTelemetry.display(performanceOverlay,false,"");
        editorBar=row();editorBar.setBackgroundColor(0xea161e2a);editorBar.setPadding(dp(3),dp(2),dp(3),dp(2));
        String[] labels={"Select","−","+","Reset","Cancel","Done"};
        for(int i=0;i<labels.length;i++){
            final int action=i;
            Button b=button(labels[i],v->{
                switch(action){
                    case 0:new AlertDialog.Builder(this).setTitle("Select layout element").setItems(screen.elementNames(),(d,n)->screen.selectElement(n)).show();break;
                    case 1:screen.resizeSelected(1/1.10f);break;
                    case 2:screen.resizeSelected(1.10f);break;
                    case 3:screen.resetLayout();break;
                    case 4:finishLayout(false);break;
                    case 5:finishLayout(true);break;
                }
            });
            b.setTextSize(12);b.setMinHeight(dp(48));
            if(i==5){b.setTextColor(BG);b.setBackgroundTintList(ColorStateList.valueOf(ACCENT));}
            editorBar.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
        playerRoot.addView(editorBar,lp);
        toast("Select or tap an element, drag to move, pinch or use + / − to resize. Done saves this orientation.");
    }
    private void finishLayout(boolean save){
        if(screen==null||!screen.isEditing())return;
        screen.finishEdit(save);
        if(editorBar!=null){playerRoot.removeView(editorBar);editorBar=null;}
        playerMenu.setVisibility(View.VISIBLE);
        PerformanceTelemetry.display(performanceOverlay,showPerformance,telemetry.overlay());
        paused=!resumeAfterEdit;syncLoop();
    }
    // Legacy immersive flags intentionally used for API 23+ compatibility.
    private void applyPlayerInsets(){
        int flags=playing&&immersive?View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY:0;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }
    private String orientationKey(){return activeSystem.id+"_landscape";}
    private boolean landscapePreferred(){return getPreferences(0).getBoolean(orientationKey(),activeSystem==ConsoleSystem.GAME_BOY_ADVANCE||activeSystem==ConsoleSystem.NES||activeSystem==ConsoleSystem.SNES);}
    private void applyGameOrientation(){
        setRequestedOrientation(landscapePreferred()?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }
    private void showPlayerMenu(View anchor){
        PopupMenu menu=new PopupMenu(this,anchor);
        menu.getMenu().add(0,6,0,paused?"Resume":"Pause");
        menu.getMenu().add(0,7,1,"Saves");
        menu.getMenu().add(0,8,2,"Speed: "+speed+"× (tap to change)");
        menu.getMenu().add(0,9,3,"Edit screen & controls");
        menu.getMenu().add(0,10,4,screen.controlsHidden()?"Show touch controls":"Hide touch controls");
        menu.getMenu().add(0,1,5,"Display & input settings");
        menu.getMenu().add(0,2,6,muted?"Unmute":"Mute");
        menu.getMenu().add(0,3,7,immersive?"Show system bars":"Fullscreen");
        menu.getMenu().add(0,5,8,landscapePreferred()?"Switch to portrait":"Switch to landscape");
        menu.getMenu().add(0,4,9,"Controls help");
        menu.getMenu().add(0,12,10,"Physical controller settings");
        menu.getMenu().add(0,13,11,showPerformance?"Hide performance stats":"Show performance stats");
        menu.getMenu().add(0,14,12,"Performance report");
        menu.getMenu().add(0,11,13,"Return to library");
        menu.setOnMenuItemClickListener(item->{
            switch(item.getItemId()){
                case 6:togglePause();break;
                case 7:showSaves();break;
                case 8:speed=speed==1?2:speed==2?3:1;syncLoop();toast("Speed: "+speed+"×");break;
                case 9:editLayout();break;
                case 10:clearInput();screen.toggleControls();break;
                case 11:returnToBrowse();break;
                case 12:showControllerSettings(activeSystem);break;
                case 13:showPerformance=!showPerformance;getPreferences(0).edit().putBoolean("show_performance",showPerformance).apply();PerformanceTelemetry.display(performanceOverlay,showPerformance,telemetry.overlay());break;
                case 14:paused=true;syncLoop();PerformanceTelemetry.reportDialog(this,telemetry.report()).show();break;
                case 1:showPlayerSettings();break;
                case 2:muted=!muted;syncLoop();break;
                case 3:immersive=!immersive;getPreferences(0).edit().putBoolean("player_immersive",immersive).apply();applyPlayerInsets();break;
                case 5:
                    getPreferences(0).edit().putBoolean(orientationKey(),!landscapePreferred()).apply();
                    clearInput();if(screen!=null)screen.reset();applyGameOrientation();break;
                case 4:
                    paused=true;syncLoop();
                    new AlertDialog.Builder(this).setTitle("Controls").setMessage("Use the translucent controls with multiple fingers. Open Edit screen & controls to move or resize every button and display. You can hide touch controls when using a physical controller. The DS lower screen accepts touch; buttons placed over it take priority.").setPositiveButton("OK",null).show();break;
            }
            return true;
        });menu.show();
    }
    private String profileKey(ConsoleSystem system){return "profile_"+system.id+"_";}
    private PlayerProfile loadProfile(ConsoleSystem system){
        SharedPreferences p=getPreferences(0);String k=profileKey(system);
        int old=system==DMG?p.getInt("display_style_gb",0):0;
        return new PlayerProfile(p.getInt(k+"theme",0),p.getInt(k+"size",100),p.getInt(k+"opacity",65),p.getInt(k+"filter",old),
            p.getBoolean(k+"left",false),p.getBoolean(k+"haptics",false),p.getBoolean(k+"ab",false),p.getBoolean(k+"xy",false));
    }
    private void applyProfile(PlayerProfile next){
        String k=profileKey(activeSystem);
        getPreferences(0).edit().putInt(k+"theme",next.theme).putInt(k+"size",next.size).putInt(k+"opacity",next.opacity).putInt(k+"filter",next.filter)
            .putBoolean(k+"left",next.leftHanded).putBoolean(k+"haptics",next.haptics).putBoolean(k+"ab",next.swapAB).putBoolean(k+"xy",next.swapXY).apply();
        profile=next;clearInput();if(screen!=null)screen.setProfile(next);
    }
    private Spinner profileChoice(LinearLayout root,String label,String[] items,int selected){
        root.addView(secondary(label));
        Spinner spinner=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);spinner.setSelection(selected);spinner.setContentDescription(label);
        root.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));return spinner;
    }
    private SeekBar profileSlider(LinearLayout root,String label,int min,int max,int value){
        TextView title=secondary(label+" · "+value+"%");
        root.addView(title);
        SeekBar bar=new SeekBar(this);bar.setMax(max-min);bar.setProgress(value-min);bar.setContentDescription(label);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){title.setText(label+" · "+(min+progress)+"%");}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        root.addView(bar,new LinearLayout.LayoutParams(-1,dp(48)));return bar;
    }
    private CheckBox profileCheck(LinearLayout root,String label,boolean checked){
        CheckBox box=new CheckBox(this);box.setText(label);box.setTextColor(FG);box.setChecked(checked);box.setMinHeight(dp(48));root.addView(box);return box;
    }
    private void chooseControllerConsole(){
        String[] names=new String[ConsoleSystem.values().length];
        for(ConsoleSystem system:ConsoleSystem.values())names[system.ordinal()]=system.label;
        new AlertDialog.Builder(this).setTitle("Controller settings · choose console")
            .setItems(names,(d,i)->showControllerSettings(ConsoleSystem.values()[i])).setNegativeButton("Cancel",null).show();
    }
    private void resumeAfterControllerSettings(boolean resume,ConsoleSystem system){
        if(resume&&playing&&loaded&&activeSystem==system){paused=false;syncLoop();}
    }
    private void showControllerSettings(ConsoleSystem system){
        final boolean resume=playing&&loaded&&!paused;
        if(playing){paused=true;syncLoop();}
        ArrayList<InputDevice> devices=controllers.devices();
        if(devices.isEmpty()){
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("No controller detected")
                .setMessage("Connect a Bluetooth or USB gamepad in Android settings, then return to Open Emu and reopen Controller settings. Touch controls remain available.")
                .setPositiveButton("OK",null).create();
            dialog.setOnDismissListener(d->resumeAfterControllerSettings(resume,system));dialog.show();return;
        }
        String[] names=new String[devices.size()];
        for(int i=0;i<names.length;i++){InputDevice device=devices.get(i);names[i]=device.getName()+" · "+Integer.toHexString(device.getVendorId())+":"+Integer.toHexString(device.getProductId());}
        final boolean[] chosen={false};
        AlertDialog picker=new AlertDialog.Builder(this).setTitle("Choose controller · "+system.shortLabel)
            .setItems(names,(d,i)->{chosen[0]=true;editController(system,devices.get(i),resume);})
            .setNegativeButton("Cancel",null).create();
        picker.setOnDismissListener(d->{if(!chosen[0])resumeAfterControllerSettings(resume,system);});picker.show();
    }
    private void editController(ConsoleSystem system,InputDevice device,boolean resume){
        final PlayerProfile defaults=loadProfile(system);
        final ControllerProfile[] draft={controllers.load(system,device,defaults)};
        LinearLayout form=vertical();form.setPadding(dp(18),dp(8),dp(18),dp(12));form.setBackgroundColor(BG);
        add(form,secondary(device.getName()+" · "+system.label+"\nTap an action and press the desired physical button. A button can be assigned to only one action."),10);
        Spinner stick=profileChoice(form,"Analog stick for movement",new String[]{"Disabled","Left stick","Right stick"},draft[0].stick);
        SeekBar deadZone=profileSlider(form,"Analog dead zone",10,70,draft[0].deadZone);
        add(form,secondary("D-pad hat axes always control movement. The dead zone filters small stick movements."),10);
        Button[] bindings=new Button[ControllerProfile.BITS.length];
        Runnable refresh=()->{
            for(int i=0;i<bindings.length;i++)if(bindings[i]!=null){
                int code=draft[0].keys[i];
                bindings[i].setText(ControllerProfile.LABELS[i]+"  ·  "+(code==0?"Not assigned":KeyEvent.keyCodeToString(code).replace("KEYCODE_","")));
            }
        };
        int allowed=ControllerProfile.supported(system);
        for(int i=0;i<bindings.length;i++){
            if((allowed&ControllerProfile.BITS[i])==0)continue;
            final int index=i;
            LinearLayout row=row();Button bind=button("",v->captureControllerButton(device,index,draft[0],refresh));
            bindings[i]=bind;bind.setContentDescription("Assign "+ControllerProfile.LABELS[i]);row.addView(bind,new LinearLayout.LayoutParams(0,dp(48),1));
            Button clear=button("Clear",v->{draft[0].bind(index,0);refresh.run();});
            clear.setContentDescription("Unassign "+ControllerProfile.LABELS[i]);row.addView(clear,new LinearLayout.LayoutParams(dp(72),dp(48)));
            add(form,row,4);
        }
        refresh.run();
        add(form,button("Reset mapping",v->{
            draft[0]=new ControllerProfile(ControllerHub.defaults(defaults));
            stick.setSelection(draft[0].stick);deadZone.setProgress(draft[0].deadZone-10);refresh.run();
        }),8);
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Configure controller").setView(scroll)
            .setPositiveButton("Apply",(d,w)->{
                draft[0].stick=stick.getSelectedItemPosition();draft[0].deadZone=10+deadZone.getProgress();
                clearInput();controllers.save(system,device,draft[0]);toast("Controller profile saved");
            }).setNegativeButton("Cancel",null).create();
        dialog.setOnDismissListener(d->resumeAfterControllerSettings(resume,system));dialog.show();
    }
    private void captureControllerButton(InputDevice device,int index,ControllerProfile draft,Runnable refresh){
        final int[] pending={0};
        AlertDialog capture=new AlertDialog.Builder(this).setTitle("Assign "+ControllerProfile.LABELS[index])
            .setMessage("Press and release a button on "+device.getName()+". System buttons such as Back and volume cannot be assigned.")
            .setNegativeButton("Cancel",null).create();
        capture.setOnKeyListener((dialog,key,event)->{
            InputDevice source=event.getDevice();
            if(!ControllerHub.isController(source)||source.getId()!=device.getId()||!ControllerHub.identity(source).equals(ControllerHub.identity(device))||!ControllerHub.bindable(key))return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                if(event.getRepeatCount()==0)pending[0]=key;return true;
            }
            if(event.getAction()==KeyEvent.ACTION_UP){
                if(pending[0]==key){draft.bind(index,key);refresh.run();capture.dismiss();}
                return true;
            }
            return true;
        });capture.show();
    }
    private void showPlayerSettings(){
        final boolean wasRunning=!paused;final ConsoleSystem system=activeSystem;
        paused=true;syncLoop();
        LinearLayout form=vertical();form.setPadding(dp(20),dp(8),dp(20),dp(12));form.setBackgroundColor(BG);
        add(form,secondary("Settings apply only to "+system.label+". Use Edit screen & controls to arrange your layout."),12);
        Spinner filter=profileChoice(form,"Video filter",new String[]{"Original pixels","Grayscale","Amber","Smooth","Scanlines"},profile.filter);
        SeekBar opacity=profileSlider(form,"Control opacity",45,100,profile.opacity);
        CheckBox vibration=profileCheck(form,"Haptic feedback",profile.haptics);
        CheckBox ab=profileCheck(form,"Swap A/B in default controller mapping",profile.swapAB);
        CheckBox xy=profileCheck(form,"Swap X/Y in default controller mapping",profile.swapXY);
        xy.setVisibility(system==ConsoleSystem.NINTENDO_DS||system==ConsoleSystem.SNES?View.VISIBLE:View.GONE);
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Display & input · "+system.shortLabel).setView(scroll)
            .setPositiveButton("Apply",(d,w)->{
                if(playing&&loaded&&activeSystem==system)applyProfile(new PlayerProfile(0,profile.size,45+opacity.getProgress(),filter.getSelectedItemPosition(),profile.leftHanded,vibration.isChecked(),ab.isChecked(),xy.isChecked()));
            })
            .setNeutralButton("Reset defaults",(d,w)->{if(playing&&loaded&&activeSystem==system)applyProfile(new PlayerProfile(0,100,65,0,false,false,false,false));})
            .setNegativeButton("Cancel",null).create();
        dialog.setOnDismissListener(d->{if(wasRunning&&playing&&loaded&&activeSystem==system){paused=false;syncLoop();}});
        dialog.show();
    }
    @Override public void onBackPressed(){
        if(playing&&screen!=null&&screen.isEditing()){finishLayout(false);return;}
        if(playing){returnToBrowse();return;}
        if(detailsGame!=null){returnToBrowse();return;}
        if(!home){showHome();return;}
        if(loaded&&!saveGame())return;
        super.onBackPressed();
    }

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(FG);return t;}
    private Button button(String s,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(FG);b.setBackgroundTintList(ColorStateList.valueOf(PANEL));b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(4),0,dp(4),0);b.setOnClickListener(l);return b;}
    private Button key(String s,int bit){
        Button b=button(s,v->{});
        b.setOnTouchListener((v,e)->{switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN: touchKeys|=bit;updateInput();v.setPressed(true);return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:touchKeys&=~bit;updateInput();v.setPressed(false);if(e.getActionMasked()==MotionEvent.ACTION_UP)v.performClick();return true;
            default:return true;
        }});return b;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void showBackupMenu(){
        if(importing||backupBusy||coverBusy){toast("Another library operation is running");return;}
        new AlertDialog.Builder(this).setTitle("Backup & restore")
            .setItems(new String[]{"Export full library (including ROMs)","Export saves & settings (without ROMs)","Restore missing files from backup"},(d,i)->{
                if(i==2){
                    new AlertDialog.Builder(this).setTitle("Restore your library")
                        .setMessage("Use only a backup you created or trust. Existing files and settings will be kept. Missing files and preferences will be added. Any paused game session will end after saving cartridge RAM. Save states may require the same core version and device architecture.")
                        .setPositiveButton("Choose backup",(x,y)->{
                            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);
                            startActivityForResult(intent,RESTORE_LIBRARY);
                        }).setNegativeButton("Cancel",null).show();
                    return;
                }
                boolean full=i==0;
                new AlertDialog.Builder(this).setTitle(full?"Export full library":"Export saves & settings")
                    .setMessage((full?"Includes your locally imported ROMs. Only transfer games you have the right to use. ":"ROMs are not included; reimport the same ROMs to use the restored progress. ")+"Includes saved cartridge RAM, saved state slots, covers, favorites, statistics, layouts and controller settings for internal emulators. PSP links and native PSP saves are not included. The archive is not encrypted. Unsaved live game position is not included.")
                    .setPositiveButton("Choose destination",(x,y)->{
                        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.setType("application/zip");intent.addCategory(Intent.CATEGORY_OPENABLE);
                        String date=new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date());
                        intent.putExtra(Intent.EXTRA_TITLE,"OpenEmu-"+(full?"library-":"data-")+date+".zip");
                        startActivityForResult(intent,full?BACKUP_FULL:BACKUP_DATA);
                    }).setNegativeButton("Cancel",null).show();
            }).setNegativeButton("Cancel",null).show();
    }
    private void validateBackupCover(String path,File file)throws IOException{
        if(!path.startsWith("covers/"))return;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>480||opts.outHeight>480||!"image/jpeg".equals(opts.outMimeType))throw new IOException("Invalid cover image");
    }
    private void mergeBackupPreferences(LibraryBackup.Staged data,LibraryBackup.Result result)throws IOException{
        SharedPreferences prefs=getPreferences(0);
        SharedPreferences.Editor edit=prefs.edit();
        boolean keepLast=prefs.contains("last")||prefs.contains("last_system")||
            !data.preferences.containsKey("last")||!data.preferences.containsKey("last_system");
        for(Map.Entry<String,Object> e:data.preferences.entrySet()){
            String key=e.getKey();Object value=e.getValue();
            if(prefs.contains(key)||(keepLast&&(key.equals("last")||key.equals("last_system")))){result.preferencesSkipped++;continue;}
            if(value instanceof String)edit.putString(key,(String)value);
            else if(value instanceof Long)edit.putLong(key,(Long)value);
            else if(value instanceof Integer)edit.putInt(key,(Integer)value);
            else if(value instanceof Boolean)edit.putBoolean(key,(Boolean)value);
            else continue;
            result.preferences++;
        }
        if(!edit.commit())throw new IOException("Could not persist restored preferences");
    }
    private void handleLibraryBackup(int request,Uri uri){
        if(importing||backupBusy||coverBusy){toast("Another library operation is running");return;}
        if(playing){toast("Return to Home before using backups");return;}
        stopLoop();if(!saveGame())return;
        boolean restore=request==RESTORE_LIBRARY;
        if(restore&&loaded){clearInput();core.close();loaded=false;gameId=null;lastRam=new byte[0];}
        backupBusy=true;
        Map<String,?> snapshot=new HashMap<>(getPreferences(0).getAll());
        ProgressDialog progress=new ProgressDialog(this);
        progress.setTitle(restore?"Validating backup":"Exporting backup");progress.setMessage("Keep Open Emu open. Large libraries require additional storage and time.");progress.setIndeterminate(true);progress.setCancelable(false);progress.show();
        new Thread(()->{
            String message;boolean ok=false;
            try{
                if(restore){
                    try(InputStream in=getContentResolver().openInputStream(uri);
                        LibraryBackup.Staged data=LibraryBackup.stage(in,new File(getFilesDir(),"backup-staging"),this::validateBackupCover,count->{
                            if(count%10==0)runOnUiThread(()->{if(!isDestroyed())progress.setMessage(count+" entries validated");});
                        })){
                        runOnUiThread(()->{if(!isDestroyed())progress.setTitle("Restoring missing files");});
                        LibraryBackup.Result result=data.install(getFilesDir());
                        try{mergeBackupPreferences(data,result);}catch(IOException error){data.rollback();throw error;}
                        message=result.restored+" files restored · "+result.skipped+" existing files kept\n\n"+result.preferences+" settings restored · "+result.preferencesSkipped+" existing settings kept";
                    }
                }else{
                    int count;
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException("Cannot open destination");
                        count=LibraryBackup.exportArchive(getFilesDir(),snapshot,request==BACKUP_FULL,out,done->{
                            if(done%10==0)runOnUiThread(()->{if(!isDestroyed())progress.setMessage(done+" files exported");});
                        });
                    }
                    message=count+" library files exported, plus settings. Keep the ZIP in a safe location.";
                }
                ok=true;
            }catch(Exception e){
                message=(e.getMessage()==null?"Unknown backup error":e.getMessage())+(restore?"\n\nExisting library files were not replaced.":"\n\nThe destination may contain an incomplete archive; discard it.");
            }
            final String result=message;final boolean success=ok;
            runOnUiThread(()->{
                backupBusy=false;if(isDestroyed())return;progress.dismiss();
                if(restore){coverCache.evictAll();immersive=getPreferences(0).getBoolean("player_immersive",true);showHome();}
                new AlertDialog.Builder(this).setTitle(success?(restore?"Restore complete":"Backup complete"):"Backup operation failed").setMessage(result).setPositiveButton("OK",null).show();
            });
        },"library-backup").start();
    }
    private void pick(){
        if(importing||backupBusy||coverBusy){toast("Another library operation is running");return;}
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        startActivityForResult(i,PICK);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==BACKUP_FULL||request==BACKUP_DATA||request==RESTORE_LIBRARY){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)handleLibraryBackup(request,data.getData());return;
        }
        if(request==PICK_COVER){coverResult(result,data);return;}
        if(request==EXPORT||request==IMPORT_SAVE){handleSaveResult(request,result,data);return;}
        if(request!=PICK||result!=RESULT_OK||data==null||importing)return;
        LinkedHashSet<Uri> uris=new LinkedHashSet<>();
        if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++){
            Uri uri=data.getClipData().getItemAt(i).getUri();if(uri!=null)uris.add(uri);
        }
        if(data.getData()!=null)uris.add(data.getData());
        if(uris.isEmpty())return;
        if(uris.size()>100){toast("Choose up to 100 files per import");return;}
        importing=true;
        ProgressDialog progress=new ProgressDialog(this);progress.setTitle("Importing games");progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);progress.setMax(uris.size());progress.setCancelable(false);progress.show();
        new Thread(()->{
            int added=0,duplicates=0,failed=0,processed=0;
            ArrayList<String> errors=new ArrayList<>();
            for(Uri uri:uris){
                String name="Game file";
                try{
                    try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                        if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
                    }
                    if(PspFormat.supported(name)){
                        if(psp.add(uri,name))added++;else duplicates++;
                    }else try(InputStream in=getContentResolver().openInputStream(uri);StagedRom imported=StagedRom.read(in,name,new File(getFilesDir(),"import-staging"))){
                        ConsoleSystem target=imported.system;String id=hashFile(imported.file);
                        File directory=romDir(target);directory.mkdirs();File destination=new File(directory,id+"."+target.extension);
                        if(destination.isFile()){duplicates++;}
                        else{
                            if(!imported.file.renameTo(destination))throw new IOException("Could not store ROM");
                            added++;
                        }
                        if(!getPreferences(0).contains("name_"+id))getPreferences(0).edit().putString("name_"+id,imported.name).apply();
                    }
                }catch(Exception e){failed++;if(errors.size()<8)errors.add(name+": "+(e.getMessage()==null?"Import failed":e.getMessage()));}
                final int done=++processed;runOnUiThread(()->{if(!isDestroyed())progress.setProgress(done);});
            }
            final int a=added,d=duplicates,f=failed;
            runOnUiThread(()->{
                if(isDestroyed())return;importing=false;progress.dismiss();
                if(a>0||d>0)openLibrary(null,false);
                String message=a+" imported · "+d+" already in library · "+f+" failed";
                for(String error:errors)message+="\n\n"+error;
                if(f>errors.size())message+="\n\n+"+(f-errors.size())+" more errors";
                new AlertDialog.Builder(this).setTitle("Import complete").setMessage(message).setPositiveButton("OK",null).show();
            });
        },"rom-import").start();
    }
    private static byte[] readBounded(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(n==0)continue;if(out.size()+n>max)throw new IOException("File too large");out.write(buf,0,n);}return out.toByteArray();
    }
    private static byte[] read(File f,int max)throws IOException{try(InputStream in=new FileInputStream(f)){return readBounded(in,max);}}
    private static String hashFile(File file)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new BufferedInputStream(new FileInputStream(file))){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)if(n>0)md.update(b,0,n);}
        StringBuilder out=new StringBuilder();for(byte b:md.digest())out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
    }
    private int openCore(File file,byte[] rom,byte[] save){return core instanceof NdsCore?((NdsCore)core).openFile(file,save):core.open(rom,save);}
    private int saveLimit(){return activeSystem==ConsoleSystem.NINTENDO_DS?8*1024*1024:256*1024;}
    private byte[] verifiedRom(File file,ConsoleSystem target)throws Exception{
        if(target==ConsoleSystem.NINTENDO_DS){
            if(RomHeader.detectFile(file)!=target||!hashFile(file).equals(id(file)))throw new IOException("Invalid DS ROM");
            return null;
        }
        byte[] bytes=read(file,LIMIT);
        if(target==DMG)RomHeader.validateLegacyDmg(bytes);else if(RomHeader.detect(bytes)!=target)throw new IOException("Wrong system");
        if(!hash(bytes).equals(id(file)))throw new IOException("ROM integrity check failed");
        return bytes;
    }
    private static String hash(byte[] bytes)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder s=new StringBuilder();for(byte b:digest)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    private static void atomicWrite(File file,byte[] bytes)throws IOException{
        AtomicFile a=new AtomicFile(file);FileOutputStream o=a.startWrite();
        try{o.write(bytes);a.finishWrite(o);}catch(IOException e){a.failWrite(o);throw e;}
    }
    private String id(File f){return f.getName().substring(0,64);}
    private String name(File f){return getPreferences(0).getString("name_"+id(f),id(f).substring(0,12));}
    private void openGame(File f){
        if(backupBusy){toast("Backup operation in progress");return;}
        rememberBrowse();
        if(loaded&&systemOf(f)==activeSystem&&id(f).equals(gameId)){paused=false;showPlayer(f);return;}
        if(loaded){
            new AlertDialog.Builder(this).setTitle("Switch game?")
                .setMessage("Save inside your current game or use a save state first. Switching ends the current session.")
                .setPositiveButton("Switch",(d,w)->startGame(f)).setNegativeButton("Cancel",null).show();return;
        }
        startGame(f);
    }
    private void startGame(File f){
        try {
            ConsoleSystem target=systemOf(f);
            byte[] bytes=verifiedRom(f,target);
            if(loaded&&!saveGame())return;
            stopLoop();core.close();loaded=false;gameId=id(f);
            activeSystem=target;core=coreManager.select(target);sound=new short[core.audioCount()];
            frame=new int[core.width()*core.height()];bitmap=Bitmap.createBitmap(core.width(),core.height(),Bitmap.Config.ARGB_8888);
            File sf=saveFile(".sav");
            byte[] saved=sf.isFile()?readAtomic(sf,saveLimit()):new byte[0];
            int result=openCore(f,bytes,saved);
            if(result!=0){core.close();throw new IOException("Unsupported or damaged ROM ("+result+")");}
            loaded=true;paused=false;clearInput();lastRam=core.save();newSession=true;
            telemetry.session(activeSystem.label);audioShortWrites=audioDroppedSamples=0;
            bitmap.eraseColor(0xffe6efba);
            getPreferences(0).edit().putString("last",gameId).putString("last_system",activeSystem.id).apply();showPlayer(f);
        }catch(Exception e){if(!loaded)returnToBrowse();toast("Cannot start game: "+e.getMessage());}
    }
    private boolean saveGame(){
        if(!loaded||gameId==null)return true;
        byte[] ram=core.save();if(ram==null){toast("Save unavailable");return false;}if(ram.length==0||Arrays.equals(lastRam,ram))return true;
        try{atomicWrite(saveFile(".sav"),ram);lastRam=ram;return true;}
        catch(IOException e){toast("Save failed: "+e.getMessage());return false;}
    }
    private static byte[] readAtomic(File f,int max)throws IOException{
        try(InputStream in=new AtomicFile(f).openRead()){return readBounded(in,max);}
    }
    private void showSaves(){
        if(!loaded){toast("Open a game first");return;}
        paused=true;saveGame();syncLoop();
        String[] options=core.supportsStates()?new String[]{"Flush cartridge save","Save state","Load state","Export .sav","Import .sav","Restore previous cartridge backup"}:new String[]{"Flush cartridge save","Export .sav","Import .sav","Restore previous cartridge backup"};
        new AlertDialog.Builder(this).setTitle("Saves • game paused").setItems(options,(d,i)->{
            if(!core.supportsStates()&&i>0)i+=2;
            switch(i){
                case 0:if(saveGame())toast("Cartridge RAM stored");break;
                case 1:chooseSlot(false);break;
                case 2:chooseSlot(true);break;
                case 3:exportSave();break;
                case 4:importSave();break;
                case 5:restoreBackup();break;
            }
        }).setNegativeButton("Cancel",null).show();
    }
    private File stateFile(int slot){return new File(scoped(states,activeSystem),gameId+"-"+slot+".state");}
    private void chooseSlot(boolean load){
        String[] options=new String[3];
        for(int i=0;i<3;i++){File f=stateFile(i);options[i]="Slot "+(i+1)+(f.exists()?" • "+java.text.DateFormat.getDateTimeInstance().format(new Date(f.lastModified())):" • Empty");}
        new AlertDialog.Builder(this).setTitle(load?"Load state":"Save state").setItems(options,(d,i)->{
            File f=stateFile(i);
            if(load){
                if(!f.exists()){toast("Slot empty");return;}
                new AlertDialog.Builder(this).setTitle("Load older progress?")
                    .setMessage("Current cartridge RAM will be backed up. Loading restores both game position and cartridge RAM.")
                    .setPositiveButton("Load",(x,y)->loadState(f)).setNegativeButton("Cancel",null).show();
            }else if(f.exists()){
                new AlertDialog.Builder(this).setTitle("Overwrite slot?").setPositiveButton("Overwrite",(x,y)->saveState(f)).setNegativeButton("Cancel",null).show();
            }else saveState(f);
        }).setNegativeButton("Cancel",null).show();
    }
    private byte[] stateDigest(byte[] data)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        md.update(gameId.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        return md.digest(data);
    }
    private void saveState(File f){
        try{
            byte[] data=core.snapshot();
            if(data==null||data.length==0||data.length>STATE_LIMIT-32)throw new IOException("State unavailable");
            byte[] packed=new byte[data.length+32];
            System.arraycopy(stateDigest(data),0,packed,0,32);
            System.arraycopy(data,0,packed,32,data.length);
            atomicWrite(f,packed);toast("State saved");
        }catch(Exception e){toast("State save failed: "+e.getMessage());}
    }
    private void backupRam()throws IOException{
        byte[] current=core.save();
        if(current!=null&&current.length>0)atomicWrite(saveFile(".previous.sav"),current);
    }
    private void loadState(File f){
        try{
            byte[] packed=readAtomic(f,STATE_LIMIT);
            if(packed.length<=32)throw new IOException("Invalid state");
            byte[] data=Arrays.copyOfRange(packed,32,packed.length);
            if(!MessageDigest.isEqual(Arrays.copyOf(packed,32),stateDigest(data)))throw new IOException("State checksum mismatch");
            backupRam();
            if(!core.restore(data,frame))throw new IOException("Incompatible state");
            clearInput();
            bitmap.setPixels(frame,0,core.width(),0,0,core.width(),core.height());screen.invalidate();
            lastRam=null;
            if(saveGame())toast("State loaded. Tap Resume.");
        }catch(Exception e){toast("State load failed: "+e.getMessage());}
    }
    private void exportSave(){
        if(!saveGame())return;
        byte[] data=core.save();
        if(data==null||data.length==0){toast("This cartridge has no RAM");return;}
        pendingGame=activeSystem.id+":"+gameId;pendingExport=data;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_TITLE,playerTitle.replaceAll("[^a-zA-Z0-9._ -]","_")+".sav");
        startActivityForResult(i,EXPORT);
    }
    private void importSave(){
        if(core.save()==null||core.save().length==0){toast("This cartridge has no RAM");return;}
        new AlertDialog.Builder(this).setTitle("Replace cartridge save?")
            .setMessage("Choose a raw .sav for this exact game. The game will restart and the current RAM will be backed up.")
            .setPositiveButton("Choose file",(d,w)->{
                pendingGame=activeSystem.id+":"+gameId;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i,IMPORT_SAVE);
            }).setNegativeButton("Cancel",null).show();
    }
    private void handleSaveResult(int request,int result,Intent data){
        byte[] export=pendingExport;String target=pendingGame;pendingExport=null;pendingGame=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(!loaded||!(activeSystem.id+":"+gameId).equals(target)){toast("Game changed. Repeat the operation.");return;}
        try{
            if(request==EXPORT){
                if(export==null)throw new IOException("Export expired");
                try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                    if(out==null)throw new IOException("Cannot open destination");out.write(export);
                }
                toast("Save exported");
            }else{
                byte[] imported;
                try(InputStream in=getContentResolver().openInputStream(data.getData())){
                    if(in==null)throw new IOException("Cannot open file");imported=readBounded(in,saveLimit());
                }
                replaceSave(imported);
            }
        }catch(Exception e){toast("Save operation failed: "+e.getMessage());}
    }
    private void replaceSave(byte[] data)throws Exception{
        byte[] old=core.save();
        if(old==null||data.length==0||(activeSystem==ConsoleSystem.GAME_BOY_ADVANCE?!(data.length==512||data.length==8192||data.length==32768||data.length==65536||data.length==131072):data.length!=old.length))throw new IOException("RAM size does not match this cartridge");
        File f=new File(romDir(activeSystem),gameId+"."+activeSystem.extension);
        byte[] rom=verifiedRom(f,activeSystem);
        backupRam();
        atomicWrite(saveFile(".sav"),data);
        stopLoop();loaded=false;
        if(openCore(f,rom,data)!=0){
            atomicWrite(saveFile(".sav"),old);
            loaded=openCore(f,rom,old)==0;
            lastRam=old;screen.invalidate();syncLoop();
            throw new IOException("Could not restart game");
        }
        loaded=true;paused=true;lastRam=core.save();clearInput();
        bitmap.eraseColor(0xffe6efba);screen.invalidate();syncLoop();
        toast("Cartridge save restored. Tap Resume.");
    }
    private void restoreBackup(){
        File f=saveFile(".previous.sav");
        if(!f.exists()){toast("No previous backup");return;}
        new AlertDialog.Builder(this).setTitle("Restore previous cartridge RAM?")
            .setMessage("This restarts the game and swaps the backup with the current RAM.")
            .setPositiveButton("Restore",(d,w)->{try{replaceSave(readAtomic(f,saveLimit()));}catch(Exception e){toast("Restore failed: "+e.getMessage());}})
            .setNegativeButton("Cancel",null).show();
    }
    private void initAudio(){
        if(muted||speed!=1||audio!=null||dsAudio!=null)return;
        if(core instanceof NdsCore){dsAudio=new PspAudioOutput(core.sampleRate(),"nds-audio");dsAudio.active(true);return;}
        try {
            int min=AudioTrack.getMinBufferSize(core.sampleRate(),AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)return;
            audio=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(core.sampleRate()).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(min,sound.length*2*6)).setTransferMode(AudioTrack.MODE_STREAM).build();
            audio.play();
        }catch(RuntimeException e){releaseAudio();}
    }
    private void releaseAudio(){if(dsAudio!=null){dsAudio.close();dsAudio=null;}if(audio!=null){try{audio.pause();audio.flush();}catch(RuntimeException ignored){}audio.release();audio=null;}}
    private void stopLoop(){Choreographer.getInstance().removeFrameCallback(tick);releaseAudio();nextFrame=0;previousTick=0;if(telemetry!=null)telemetry.pause(System.nanoTime());recordPlay();}
    private void syncLoop(){
        stopLoop();clearInput();
        if(screen!=null){screen.reset();screen.setRunning(playing&&loaded&&foreground&&!paused);}
        if(playing&&loaded&&foreground&&!paused){initAudio();lastSave=System.nanoTime();Choreographer.getInstance().postFrameCallback(tick);}
    }
    private void tick(long now){
        if(!playing||!loaded||!foreground||paused)return;
        if(previousTick!=0)playMillis+=LibraryStats.elapsedMillis(previousTick,now);
        previousTick=now;
        long period=core.framePeriod()/speed;
        if(nextFrame==0||now-nextFrame>period*5)nextFrame=now;
        int n=0;
        NdsCore ds=core instanceof NdsCore?(NdsCore)core:null;
        int limit=ds==null?speed+2:speed+1;
        while(now>=nextFrame&&n<limit){
            n++;
            int keys=inputLatch.nextFrame();
            long callStart=System.nanoTime();telemetry.sampleInput(callStart);
            if(!(ds==null?core.frame(keys,frame,sound):ds.step(keys,sound))){
                stopLoop();core.close();loaded=false;toast("Emulation stopped: core error");screen.invalidate();return;
            }
            telemetry.step(core.framePeriod(),System.nanoTime()-callStart);
            if(dsAudio!=null)dsAudio.offer(sound,core.audioProduced());
            if(audio!=null){try{int count=core.audioProduced();int written=audio.write(sound,0,count,AudioTrack.WRITE_NON_BLOCKING);if(written<0)releaseAudio();else if(written<count){audioShortWrites++;audioDroppedSamples+=count-written;}}catch(RuntimeException e){releaseAudio();}}
            nextFrame+=period;
        }
        if(n>0){
            if(ds==null)bitmap.setPixels(frame,0,core.width(),0,0,core.width(),core.height());
            else if(!ds.present(bitmap,frame)){stopLoop();core.close();loaded=false;toast("DS video transfer failed");screen.invalidate();return;}
            telemetry.output();screen.postInvalidateOnAnimation();
        }
        if(telemetry.due(System.nanoTime())){
        String audioStats=muted||speed!=1?"Audio muted / speed != 1x":dsAudio!=null?dsAudio.stats():audio==null?"Audio unavailable":"Audio partial writes "+audioShortWrites+" / dropped PCM shorts "+audioDroppedSamples+(android.os.Build.VERSION.SDK_INT>=24?" / device underruns "+audio.getUnderrunCount():"");
        if(telemetry.update(System.nanoTime(),activeSystem.label+" · target "+speed+"x",audioStats)&&showPerformance)PerformanceTelemetry.display(performanceOverlay,true,telemetry.overlay());
        }
        if(now-lastSave>5_000_000_000L){saveGame();recordPlay();lastSave=now;}
        Choreographer.getInstance().postFrameCallback(tick);
    }
    @Override protected void onResume(){super.onResume();foreground=true;syncLoop();}
    @Override protected void onPause(){foreground=false;clearInput();stopLoop();saveGame();super.onPause();}
    @Override protected void onDestroy(){if(controllers!=null)controllers.close();stopLoop();core.close();super.onDestroy();}
    @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);if(!has){clearInput();if(screen!=null)screen.reset();}else if(playing)applyPlayerInsets();}
    private void clearInput(){touchKeys=gamepadKeys=0;if(controllers!=null)controllers.clear();inputLatch.reset();core.resetTouch();}
    private void updateInput(){if(playing&&loaded&&foreground&&!paused&&hasWindowFocus()){inputLatch.update(touchKeys|gamepadKeys);telemetry.input();}else inputLatch.reset();}
    private int map(int k){switch(k){
        case KeyEvent.KEYCODE_BUTTON_A:case KeyEvent.KEYCODE_Z:return 1;
        case KeyEvent.KEYCODE_BUTTON_B:case KeyEvent.KEYCODE_X:return 2;
        case KeyEvent.KEYCODE_BUTTON_SELECT:case KeyEvent.KEYCODE_SHIFT_RIGHT:return 4;
        case KeyEvent.KEYCODE_BUTTON_START:case KeyEvent.KEYCODE_ENTER:return 8;
        case KeyEvent.KEYCODE_DPAD_RIGHT:return 16;
        case KeyEvent.KEYCODE_DPAD_LEFT:return 32;
        case KeyEvent.KEYCODE_DPAD_UP:return 64;
        case KeyEvent.KEYCODE_DPAD_DOWN:return 128;
        case KeyEvent.KEYCODE_BUTTON_L1:case KeyEvent.KEYCODE_Q:return 256;
        case KeyEvent.KEYCODE_BUTTON_R1:case KeyEvent.KEYCODE_W:return 512;
        case KeyEvent.KEYCODE_BUTTON_X:case KeyEvent.KEYCODE_A:return 1024;
        case KeyEvent.KEYCODE_BUTTON_Y:case KeyEvent.KEYCODE_S:return 2048;
        default:return 0;}}
    private boolean acceptsGameInput(){return playing&&loaded&&foreground&&!paused&&hasWindowFocus();}
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(controllers!=null&&acceptsGameInput()&&controllers.keyEvent(e,activeSystem,profile,map(e.getKeyCode())))return true;
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(controllers!=null&&acceptsGameInput()&&controllers.motion(e,activeSystem,profile))return true;
        return super.dispatchGenericMotionEvent(e);
    }
}
