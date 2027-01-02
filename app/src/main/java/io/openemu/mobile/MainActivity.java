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
    private static final int BG=DesignTokens.BACKGROUND,PANEL=DesignTokens.SURFACE,FG=DesignTokens.TEXT,SUB=DesignTokens.SECONDARY,ACCENT=DesignTokens.ACCENT;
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
    private Bitmap bitmap=Bitmap.createBitmap(core.width(),core.height(),Bitmap.Config.ARGB_8888);
    private int touchKeys, gamepadKeys, speed=1;
    private final InputLatch inputLatch=new InputLatch();
    private ControllerHub controllers;
    private String pendingGame;
    private byte[] pendingExport;
    private long lastSave;
    private final Object coreGate=new Object();
    private RetroWorker retroWorker;
    private String lastOverlay;
    private final DisplayCadence cadence=new DisplayCadence(this);
    private boolean loaded,paused,foreground,muted,importing;
    private boolean backupBusy,coverBusy;
    private String gameId;
    private byte[] lastRam=new byte[0];
    private PspAudioOutput gameAudio;
    private PerformanceTelemetry telemetry;
    private TextView performanceOverlay;
    private boolean showPerformance;
    private String playerTitle;
    private GameSurface screen;
    private FrameLayout playerRoot;
    private Button playerMenu;
    private AlertDialog activePlayerMenu;
    private LinearLayout editorBar;
    private boolean resumeAfterEdit;
    private PlayerProfile profile=PlayerProfile.defaults();
    private boolean immersive=true;
    private File library, saves, states;
    private ConsoleSystem selected=DMG;
    private boolean playing,home=true,favoritesOnly;
    private boolean returnHome=true,settingsPage,refreshHomeAfterPsp;
    private String motionRoute;
    private View motionView;
    private ConsoleSystem libraryFilter;
    private boolean pspOnly;
    private PspLinks psp;
    private ScrollView libraryScroll;
    private int libraryScrollY,libraryLimit=LibraryPresentation.PAGE_SIZE;
    private boolean libraryGrid=true;
    private Button libraryModeButton,librarySortButton;
    private LinearLayout libraryFilters;
    private LinearLayout gameList;
    private String query="";
    private TextView countLabel;
    private Object detailsGame,pendingCover;
    private String refreshPspDetails;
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
        libraryGrid=getPreferences(0).getBoolean("library_grid",true);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        library=new File(getFilesDir(),"roms"); library.mkdirs();
        psp=new PspLinks(this);
        if(b!=null){String pending=b.getString("cover_target");if(pending!=null){if(pending.startsWith("psp_"))pendingCover=psp.find(pending.substring(4));else for(ConsoleSystem system:ConsoleSystem.values()){if(!system.enabled)continue;for(File game:games(system))if(gameKey(game).equals(pending))pendingCover=game;}}}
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
        LinearLayout l=vertical();l.setBackgroundColor(BG);l.setPadding(dp(DesignTokens.PAGE),dp(DesignTokens.SPACE),dp(DesignTokens.PAGE),dp(DesignTokens.GROUP));return l;
    }
    private LinearLayout card(){
        LinearLayout l=vertical();l.setBackground(ProductUi.shape(this,PANEL,DesignTokens.CARD_RADIUS,true));l.setPadding(dp(DesignTokens.GROUP),dp(DesignTokens.SPACE),dp(DesignTokens.GROUP),dp(DesignTokens.SPACE));return l;
    }
    private void add(LinearLayout parent,View child,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(margin);parent.addView(child,lp);
    }
    private TextView heading(String label,int size){return ProductUi.text(this,label,size,FG,true);}
    private TextView secondary(String label){return ProductUi.text(this,label,DesignTokens.CAPTION,SUB,false);}
    private TextView section(String label){TextView t=heading(label,DesignTokens.HEADING);t.setPadding(0,dp(DesignTokens.GROUP),0,dp(DesignTokens.GAP));return t;}
    private void scrollPage(LinearLayout body){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);sv.setBackgroundColor(BG);sv.addView(body);setContentView(sv);
        navigateMotion(detailsGame==null?"details":"details:"+browseKey(detailsGame),sv);
    }
    private void navigateMotion(String route,View content){
        MotionUi.finish(motionView);motionView=content;
        boolean changed=MotionPolicy.routeChanged(motionRoute,route);motionRoute=route;
        if(changed)MotionUi.page(this,content);
    }
    private void finishMotion(){MotionUi.finish(motionView);motionView=null;MotionUi.finish(gameList);}

    private void browsePage(LinearLayout body,int activeTab){
        LinearLayout shell=vertical();shell.setBackgroundColor(BG);
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);sv.setBackgroundColor(BG);sv.addView(body);
        shell.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
        View line=new View(this);line.setBackgroundColor(DesignTokens.BORDER);shell.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        LinearLayout nav=row();nav.setBackgroundColor(PANEL);nav.setPadding(dp(8),dp(4),dp(8),dp(4));
        String[] names={"Home","Library","Favorites","Settings","Store"};
        for(int i:new int[]{0,1,2,4,3}){
            final int tab=i;
            LinearLayout item=ProductUi.navItem(this,i,names[i],i==activeTab,v->{if(tab==0)showHome();else if(tab==3)showSettings();else if(tab==4)showStore();else openLibrary(null,tab==2);});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(2);lp.rightMargin=dp(2);item.setMinimumHeight(dp(56));nav.addView(item,lp);
        }
        shell.addView(nav,new LinearLayout.LayoutParams(-1,-2));setContentView(shell);
        navigateMotion(names[activeTab],sv);
        libraryScroll=activeTab==1||activeTab==2?sv:null;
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
        libraryFilter=system;pspOnly=false;favoritesOnly=onlyFavorites;query="";libraryScrollY=0;libraryLimit=LibraryPresentation.PAGE_SIZE;
        sortMode=getPreferences(0).getInt("library_sort",1);
        showLibrary();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(pendingCover!=null)out.putString("cover_target",browseKey(pendingCover));
        super.onSaveInstanceState(out);
    }
    private void leavePlayer(){
        playing=false;paused=true;if(activePlayerMenu!=null){AlertDialog old=activePlayerMenu;activePlayerMenu=null;old.dismiss();}clearInput();stopLoop();releaseAudio();cadence.restore();saveGame();
        if(getRequestedOrientation()!=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyPlayerInsets();
    }
    private void showHome(){
        leavePlayer();detailsGame=null;home=true;settingsPage=false;selected=DMG;returnHome=true;libraryScroll=null;gameList=null;
        LinearLayout root=page();
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(heading("Open Emu",DesignTokens.TITLE),new LinearLayout.LayoutParams(0,-2,1));
        Button quick=button("+ Import",v->pick());ProductUi.primary(quick);
        top.addView(quick,new LinearLayout.LayoutParams(dp(96),dp(48)));add(root,top,4);
        add(root,secondary("Your games. Your way."),16);
        final boolean ps2Included=BuildConfig.DEBUG&&BuildConfig.EXPERIMENTAL_PS2;
        final int ps2Count=ps2Included?Ps2DiscStore.countExisting(new File(getFilesDir(),"ps2-diagnostic/games")):0;
        ArrayList<Object> all=new ArrayList<>();int[] counts=new int[ConsoleSystem.values().length];
        long duration=0;
        for(ConsoleSystem system:ConsoleSystem.values())if(system.enabled){
            File[] files=games(system);counts[system.ordinal()]=files.length;
            for(File f:files){all.add(f);duration+=played(f);}
        }
        ArrayList<PspLinks.Game> portable=psp.games();all.addAll(portable);
        ArrayList<Object> recent=new ArrayList<>();
        for(Object entry:all)if(browseRecent(entry)>0)recent.add(entry);
        Collections.sort(recent,(x,y)->Long.compare(browseRecent(y),browseRecent(x)));
        if(recent.isEmpty()){
            // Retain a paused retro session even if no completed stats window exists.
            File previous=recentGame();if(previous!=null&&loaded&&id(previous).equals(gameId)&&systemOf(previous)==activeSystem)recent.add(previous);
        }
        if(!recent.isEmpty()){
            add(root,section("Jump back in"),0);
            Object latest=recent.get(0);LinearLayout hero=card();
            LinearLayout featured=row();featured.setGravity(Gravity.CENTER_VERTICAL);
            View cover=entryCover(latest);
            featured.addView(cover,new LinearLayout.LayoutParams(dp(90),dp(112)));
            LinearLayout words=vertical();words.setPadding(dp(14),0,0,0);
            String console=latest instanceof File?systemOf((File)latest).label:"PlayStation Portable";
            TextView mark=secondary(console);mark.setTextColor(ACCENT);add(words,mark,5);
            TextView name=heading(browseTitle(latest),23);name.setMaxLines(3);name.setEllipsize(android.text.TextUtils.TruncateAt.END);add(words,name,6);
            boolean live=latest instanceof File&&loaded&&id((File)latest).equals(gameId)&&systemOf((File)latest)==activeSystem;
            add(words,secondary(live?"Paused session":latest instanceof File?LibraryStats.duration(played((File)latest))+" played":"Last opened · PSP"),0);
            featured.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(hero,featured,12);
            Button play=button(live?"Resume game":"Play again",v->openEntry(latest));ProductUi.primary(play);add(hero,play,0);add(root,hero,12);
        }else{
            LinearLayout empty=card();add(empty,heading(all.isEmpty()?"Start your collection":"Ready to play",22),8);
            add(empty,secondary(all.isEmpty()?(ps2Included?"Import your own game files. Eight systems, including experimental PS2.":"Import your own game files. Seven consoles, one library."):"Choose a game from your library and start playing."),12);
            Button action=button(all.isEmpty()?"Choose game files":"Open library",v->{if(all.isEmpty())pick();else openLibrary(null,false);});ProductUi.primary(action);add(empty,action,0);add(root,empty,12);
        }
        LinearLayout summary=row();summary.setGravity(Gravity.CENTER_VERTICAL);
        summary.addView(secondary(all.size()+" games  ·  "+LibraryStats.duration(duration)+" retro play time"),new LinearLayout.LayoutParams(0,-2,1));
        Button allGames=button("View all ›",v->openLibrary(null,false));summary.addView(allGames,new LinearLayout.LayoutParams(-2,dp(48)));add(root,summary,4);
        if(recent.size()>1){
            add(root,section("Recently played"),0);
            for(int i=1;i<Math.min(4,recent.size());i++){
                Object entry=recent.get(i);LinearLayout tile=card(),r=row();r.setGravity(Gravity.CENTER_VERTICAL);
                r.addView(entryCover(entry),new LinearLayout.LayoutParams(dp(44),dp(54)));
                LinearLayout words=vertical();words.setPadding(dp(12),0,dp(6),0);
                TextView name=heading(browseTitle(entry),16);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);add(words,name,3);
                add(words,secondary(entry instanceof File?systemOf((File)entry).shortLabel+" · "+LibraryStats.duration(played((File)entry)):"PSP · Last opened"),0);
                r.addView(words,new LinearLayout.LayoutParams(0,-2,1));r.addView(secondary("›"));tile.addView(r);
                tile.setBackground(ProductUi.ripple(this,PANEL,DesignTokens.CARD_RADIUS,true));tile.setFocusable(true);
                tile.setOnClickListener(v->openEntry(entry));tile.setOnLongClickListener(v->{showDetails(entry);return true;});
                add(root,tile,8);
            }
        }
        add(root,section("Systems"),0);
        ConsoleSystem[] systems=ConsoleSystem.values();
        int systemCount=systems.length+1+(ps2Included?1:0);
        for(int i=0;i<systemCount;i+=2){
            LinearLayout pair=row();
            for(int k=i;k<Math.min(i+2,systemCount);k++){
                final boolean isPsp=k==systems.length, isPs2=k==systems.length+1;
                final ConsoleSystem system=(isPsp||isPs2)?null:systems[k];
                int n=isPs2?ps2Count:isPsp?portable.size():counts[k];
                int color=isPs2?0xffc7b5ee:isPsp?ACCENT:system.accent;
                String shortName=isPs2?"PS2":isPsp?"PSP":system.shortLabel;
                String fullName=isPs2?"PlayStation 2":isPsp?"PlayStation Portable":system.label;
                LinearLayout tile=card();tile.setBackground(ProductUi.ripple(this,PANEL,DesignTokens.CARD_RADIUS,true));tile.setFocusable(true);
                TextView mark=heading(shortName,22);mark.setTextColor(color);add(tile,mark,8);
                TextView name=heading(fullName,14);name.setMinLines(2);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);add(tile,name,4);
                add(tile,secondary(n+(n==1?" game":" games")),0);
                tile.setContentDescription(fullName+", "+n+" games"+(isPs2?", experimental":""));
                tile.setOnClickListener(v->{if(isPs2)openPs2Library();else if(isPsp)openPspLibrary();else showSystem(system);});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(k==i)lp.rightMargin=dp(8);pair.addView(tile,lp);
            }
            if(i+1==systemCount)pair.addView(new View(this),new LinearLayout.LayoutParams(0,-1,1));
            add(root,pair,8);
        }
        browsePage(root,0);
    }
    private TextView consoleCover(String label,int color){
        TextView t=heading(label,16);t.setGravity(Gravity.CENTER);t.setTextColor(color);t.setBackground(ProductUi.shape(this,DesignTokens.ELEVATED,10,false));return t;
    }
    private void openEntry(Object entry){if(entry instanceof File)openGame((File)entry);else launchPsp((PspLinks.Game)entry);}
    private boolean refreshHomeAfterPs2;
    private void openPs2Library(){
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2)return;
        if(android.os.Build.VERSION.SDK_INT<28){
            new AlertDialog.Builder(this).setTitle("PlayStation 2").setMessage("Android 9 or later required.").setPositiveButton("OK",null).show();return;
        }
        refreshHomeAfterPs2=true;
        startActivity(new Intent(this,Ps2ProbeActivity.class));
    }
    private void openPspLibrary(){libraryFilter=null;pspOnly=true;favoritesOnly=false;query="";libraryScrollY=0;libraryLimit=LibraryPresentation.PAGE_SIZE;sortMode=getPreferences(0).getInt("library_sort",1);showLibrary();}
    private void showStore(){
        leavePlayer();detailsGame=null;home=false;settingsPage=false;libraryScroll=null;gameList=null;
        LinearLayout root=page();add(root,heading("Store",DesignTokens.TITLE),4);
        add(root,secondary("Discover games and manage verified downloads."),12);
        LinearLayout browse=card();
        add(browse,heading("Game catalog",20),4);
        add(browse,secondary("Browse ROMsGames and CoolROM by console. Live availability is checked when refreshing."),12);
        Button browseButton=button("Search all catalogs",v->startActivityForResult(new Intent(this,StoreSearchActivity.class),7412));ProductUi.primary(browseButton);add(browse,browseButton,8);
        add(browse,button("Browse games by console",v->openRomStore("browse")),0);add(root,browse,12);
        add(root,section("Browse by system"),0);
        StorePlatform[] platforms=StorePlatform.values();
        for(int i=0;i<platforms.length;i+=2){
            LinearLayout pair=row();
            for(int j=i;j<Math.min(i+2,platforms.length);j++){
                final StorePlatform system=platforms[j];LinearLayout tile=card();
                add(tile,heading(system.name(),20),4);add(tile,secondary(system.label),4);
                add(tile,secondary(system==StorePlatform.PSP||system==StorePlatform.PS2?"CoolROM / ROMsGames":"ROMsGames"),0);
                tile.setFocusable(true);tile.setContentDescription("Browse "+system.label+" catalog");
                tile.setOnClickListener(v->openRomStore("browse",system.id));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(j==i)lp.rightMargin=dp(8);pair.addView(tile,lp);
            }
            add(root,pair,8);
        }
        add(root,section("Providers"),0);
        LinearLayout providers=card();
        add(providers,heading("CoolROM",18),4);
        add(providers,secondary("Homepage snapshot 2027-01-01: PSP and PS2 ROM categories listed. All eight systems remain available in the Store. Refresh to check current coverage."),8);
        add(providers,button("Open CoolROM",v->openRomStore("browse")),0);add(root,providers,8);
        LinearLayout rg=card();add(rg,heading("ROMsGames",18),4);
        add(rg,secondary("Eight console categories observed in homepage snapshot. GBA card layout verified from saved HTML. Live access pending."),0);add(root,rg,8);
        add(root,section("Downloads"),0);
        LinearLayout downloads=card();
        int count=UniversalRomDownload.count(getFilesDir());
        add(downloads,heading(count+" verified "+(count==1?"image":"images"),18),4);
        add(downloads,secondary("Download authorized direct files or publisher feeds for all eight consoles. Import into the selected library."),8);
        add(downloads,button("Download Manager",v->startActivityForResult(new Intent(this,StoreDownloadActivity.class),7412)),8);
        add(downloads,button("Verified files by console",v->openRomStore("downloads")),0);add(root,downloads,8);
        browsePage(root,4);
    }
    private void openRomStore(String mode){openRomStore(mode,StorePlatform.PS2.id);}
    private void openRomStore(String mode,String platform){
        Intent i=new Intent(this,RomCatalogActivity.class);i.putExtra("mode",mode);i.putExtra("platform",platform);
        startActivityForResult(i,7412);
    }
    private void showSettings(){
        leavePlayer();detailsGame=null;home=false;settingsPage=true;gameList=null;libraryScroll=null;
        LinearLayout root=page();add(root,heading("Settings",DesignTokens.TITLE),4);
        add(root,secondary("Manage your controls, data and app."),16);
        add(root,section("Appearance"),0);
        LinearLayout appearance=card();
        android.widget.Switch reduced=new android.widget.Switch(this);reduced.setText("Reduce motion");reduced.setTextColor(FG);reduced.setMinHeight(dp(48));reduced.setChecked(getPreferences(0).getBoolean(MotionUi.PREFERENCE,false));
        reduced.setOnCheckedChangeListener((v,checked)->{getPreferences(0).edit().putBoolean(MotionUi.PREFERENCE,checked).apply();if(checked)finishMotion();});
        add(appearance,reduced,4);add(appearance,secondary("Disable Open Emu transitions. Android animation settings are always respected."),0);add(root,appearance,8);
        add(root,section("Gameplay"),0);
        LinearLayout gameplay=card();add(gameplay,SettingsUi.row(this,"Controller settings","Physical controller mapping for retro systems",v->chooseControllerConsole()),0);add(root,gameplay,8);
        add(root,section("Storage"),0);
        LinearLayout data=card();add(data,SettingsUi.row(this,"Backup & restore","Export or restore supported library data",v->showBackupMenu()),6);add(data,SettingsUi.row(this,"ROM providers","Browse imported catalog metadata and acquire authorized images",v->showStore()),0);add(root,data,8);
        add(root,section("Diagnostics"),0);
        LinearLayout diagnostic=card();add(diagnostic,SettingsUi.row(this,"PSP diagnostics","View native startup and session information",v->showPspDiagnostics()),6);
        if(BuildConfig.EMBEDDED_PSP)add(diagnostic,SettingsUi.row(this,"Vulkan diagnostic","Test the device graphics driver",v->startActivity(new Intent(this,PspVulkanProbeActivity.class))),0);
        if(BuildConfig.DEBUG&&BuildConfig.EXPERIMENTAL_PS2)add(diagnostic,SettingsUi.row(this,"PS2 diagnostics","Experimental player, BIOS and native initialization",v->openPs2Library()),0);
        add(root,diagnostic,8);
        add(root,section("About"),0);
        LinearLayout about=card();add(about,heading("Open Emu "+BuildConfig.VERSION_NAME,17),6);
        add(about,secondary("Local-first emulation. No ROMs are included. PSP Vulkan gameplay remains experimental."),0);add(root,about,8);
        browsePage(root,3);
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
    private File coverFile(Object entry){
        if(entry instanceof File){File f=(File)entry;return new File(scoped(new File(getFilesDir(),"covers"),systemOf(f)),id(f)+".jpg");}
        PspLinks.Game game=(PspLinks.Game)entry;
        if(!game.id.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid PSP identity");
        File dir=new File(getFilesDir(),"psp-covers");dir.mkdirs();return new File(dir,game.id+".jpg");
    }
    private boolean entryExists(Object entry){return entry instanceof File?((File)entry).isFile():entry instanceof PspLinks.Game&&psp.contains((PspLinks.Game)entry);}
    private boolean isDetail(Object entry){return detailsGame!=null&&entry!=null&&browseKey(detailsGame).equals(browseKey(entry));}
    private View coverView(Object entry){
        String key=browseKey(entry);File file=coverFile(entry);
        Bitmap cover=coverCache.get(key);
        if(cover==null&&file.isFile()){
            cover=BitmapFactory.decodeFile(file.getAbsolutePath());
            if(cover!=null)coverCache.put(key,cover);
        }
        if(cover!=null){
            ImageView image=new ImageView(this);image.setImageBitmap(cover);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(shape(BG,10));image.setClipToOutline(true);image.setContentDescription("Cover for "+browseTitle(entry));return image;
        }
        return entry instanceof File?consoleCover(systemOf((File)entry).shortLabel,systemOf((File)entry).accent):consoleCover("PSP",ACCENT);
    }
    private void chooseCover(Object entry){
        pendingCover=entry;Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent,PICK_COVER);
    }
    private void coverResult(int result,Intent data){
        Object entry=pendingCover;pendingCover=null;
        if(entry==null||result!=RESULT_OK||data==null||data.getData()==null)return;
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
                    if(!entryExists(entry))throw new IOException("Game no longer in library");
                    atomicWrite(coverFile(entry),out.toByteArray());
                }finally{if(small!=null&&small!=decoded)small.recycle();decoded.recycle();}
                runOnUiThread(()->{coverBusy=false;if(isDestroyed())return;coverCache.remove(browseKey(entry));
                    if(!playing&&isDetail(entry))showDetails(entry);else if(!playing&&home)showHome();else if(!playing&&detailsGame==null)renderGames();
                    toast("Cover updated");
                });
            }catch(Exception e){runOnUiThread(()->{coverBusy=false;if(!isDestroyed())toast("Cover import failed: "+e.getMessage());});}
        },"cover-import").start();
    }
    private void showDetails(Object requested){
        rememberBrowse();
        final Object entry=requested instanceof PspLinks.Game?psp.find(((PspLinks.Game)requested).id):requested;
        if(!entryExists(entry)){returnToBrowse();return;}
        leavePlayer();home=false;settingsPage=false;detailsGame=entry;
        final boolean portable=entry instanceof PspLinks.Game;
        final File local=portable?null:(File)entry;
        final PspLinks.Game game=portable?(PspLinks.Game)entry:null;
        final ConsoleSystem system=portable?null:systemOf(local);
        if(!portable)selected=system;
        final boolean grant=!portable||psp.hasGrant(game.uri);
        final boolean live=!portable&&loaded&&activeSystem==system&&id(local).equals(gameId);
        LinearLayout root=page();
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        Button back=button("‹ Back",v->returnToBrowse());top.addView(back,new LinearLayout.LayoutParams(dp(88),dp(48)));
        TextView topTitle=secondary("Game details");topTitle.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);top.addView(topTitle,new LinearLayout.LayoutParams(0,-2,1));add(root,top,12);
        // Hero keeps the primary action visible on compact devices.
        LinearLayout hero=card(),r=row();r.setGravity(Gravity.CENTER_VERTICAL);
        View cover=new LibraryCoverFrame(this,entryCover(entry));r.addView(cover,new LinearLayout.LayoutParams(dp(104),-2));
        LinearLayout words=vertical();words.setPadding(dp(14),0,0,0);
        TextView mark=secondary(portable?"PlayStation Portable":system.label);mark.setTextColor(portable?ACCENT:system.accent);add(words,mark,6);
        add(words,heading(browseTitle(entry),24),8);
        add(words,secondary(portable?(grant?"Linked game file":"File permission expired"):LibraryStats.fileSize(local.length())+" · Local ROM"),0);
        r.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(hero,r,16);
        LinearLayout actions=row();
        Button play=button(GameDetailsPolicy.playLabel(portable,live,BuildConfig.EMBEDDED_PSP,grant),v->openEntry(entry));ProductUi.primary(play);
        play.setEnabled(GameDetailsPolicy.canPlay(portable,BuildConfig.EMBEDDED_PSP,grant));if(!play.isEnabled())play.setAlpha(.55f);
        actions.addView(play,new LinearLayout.LayoutParams(0,-2,1));
        Button star=button(entryFavorite(entry)?"★":"☆",v->{
            if(portable)psp.favorite(game);else getPreferences(0).edit().putBoolean("favorite_"+gameKey(local),!favorite(local)).apply();
            showDetails(entry);
        });star.setTextSize(21);star.setTextColor(ACCENT);star.setContentDescription(entryFavorite(entry)?"Remove favorite":"Add favorite");
        LinearLayout.LayoutParams starLp=new LinearLayout.LayoutParams(dp(48),dp(48));starLp.leftMargin=dp(8);actions.addView(star,starLp);add(hero,actions,0);
        if(portable&&!grant)add(hero,secondary("Import the original file again to renew access. Your saved data is retained."),0);
        add(root,hero,8);
        add(root,section("Activity"),0);
        LinearLayout activity=card();
        long recent=browseRecent(entry);
        if(GameDetailsPolicy.hasTrackedActivity(portable)){
            LinearLayout stats=row();
            stats.addView(detailMetric("Play time",LibraryStats.duration(played(local))),new LinearLayout.LayoutParams(0,-2,1));
            stats.addView(detailMetric("Sessions",String.valueOf(sessions(local))),new LinearLayout.LayoutParams(0,-2,1));
            add(activity,stats,12);
        }
        add(activity,secondary(recent>0?(portable?"Last opened: ":"Last played: ")+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT).format(new Date(recent)):"Not opened yet"),0);
        if(portable)add(activity,secondary("Play time and session counts are not tracked for PSP yet."),0);
        add(root,activity,8);
        add(root,section("Saved progress"),0);
        LinearLayout progress=card();
        if(portable){
            detailLine(progress,"In-game saves","Managed by PPSSPP");
            detailLine(progress,"Save states","Not available yet");
            add(progress,secondary("Use the game's own save menu. PSP saved data is retained when removing a library link."),0);
        }else{
            File ram=new File(scoped(saves,system),id(local)+".sav");
            detailLine(progress,"Cartridge save",ram.isFile()?"Stored":"Not created yet");
            if(GameDetailsPolicy.hasStates(false,system)){
                int slots=0;for(int i=0;i<3;i++)if(new File(scoped(states,system),id(local)+"-"+i+".state").isFile())slots++;
                detailLine(progress,"Save states",slots+" / 3 slots");
                add(progress,secondary("Manage states from the in-game Saves menu."),0);
            }else detailLine(progress,"Save states","Not available yet");
        }
        add(root,progress,8);
        add(root,section("Gameplay"),0);
        LinearLayout gameplay=card();
        if(portable){
            int mode=getPreferences(0).getInt("psp_mode_"+game.id,2),scale=getPreferences(0).getInt("psp_scale_"+game.id,1);
            detailLine(gameplay,"Requested renderer",GameDetailsPolicy.requestedRenderer(mode,scale));
            add(gameplay,secondary("Actual renderer can fall back for compatibility."),6);
            add(gameplay,button("Performance settings",v->showPspPerformance(game)),6);
            add(gameplay,button("PSP diagnostics",v->showPspDiagnostics()),6);
            if(BuildConfig.EMBEDDED_PSP)add(gameplay,button("Vulkan diagnostic",v->startActivity(new Intent(this,PspVulkanProbeActivity.class))),0);
        }else{
            add(gameplay,button("Controller settings",v->showControllerSettings(system)),6);
            add(gameplay,secondary("Display and touchscreen layouts can be edited in the player."),0);
        }
        add(root,gameplay,8);
        add(root,section("Appearance"),0);
        LinearLayout appearance=card();
        if(!portable)add(appearance,button("Rename game",v->renameGame(local)),6);
        add(appearance,button(coverFile(entry).isFile()?"Change cover image":"Choose cover image",v->chooseCover(entry)),0);
        if(coverFile(entry).isFile())add(appearance,button("Remove cover",v->{new AtomicFile(coverFile(entry)).delete();coverCache.remove(browseKey(entry));showDetails(entry);}),0);
        add(root,appearance,8);
        add(root,section("Library"),0);
        LinearLayout manage=card();Button remove=button(portable?"Remove library link":"Remove from library",v->{if(portable)removePspGame(game);else removeGame(local);});ProductUi.danger(remove);add(manage,remove,6);
        add(manage,secondary(portable?"The original game file and PSP saves stay unchanged.":"Removing a local ROM keeps its saves and play history."),0);add(root,manage,8);
        scrollPage(root);
    }
    private LinearLayout detailMetric(String label,String value){
        LinearLayout group=vertical();add(group,secondary(label),4);add(group,heading(value,20),0);return group;
    }
    private void detailLine(LinearLayout parent,String label,String value){
        LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);
        TextView left=secondary(label),right=heading(value,14);right.setGravity(Gravity.END);
        line.addView(left,new LinearLayout.LayoutParams(0,-2,1));line.addView(right,new LinearLayout.LayoutParams(0,-2,1));add(parent,line,10);
    }
    private void removePspGame(PspLinks.Game game){
        if(coverBusy||backupBusy||importing){toast("Another library operation is running");return;}
        new AlertDialog.Builder(this).setTitle("Remove PSP game?").setMessage(OwnedPspProvider.resolve(this,game.uri)!=null?"Delete the local Store image? PSP saves and covers remain unchanged.":"Only the Open Emu library entry will be removed. Your original game file, cover and PSP saves stay unchanged.")
            .setPositiveButton("Remove",(d,w)->{try{psp.remove(game);returnToBrowse();}catch(IOException e){toast(e.getMessage());}}).setNegativeButton("Cancel",null).show();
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
        leavePlayer();detailsGame=null;home=false;settingsPage=false;returnHome=false;
        LinearLayout root=page();
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(heading(favoritesOnly?"Favorites":"Library",DesignTokens.TITLE),new LinearLayout.LayoutParams(0,-2,1));
        Button addGame=button("+ Import",v->pick());ProductUi.primary(addGame);
        top.addView(addGame,new LinearLayout.LayoutParams(dp(96),dp(48)));add(root,top,4);
        add(root,secondary(favoritesOnly?"Keep your favorite games close.":"All your games, across seven systems."),12);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(FG);search.setHintTextColor(SUB);search.setTextSize(15);
        search.setHint("Search games");search.setContentDescription("Search titles or consoles");
        search.setPadding(dp(14),dp(10),dp(14),dp(10));search.setBackground(ProductUi.shape(this,PANEL,DesignTokens.CONTROL_RADIUS,true));search.setMinHeight(dp(48));search.setText(query);
        add(root,search,8);
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
        libraryFilters=row();strip.addView(libraryFilters,new HorizontalScrollView.LayoutParams(-2,-2));
        add(root,strip,12);updateLibraryFilters();
        final View active=libraryFilters.getChildAt(pspOnly?ConsoleSystem.values().length+1:libraryFilter==null?0:libraryFilter.ordinal()+1);
        if(active!=null)strip.post(()->strip.smoothScrollTo(Math.max(0,active.getLeft()-dp(8)),0));
        LinearLayout tools=row();tools.setGravity(Gravity.CENTER_VERTICAL);
        countLabel=secondary("");tools.addView(countLabel,new LinearLayout.LayoutParams(0,-2,1));
        librarySortButton=button(sortLabel(),v->new AlertDialog.Builder(this).setTitle("Sort games")
            .setSingleChoiceItems(new String[]{"Name A–Z","Recently played","Most played (retro time)"},Math.max(0,Math.min(2,sortMode)),(dialog,i)->{
                dialog.dismiss();sortMode=i;getPreferences(0).edit().putInt("library_sort",i).apply();librarySortButton.setText(sortLabel());resetLibraryResults();
            }).setNegativeButton("Cancel",null).show());
        librarySortButton.setContentDescription("Sort games");tools.addView(librarySortButton,new LinearLayout.LayoutParams(-2,dp(48)));
        libraryModeButton=button(libraryGrid?"List":"Grid",v->{
            libraryGrid=!libraryGrid;getPreferences(0).edit().putBoolean("library_grid",libraryGrid).apply();updateModeButton();resetLibraryResults();MotionUi.results(this,gameList);
        });
        updateModeButton();LinearLayout.LayoutParams modeLp=new LinearLayout.LayoutParams(dp(64),dp(48));modeLp.leftMargin=dp(8);tools.addView(libraryModeButton,modeLp);add(root,tools,8);
        gameList=vertical();root.addView(gameList);
        final LinearLayout currentList=gameList;
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(gameList==currentList&&!home&&!playing&&!settingsPage&&detailsGame==null){query=s.toString();resetLibraryResults();}}
            public void afterTextChanged(Editable e){}
        });
        root.setFocusableInTouchMode(true);root.requestFocus();
        renderGames();browsePage(root,favoritesOnly?2:1);
        // Recompute columns when real measured content width changes (split-screen,
        // tablet, or window resizing). No orientation restart needed.
        currentList.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,orr,ob)->{
            if(gameList!=currentList||!libraryGrid||r-l<=0||r-l==orr-ol)return;
            int width=Math.round((r-l)/getResources().getDisplayMetrics().density);
            int oldWidth=orr-ol>0?Math.round((orr-ol)/getResources().getDisplayMetrics().density):getResources().getConfiguration().screenWidthDp-2*DesignTokens.PAGE;
            if(LibraryPresentation.columns(width,true)!=LibraryPresentation.columns(oldWidth,true))currentList.post(()->{if(gameList==currentList)renderGames();});
        });
    }
    private String sortLabel(){return sortMode==1?"Recent":sortMode==2?"Played":"A–Z";}
    private void updateModeButton(){
        if(libraryModeButton!=null){libraryModeButton.setText(libraryGrid?"List":"Grid");libraryModeButton.setContentDescription(libraryGrid?"Switch to list view":"Switch to grid view");}
    }
    private void updateLibraryFilters(){
        libraryFilters.removeAllViews();
        addLibraryFilter("All",null,false,libraryFilter==null&&!pspOnly);
        for(ConsoleSystem system:ConsoleSystem.values())addLibraryFilter(system.shortLabel,system,false,libraryFilter==system&&!pspOnly);
        addLibraryFilter("PSP",null,true,pspOnly);
    }
    private void addLibraryFilter(String name,ConsoleSystem system,boolean portable,boolean active){
        Button chip=button(name,v->{
            if(libraryFilter==system&&pspOnly==portable)return;
            libraryFilter=system;pspOnly=portable;
            // Keep the search, favorites scope and current sort.
            for(int i=0;i<libraryFilters.getChildCount();i++){
                Button item=(Button)libraryFilters.getChildAt(i);boolean selected=item==v;
                item.setSelected(selected);item.setTextColor(selected?DesignTokens.ON_ACCENT:SUB);
                item.setBackground(ProductUi.ripple(this,selected?ACCENT:PANEL,DesignTokens.CONTROL_RADIUS,!selected));
            }
            resetLibraryResults();MotionUi.results(this,gameList);
        });
        chip.setSelected(active);chip.setTextColor(active?DesignTokens.ON_ACCENT:SUB);
        chip.setBackground(ProductUi.ripple(this,active?ACCENT:PANEL,DesignTokens.CONTROL_RADIUS,!active));
        chip.setContentDescription("Filter: "+(portable?"PlayStation Portable":system==null?"All systems":system.label));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(48));lp.rightMargin=dp(8);libraryFilters.addView(chip,lp);
    }
    private void resetLibraryResults(){
        libraryLimit=LibraryPresentation.PAGE_SIZE;libraryScrollY=0;renderGames();
        // Keep the search field visible and avoid stale scroll coordinates.
        if(libraryScroll!=null)libraryScroll.scrollTo(0,0);
    }
    private boolean entryFavorite(Object entry){return entry instanceof File?favorite((File)entry):((PspLinks.Game)entry).favorite;}
    private String entryConsole(Object entry){return entry instanceof File?systemOf((File)entry).shortLabel:"PSP";}
    private View entryCover(Object entry){return coverView(entry);}
    private void entryDetails(Object entry){showDetails(entry);}
    private void toggleEntryFavorite(Object entry){
        if(entry instanceof File){File file=(File)entry;getPreferences(0).edit().putBoolean("favorite_"+gameKey(file),!favorite(file)).apply();}
        else psp.favorite((PspLinks.Game)entry);
        renderGames();
    }
    private Button entryFavoriteButton(Object entry){
        boolean starred=entryFavorite(entry);
        Button b=button(starred?"★":"☆",v->toggleEntryFavorite(entry));b.setTextSize(19);b.setTextColor(starred?ACCENT:SUB);
        b.setContentDescription((starred?"Remove favorite: ":"Add favorite: ")+browseTitle(entry));return b;
    }
    private Button entryOptionsButton(Object entry){
        Button b=button("⋯",v->entryDetails(entry));b.setTextSize(19);b.setContentDescription("Options for "+browseTitle(entry));return b;
    }
    private void bindEntryTile(LinearLayout tile,Object entry){
        tile.setBackground(ProductUi.ripple(this,PANEL,DesignTokens.CARD_RADIUS,true));tile.setFocusable(true);
        tile.setOnClickListener(v->openEntry(entry));tile.setOnLongClickListener(v->{entryDetails(entry);return true;});
    }
    private View libraryTile(Object entry,boolean grid){
        LinearLayout tile=card();
        TextView title=heading(browseTitle(entry),16);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        String subtitle=entryConsole(entry);
        if(!grid){
            if(entry instanceof File){long time=played((File)entry);subtitle+=" · "+(time>0?LibraryStats.duration(time)+" played":"Ready to play");}
            else subtitle+=BuildConfig.EMBEDDED_PSP?" · Linked game":" · Native build required";
        }
        TextView meta=secondary(subtitle);
        Button favorite=entryFavoriteButton(entry),options=entryOptionsButton(entry);
        if(grid){
            tile.setPadding(dp(8),dp(8),dp(8),dp(8));
            View cover=new LibraryCoverFrame(this,entryCover(entry));add(tile,cover,8);
            title.setMinLines(2);add(tile,title,2);add(tile,meta,4);
            LinearLayout actions=row();actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            actions.addView(favorite,new LinearLayout.LayoutParams(dp(48),dp(48)));
            actions.addView(options,new LinearLayout.LayoutParams(dp(48),dp(48)));tile.addView(actions);
        }else{
            LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(entryCover(entry),new LinearLayout.LayoutParams(dp(56),dp(72)));
            LinearLayout words=vertical();words.setPadding(dp(12),0,dp(4),0);add(words,title,3);add(words,meta,0);
            r.addView(words,new LinearLayout.LayoutParams(0,-2,1));
            r.addView(favorite,new LinearLayout.LayoutParams(dp(48),dp(48)));r.addView(options,new LinearLayout.LayoutParams(dp(48),dp(48)));tile.addView(r);
        }
        bindEntryTile(tile,entry);return tile;
    }
    private void renderGames(){
        if(gameList==null||home||settingsPage||playing||detailsGame!=null)return;
        MotionUi.finish(gameList);gameList.removeAllViews();
        ArrayList<Object> entries=new ArrayList<>(libraryFiles());
        if(libraryFilter==null)entries.addAll(psp.games());
        ArrayList<Object> matches=new ArrayList<>();
        int total=0;
        for(Object entry:entries){
            if(favoritesOnly&&!entryFavorite(entry))continue;
            total++;
            boolean match=entry instanceof File?LibraryQuery.matches(query,browseTitle(entry),systemOf((File)entry)):
                LibraryQuery.matches(query,browseTitle(entry),"PSP PlayStation Portable");
            if(match)matches.add(entry);
        }
        Collections.sort(matches,(x,y)->LibraryQuery.compare(browseTitle(x),browseKey(x),browseRecent(x),browsePlayed(x),browseTitle(y),browseKey(y),browseRecent(y),browsePlayed(y),sortMode));
        int shown=Math.min(matches.size(),libraryLimit);
        int width=gameList.getWidth()>0?Math.round(gameList.getWidth()/getResources().getDisplayMetrics().density):
            getResources().getConfiguration().screenWidthDp-2*DesignTokens.PAGE;
        int columns=LibraryPresentation.columns(width,libraryGrid);
        if(libraryGrid){
            for(int i=0;i<shown;i+=columns){
                LinearLayout r=row();r.setGravity(Gravity.TOP);
                for(int k=0;k<columns;k++){
                    View tile=i+k<shown?libraryTile(matches.get(i+k),true):new View(this);
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                    if(k<columns-1)lp.rightMargin=dp(LibraryPresentation.GAP);r.addView(tile,lp);
                }
                add(gameList,r,LibraryPresentation.GAP);
            }
        }else for(int i=0;i<shown;i++)add(gameList,libraryTile(matches.get(i),false),8);
        countLabel.setText(LibraryPresentation.count(shown,matches.size(),total,favoritesOnly));
        if(shown<matches.size())add(gameList,button("Show more · "+(matches.size()-shown)+" remaining",v->{
            int previous=libraryScroll==null?0:libraryScroll.getScrollY();
            libraryLimit=LibraryPresentation.nextLimit(libraryLimit);renderGames();
            if(libraryScroll!=null)libraryScroll.post(()->{if(libraryScroll!=null)libraryScroll.scrollTo(0,previous);});
        }),8);
        if(shown==0){
            LinearLayout empty=card();
            add(empty,heading(total==0?(favoritesOnly?"No favorites here":"No games here"):"No matching games",18),6);
            add(empty,secondary(total==0?(favoritesOnly?"Star a game to keep it here.":pspOnly?"Import an ISO, CSO or PBP file to link a PSP game.":"Import game files to start playing."):"Try a different title or console."),8);
            if(!query.isEmpty()||libraryFilter!=null||pspOnly)add(empty,button("Clear filters",v->{query="";libraryFilter=null;pspOnly=false;libraryLimit=LibraryPresentation.PAGE_SIZE;libraryScrollY=0;showLibrary();}),0);
            else if(favoritesOnly)add(empty,button("Browse library",v->openLibrary(null,false)),0);
            else add(empty,button("Import games",v->pick()),0);
            add(gameList,empty,8);
        }
    }
    private String browseTitle(Object entry){return entry instanceof File?displayName((File)entry):((PspLinks.Game)entry).title();}
    private String browseKey(Object entry){return entry instanceof File?gameKey((File)entry):"psp_"+((PspLinks.Game)entry).id;}
    private long browseRecent(Object entry){return entry instanceof File?lastPlayed((File)entry):((PspLinks.Game)entry).recent;}
    private long browsePlayed(Object entry){return entry instanceof File?played((File)entry):0;}
    private void showPspPerformance(PspLinks.Game game){
        LinearLayout form=SettingsUi.form(this);
        add(form,secondary("Settings apply next launch. OpenGL uses the GPU; JIT accelerates PSP CPU execution. Compatibility uses the previous software interpreter. After an interrupted session the next launch can fall back to a safer mode."),10);
        SettingsUi.section(form,"Rendering");
        Spinner mode=profileChoice(form,"Emulation mode",new String[]{"Compatibility (software + interpreter)","Fast CPU (software + JIT)","Hardware (OpenGL + JIT)","Experimental (Vulkan + JIT, 1×)"},Math.max(0,Math.min(3,getPreferences(0).getInt("psp_mode_"+game.id,2))));
        Spinner skip=profileChoice(form,"Frame skipping",new String[]{"Off (recommended)","Skip 1 frame","Skip 2 frames"},Math.max(0,Math.min(2,getPreferences(0).getInt("psp_skip_"+game.id,0))));
        Spinner scale=profileChoice(form,"Internal resolution",new String[]{"1× · 480 × 272 (native)","2× · 960 × 544","3× · 1440 × 816","4× · 1920 × 1088"},Math.max(0,Math.min(3,getPreferences(0).getInt("psp_scale_"+game.id,1)-1)));
        add(form,secondary("OpenGL supports 1×–4×. Vulkan is experimental, uses 1× and may require reopening after a surface change or driver error. Run Vulkan diagnostic first. Software uses 1×. Changes apply on reopening."),8);
        add(form,secondary("Frame skipping can improve emulation speed but reduces visual smoothness. Try hardware mode first."),8);
        new AlertDialog.Builder(this).setTitle("PSP performance").setView(SettingsUi.scroll(form)).setPositiveButton("Apply",(d,w)->{
            getPreferences(0).edit().putInt("psp_mode_"+game.id,mode.getSelectedItemPosition()).putInt("psp_skip_"+game.id,skip.getSelectedItemPosition()).putInt("psp_scale_"+game.id,scale.getSelectedItemPosition()+1).apply();
            toast("PSP settings saved");if(isDetail(game))showDetails(game);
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
            intent.putExtra(MotionUi.PREFERENCE,getPreferences(0).getBoolean(MotionUi.PREFERENCE,false));
            if(OwnedPspProvider.resolve(this,game.uri)==null)intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);psp.launched(game);refreshHomeAfterPsp=home;refreshPspDetails=isDetail(game)?game.id:null;renderGames();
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
        screen=new GameSurface(this,activeSystem,bitmap,profile,getPreferences(0),gameId,mask->{touchKeys=mask;updateInput();});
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
        playerMenu=UniversalPlayerChrome.attachMenu(this,playerRoot,v->showPlayerMenu(v));editorBar=null;
        finishMotion();motionRoute="player";setContentView(playerRoot);cadence.request(1e9/core.framePeriod());syncLoop();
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
        editorBar=LayoutEditorChrome.attach(this,playerRoot,new LayoutEditorChrome.Target(){
            public String[] names(){return screen.elementNames();}
            public void select(int i){screen.selectElement(i);}
            public void resize(float factor){screen.resizeSelected(factor);}
            public void maximizeVideo(){screen.maximizeVideo();}
            public void nudge(int dx,int dy){screen.nudge(dx,dy);}
            public ControlTuning tuning(){return screen.tuning();}
            public void tuning(ControlTuning value){screen.tuning(value);}
            public boolean preview(){return screen.preview();}
            public void preview(boolean enabled){screen.preview(enabled);}
            public void align(int axis,int alignment){screen.alignSelected(axis,alignment);}
            public int grid(){return screen.grid();}
            public void grid(int divisions){screen.grid(divisions);}
            public void undo(){screen.undoLayout(false);}
            public void redo(){screen.undoLayout(true);}
            public void reset(){screen.resetLayout();}
            public boolean gameProfileAvailable(){return screen.gameProfileAvailable();}
            public boolean customLayout(){return screen.customLayout();}
            public void finish(LayoutProfile.Scope scope){finishLayout(scope);}
        });
        toast("Drag or pinch a selected control. Swipe the toolbar for grid, alignment, undo and reset.");
    }
    private void finishLayout(LayoutProfile.Scope scope){
        if(screen==null||!screen.isEditing())return;
        screen.finishEdit(scope);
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
    private boolean landscapePreferred(){return getPreferences(0).getBoolean(orientationKey(),true);}
    private void applyGameOrientation(){
        setRequestedOrientation(landscapePreferred()?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }
    private void showPlayerMenu(View anchor){
        if(!playing||screen==null||screen.isEditing()||activePlayerMenu!=null)return;
        final boolean wasPaused=paused;
        PlayerMenuModel.State state=new PlayerMenuModel.State(false,loaded,wasPaused,screen.controlsHidden(),muted,showPerformance,immersive,landscapePreferred(),speed,0,false,true,loaded&&core.supportsStates(),loaded&&core.supportsStates()&&stateFile(0).isFile());
        paused=true;syncLoop();
        activePlayerMenu=UniversalPlayerChrome.menu(this,playerTitle,activeSystem.label,state,action->{
            activePlayerMenu=null;if(!playing)return;
            paused=PlayerMenuModel.restorePaused(wasPaused,action);
            switch(action){
                case RESUME:case CANCEL:syncLoop();break;
                case PAUSE:saveGame();syncLoop();break;
                case SAVES:showSaves();break;
                case QUICK_SAVE:quickState(false,wasPaused);break;
                case QUICK_LOAD:quickState(true,wasPaused);break;
                case EDIT:editLayout();break;
                case TOUCH:clearInput();screen.toggleControls();syncLoop();break;
                case SETTINGS:showPlayerSettings();break;
                case CONTROLLER:showControllerSettings(activeSystem);break;
                case AUDIO:muted=!muted;syncLoop();break;
                case STATS:
                    showPerformance=!showPerformance;
                    getPreferences(0).edit().putBoolean("show_performance",showPerformance).apply();
                    PerformanceTelemetry.display(performanceOverlay,showPerformance,telemetry.overlay());syncLoop();break;
                case REPORT:{
                    paused=true;syncLoop();AlertDialog report=PerformanceTelemetry.reportDialog(this,telemetry.report());
                    report.setOnDismissListener(d->{if(playing&&loaded){paused=wasPaused;syncLoop();}});report.show();break;
                }
                case SPEED:speed=speed==1?2:speed==2?3:1;syncLoop();toast("Speed: "+speed+"×");break;
                case FULLSCREEN:
                    immersive=!immersive;getPreferences(0).edit().putBoolean("player_immersive",immersive).apply();applyPlayerInsets();syncLoop();break;
                case ORIENTATION:
                    getPreferences(0).edit().putBoolean(orientationKey(),!landscapePreferred()).apply();
                    clearInput();screen.reset();applyGameOrientation();syncLoop();break;
                case HELP:{
                    paused=true;syncLoop();
                    AlertDialog help=new AlertDialog.Builder(this).setTitle("Controls").setMessage("Use the side controls with multiple fingers. Edit screen & controls adjusts size and positions inside the reserved side areas. The game stays in the center. Hide touch controls to enlarge the video when using a physical controller. The DS lower screen accepts touch without button interference.").setPositiveButton("OK",null).create();
                    help.setOnDismissListener(d->{if(playing&&loaded){paused=wasPaused;syncLoop();}});help.show();break;
                }
                case EXIT:returnToBrowse();break;
                default:syncLoop();break;
            }
        });
        activePlayerMenu.show();
    }
    private String profileKey(ConsoleSystem system){return "profile_"+system.id+"_";}
    private PlayerProfile loadProfile(ConsoleSystem system){
        SharedPreferences p=getPreferences(0);String k=profileKey(system);
        int old=system==DMG?p.getInt("display_style_gb",0):0;
        return new PlayerProfile(p.getInt(k+"theme",0),p.getInt(k+"size",100),p.getInt(k+"opacity",65),p.getInt(k+"filter",old),
            p.getBoolean(k+"left",false),p.getBoolean(k+"haptics",true),p.getBoolean(k+"ab",false),p.getBoolean(k+"xy",false));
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
        LinearLayout form=SettingsUi.form(this);
        add(form,secondary("Settings apply only to "+system.label+". Use Edit screen & controls to arrange your layout."),4);
        SettingsUi.section(form,"Display");
        Spinner filter=profileChoice(form,"Video filter",new String[]{"Original pixels","Grayscale","Amber","Smooth","Scanlines"},profile.filter);
        SettingsUi.section(form,"Touch controls");
        SeekBar opacity=profileSlider(form,"Control opacity",45,100,profile.opacity);
        CheckBox vibration=profileCheck(form,"Haptic feedback",profile.haptics);
        SettingsUi.section(form,"Physical controller");
        CheckBox ab=profileCheck(form,"Swap A/B in default controller mapping",profile.swapAB);
        CheckBox xy=profileCheck(form,"Swap X/Y in default controller mapping",profile.swapXY);
        xy.setVisibility(system==ConsoleSystem.NINTENDO_DS||system==ConsoleSystem.SNES?View.VISIBLE:View.GONE);
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Display & input · "+system.shortLabel).setView(scroll)
            .setPositiveButton("Apply",(d,w)->{
                if(playing&&loaded&&activeSystem==system)applyProfile(new PlayerProfile(0,profile.size,45+opacity.getProgress(),filter.getSelectedItemPosition(),profile.leftHanded,vibration.isChecked(),ab.isChecked(),xy.isChecked()));
            })
            .setNeutralButton("Reset defaults",(d,w)->{if(playing&&loaded&&activeSystem==system)applyProfile(new PlayerProfile(0,100,65,0,false,true,false,false));})
            .setNegativeButton("Cancel",null).create();
        dialog.setOnDismissListener(d->{if(wasRunning&&playing&&loaded&&activeSystem==system){paused=false;syncLoop();}});
        dialog.show();
    }
    @Override public void onBackPressed(){
        if(playing&&screen!=null&&screen.isEditing()){finishLayout(LayoutProfile.Scope.CANCEL);return;}
        if(playing){showPlayerMenu(playerMenu);return;}
        if(detailsGame!=null){returnToBrowse();return;}
        if(!home){showHome();return;}
        if(loaded&&!saveGame())return;
        super.onBackPressed();
    }

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView text(String s,int size){return ProductUi.text(this,s,size,FG,false);}
    private Button button(String s,View.OnClickListener l){return ProductUi.button(this,s,l);}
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
        if(request==7412){showStore();return;}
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
            int added=0,duplicates=0,failed=0,processed=0,ps2Imported=0,ps2Corrected=0;
            ArrayList<String> errors=new ArrayList<>();
            for(Uri uri:uris){
                String name="Game file";long size=-1;
                try{
                    try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
                        if(c!=null&&c.moveToFirst()){if(!c.isNull(0))name=c.getString(0);if(!c.isNull(1))size=c.getLong(1);}
                    }
                    String ext=PspFormat.extension(name);
                    IsoDiscIdentity.Kind iso=ext.equals("iso")?
                        IsoDiscIdentity.detect(()->getContentResolver().openInputStream(uri)):IsoDiscIdentity.Kind.UNKNOWN;
                    if(ext.equals("iso")&&iso==IsoDiscIdentity.Kind.UNKNOWN)
                        throw new IOException("ISO console could not be identified. No PSP entry was created.");
                    if(iso==IsoDiscIdentity.Kind.PS1)throw new IOException("PlayStation 1 games are not supported yet");
                    if(iso==IsoDiscIdentity.Kind.PS2||ext.equals("chd")){
                        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2||android.os.Build.VERSION.SDK_INT<28)
                            throw new IOException("Install the PS2-enabled Android 9+ build");
                        Ps2DiscStore discs=new Ps2DiscStore(Ps2NativeProbe.base(getApplicationContext()));
                        int before=discs.list().size();
                        try(InputStream in=getContentResolver().openInputStream(uri)){
                            discs.importDisc(in,name,size,bytes->runOnUiThread(()->{
                                if(!isDestroyed())progress.setMessage("Importing PlayStation 2 · "+(bytes/1048576)+" MiB");
                            }));
                        }
                        if(discs.list().size()>before)added++;else duplicates++;
                        ps2Imported++;
                        if(psp.removeExternalMisclassification(uri))ps2Corrected++;
                    }else if(PspFormat.supported(name)){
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
            final int a=added,d=duplicates,f=failed,ps2Count=ps2Imported,corrected=ps2Corrected;
            runOnUiThread(()->{
                if(isDestroyed())return;importing=false;progress.dismiss();
                if(a>0||d>0)openLibrary(null,false);
                String message=a+" imported · "+d+" already in library · "+f+" failed";
                if(ps2Count>0)message+="\nPlayStation 2: "+ps2Count+" games ready in the PS2 library";
                if(corrected>0)message+="\nCorrected "+corrected+" previous PSP links";
                for(String error:errors)message+="\n\n"+error;
                if(f>errors.size())message+="\n\n+"+(f-errors.size())+" more errors";
                AlertDialog.Builder complete=new AlertDialog.Builder(this).setTitle("Import complete").setMessage(message);
                if(ps2Count>0)complete.setPositiveButton("Open PS2 library",(dialog,which)->openPs2Library()).setNegativeButton("Close",null);
                else complete.setPositiveButton("OK",null);
                complete.show();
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
    static android.content.SharedPreferences libraryPreferences(android.content.Context c){
        String cls=MainActivity.class.getName(),prefix=c.getPackageName()+".";
        return c.getSharedPreferences(cls.startsWith(prefix)?cls.substring(prefix.length()):cls,0);
    }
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
            stopLoop();releaseAudio();core.close();loaded=false;gameId=id(f);
            activeSystem=target;core=coreManager.select(target);
            frame=new int[core.width()*core.height()];bitmap=Bitmap.createBitmap(core.width(),core.height(),Bitmap.Config.ARGB_8888);
            File sf=saveFile(".sav");
            byte[] saved=sf.isFile()?readAtomic(sf,saveLimit()):new byte[0];
            int result=openCore(f,bytes,saved);
            if(result!=0){core.close();throw new IOException("Unsupported or damaged ROM ("+result+")");}
            loaded=true;paused=false;clearInput();lastRam=readCoreSave();newSession=true;
            telemetry.session(activeSystem.label);
            bitmap.eraseColor(0xffe6efba);
            getPreferences(0).edit().putString("last",gameId).putString("last_system",activeSystem.id).apply();showPlayer(f);
        }catch(Exception e){if(!loaded)returnToBrowse();toast("Cannot start game: "+e.getMessage());}
    }
    private byte[] readCoreSave(){synchronized(coreGate){return core.save();}}
    private boolean saveGame(){
        if(!loaded||gameId==null)return true;
        byte[] ram=readCoreSave();if(ram==null){toast("Save unavailable");return false;}if(ram.length==0||Arrays.equals(lastRam,ram))return true;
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
    private void quickState(boolean load,boolean wasPaused){
        if(!playing||!loaded||!core.supportsStates()){paused=wasPaused;syncLoop();return;}
        paused=true;syncLoop();
        final String target=activeSystem.id+":"+gameId;
        final File slot=stateFile(0);
        if(load&&!slot.isFile()){toast("Slot 1 is empty");paused=wasPaused;syncLoop();return;}
        if(!load&&!slot.isFile()){finishQuickState(target,slot,false,wasPaused,true);return;}
        final boolean[] confirmed={false};
        String when=java.text.DateFormat.getDateTimeInstance().format(new Date(slot.lastModified()));
        AlertDialog confirm=new AlertDialog.Builder(this).setTitle(load?"Load slot 1?":"Replace slot 1?")
            .setMessage((load?"Current game position will be replaced; cartridge RAM is backed up before loading.":"The previous state in slot 1 will be replaced.")+"\nSaved: "+when)
            .setPositiveButton(load?"Load":"Save",(dialog,which)->confirmed[0]=true).setNegativeButton("Cancel",null).create();
        confirm.setOnDismissListener(dialog->finishQuickState(target,slot,load,wasPaused,confirmed[0]));confirm.show();
    }
    private void finishQuickState(String target,File slot,boolean load,boolean wasPaused,boolean confirmed){
        if(!playing||!loaded||isFinishing()||isDestroyed()||!target.equals(activeSystem.id+":"+gameId))return;
        // A failed state operation deliberately leaves the game paused.
        boolean ok=!confirmed||(load?loadState(slot):saveState(slot));
        paused=ok?wasPaused:true;syncLoop();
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
    private boolean saveState(File f){
        paused=true;stopLoop();
        try{
            byte[] data=core.snapshot();
            if(data==null||data.length==0||data.length>STATE_LIMIT-32)throw new IOException("State unavailable");
            byte[] packed=new byte[data.length+32];
            System.arraycopy(stateDigest(data),0,packed,0,32);
            System.arraycopy(data,0,packed,32,data.length);
            atomicWrite(f,packed);toast("State saved");return true;
        }catch(Exception e){toast("State save failed: "+e.getMessage());return false;}
    }
    private void backupRam()throws IOException{
        byte[] current=readCoreSave();
        if(current!=null&&current.length>0)atomicWrite(saveFile(".previous.sav"),current);
    }
    private boolean loadState(File f){
        paused=true;stopLoop();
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
            if(!saveGame())return false;toast("State loaded");return true;
        }catch(Exception e){toast("State load failed: "+e.getMessage());return false;}
    }
    private void exportSave(){
        if(!saveGame())return;
        byte[] data=readCoreSave();
        if(data==null||data.length==0){toast("This cartridge has no RAM");return;}
        pendingGame=activeSystem.id+":"+gameId;pendingExport=data;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_TITLE,playerTitle.replaceAll("[^a-zA-Z0-9._ -]","_")+".sav");
        startActivityForResult(i,EXPORT);
    }
    private void importSave(){
        if(readCoreSave()==null||readCoreSave().length==0){toast("This cartridge has no RAM");return;}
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
        byte[] old=readCoreSave();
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
        loaded=true;paused=true;lastRam=readCoreSave();clearInput();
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
        if(muted||speed!=1)return;
        boolean demanding=core instanceof NdsCore;
        int rate=core.sampleRate();
        if(gameAudio!=null&&!gameAudio.reusable(rate,demanding))releaseAudio();
        if(gameAudio==null)gameAudio=new PspAudioOutput(rate,"retro-audio",demanding);
        gameAudio.active(true);
    }
    private void releaseAudio(){if(gameAudio!=null){gameAudio.close();gameAudio=null;}}
    private void stopLoop(){
        Choreographer.getInstance().removeFrameCallback(tick);
        RetroWorker old=retroWorker;retroWorker=null;
        if(gameAudio!=null)gameAudio.active(false);
        if(old!=null)old.close();
        previousTick=0;lastOverlay=null;if(telemetry!=null)telemetry.pause(System.nanoTime());recordPlay();
    }
    private boolean canRunPlayer(){return PlayerMenuModel.canRun(playing&&loaded,foreground,hasWindowFocus(),paused,isFinishing());}
    private void syncLoop(){
        stopLoop();clearInput();
        boolean running=canRunPlayer();
        if(screen!=null){screen.reset();screen.setRunning(running);}
        if(running){
            initAudio();lastSave=System.nanoTime();
            final RetroWorker[] owner=new RetroWorker[1];
            PspAudioOutput output=muted||speed!=1?null:gameAudio;
            owner[0]=new RetroWorker(core,coreGate,inputLatch,output,telemetry,activeSystem.label,speed,Math.round(cadence.actualHz()),bitmap,()->runOnUiThread(()->{owner[0].renderCallbackStarted();presentRetro(owner[0]);}));
            retroWorker=owner[0];retroWorker.start();Choreographer.getInstance().postFrameCallback(tick);
        }
    }
    private void presentRetro(RetroWorker source){
        if(source==null||source!=retroWorker||!canRunPlayer())return;
        if(source.failure()!=null){
            String reason=source.failure();paused=true;stopLoop();releaseAudio();
            // Preserve the last successful on-disk save if the failed core cannot return RAM.
            try{saveGame();}catch(RuntimeException ignored){}core.close();loaded=false;clearInput();
            if(screen!=null){screen.reset();screen.setRunning(false);}
            toast("Emulation stopped: "+reason);return;
        }
        if(source.present()&&screen!=null)screen.invalidate();
    }
    private void tick(long now){
        if(!canRunPlayer())return;
        RetroWorker worker=retroWorker;if(worker==null)return;
        if(previousTick!=0)playMillis+=LibraryStats.elapsedMillis(previousTick,now);
        previousTick=now;
        presentRetro(worker);if(retroWorker!=worker)return;
        if(showPerformance){
            String overlay=telemetry.overlay();
            if(!overlay.equals(lastOverlay)){lastOverlay=overlay;worker.refresh(Math.round(cadence.actualHz()));PerformanceTelemetry.display(performanceOverlay,true,overlay);}
        }
        if(now-lastSave>5_000_000_000L){saveGame();recordPlay();lastSave=now;}
        Choreographer.getInstance().postFrameCallback(tick);
    }
    @Override protected void onResume(){super.onResume();foreground=true;if(refreshHomeAfterPs2){refreshHomeAfterPs2=false;if(home)showHome();}if(refreshHomeAfterPsp){refreshHomeAfterPsp=false;if(home)showHome();}if(refreshPspDetails!=null){String id=refreshPspDetails;refreshPspDetails=null;if(detailsGame instanceof PspLinks.Game&&((PspLinks.Game)detailsGame).id.equals(id))showDetails(detailsGame);}if(playing&&loaded)cadence.request(1e9/core.framePeriod());syncLoop();}
    @Override protected void onPause(){foreground=false;finishMotion();clearInput();stopLoop();releaseAudio();cadence.restore();saveGame();super.onPause();}
    @Override protected void onDestroy(){finishMotion();if(controllers!=null)controllers.close();stopLoop();releaseAudio();cadence.restore();core.close();super.onDestroy();}
    @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);if(playing){if(has)applyPlayerInsets();syncLoop();}else if(!has)clearInput();}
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
