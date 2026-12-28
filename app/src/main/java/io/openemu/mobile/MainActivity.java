package io.openemu.mobile;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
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
    private static final int PICK=20, EXPORT=21, IMPORT_SAVE=22, LIMIT=8*1024*1024, STATE_LIMIT=512*1024;
    private static final long PERIOD=16742706L;
    private static final int BG=0xff121a21, PANEL=0xff26343c, FG=0xffe6efea;
    private final int[] frame=new int[160*144];
    private final short[] sound=new short[coreAudioCount()];
    private final Bitmap bitmap=Bitmap.createBitmap(160,144,Bitmap.Config.ARGB_8888);
    private int touchKeys, gamepadKeys, speed=1;
    private String pendingGame;
    private byte[] pendingExport;
    private long nextFrame,lastSave;
    private boolean loaded,paused,foreground,muted,importing;
    private String gameId;
    private byte[] lastRam=new byte[0];
    private AudioTrack audio;
    private TextView status,title;
    private Button pauseButton,muteButton,speedButton;
    private Screen screen;
    private File library, saves, states;
    private final Choreographer.FrameCallback tick=this::tick;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        library=new File(getFilesDir(),"roms"); library.mkdirs();
        saves=new File(getFilesDir(),"saves"); saves.mkdirs();
        states=new File(getFilesDir(),"states"); states.mkdirs();
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(16),dp(10),dp(16),dp(8)); root.setBackgroundColor(BG);
        title=text("OPEN EMU",24); title.setTypeface(null,Typeface.BOLD); root.addView(title);
        status=text("Game Boy • Import a ROM to begin",14); root.addView(status);
        LinearLayout menu=row();
        menu.addView(button("Import",v->pick()),weight());
        menu.addView(button("Library",v->showLibrary()),weight());
        pauseButton=button("Pause",v->{if(loaded){paused=!paused;pauseButton.setText(paused?"Resume":"Pause");if(paused)saveGame();syncLoop();}});
        menu.addView(pauseButton,weight()); root.addView(menu);
        screen=new Screen(); root.addView(screen,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=row(); controls.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout dpad=new LinearLayout(this); dpad.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top=row(),mid=row(),bottom=row(); top.setGravity(Gravity.CENTER);bottom.setGravity(Gravity.CENTER);
        top.addView(key("▲",64),new LinearLayout.LayoutParams(dp(54),dp(48)));
        mid.addView(key("◀",32),new LinearLayout.LayoutParams(dp(54),dp(48)));
        mid.addView(new Space(this),new LinearLayout.LayoutParams(dp(54),dp(48)));
        mid.addView(key("▶",16),new LinearLayout.LayoutParams(dp(54),dp(48)));
        bottom.addView(key("▼",128),new LinearLayout.LayoutParams(dp(54),dp(48)));
        dpad.addView(top);dpad.addView(mid);dpad.addView(bottom);
        controls.addView(dpad); controls.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        LinearLayout ab=row();ab.addView(key("B",2),new LinearLayout.LayoutParams(dp(62),dp(64)));ab.addView(key("A",1),new LinearLayout.LayoutParams(dp(62),dp(64)));controls.addView(ab);
        root.addView(controls);
        LinearLayout system=row();system.setGravity(Gravity.CENTER);
        system.addView(key("SELECT",4),weight());system.addView(key("START",8),weight());root.addView(system);
        LinearLayout actions=row();
        actions.addView(button("Saves",v->showSaves()),weight());
        speedButton=button("1×",v->{speed=speed==1?2:speed==2?3:1;speedButton.setText(speed+"×");syncLoop();});
        actions.addView(speedButton,weight());
        muteButton=button("Mute",v->{muted=!muted;muteButton.setText(muted?"Unmute":"Mute");syncLoop();});actions.addView(muteButton,weight());
        actions.addView(button("Close",v->closeGame()),weight());root.addView(actions);
        setContentView(root);
        String previous=getPreferences(0).getString("last",null);
        if(previous!=null && previous.matches("[0-9a-f]{64}")) {
            File f=new File(library,previous+".gb");
            if(f.isFile()) openGame(f);
        }
    }

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(FG);return t;}
    private Button button(String s,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(FG);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL));b.setOnClickListener(l);return b;}
    private Button key(String s,int bit){
        Button b=button(s,v->{});
        b.setOnTouchListener((v,e)->{switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN: touchKeys|=bit;v.setPressed(true);return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:touchKeys&=~bit;v.setPressed(false);if(e.getActionMasked()==MotionEvent.ACTION_UP)v.performClick();return true;
            default:return true;
        }});return b;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void pick(){
        if(importing)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i,PICK);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==EXPORT||request==IMPORT_SAVE){handleSaveResult(request,result,data);return;}
        if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();importing=true;status.setText("Importing ROM…");
        new Thread(()->{
            try {
                String name="Game Boy ROM";
                try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
                }
                byte[] bytes;
                try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Cannot open file");bytes=readBounded(in,LIMIT);}
                validate(bytes);
                String id=hash(bytes);
                File f=new File(library,id+".gb");
                atomicWrite(f,bytes);
                String label=name;
                runOnUiThread(()->{if(isDestroyed())return;importing=false;getPreferences(0).edit().putString("name_"+id,label).apply();openGame(f);});
            }catch(Exception e){runOnUiThread(()->{if(isDestroyed())return;importing=false;status.setText(loaded?"Game loaded":"Import a ROM to begin");toast("Import failed: "+e.getMessage());});}
        },"rom-import").start();
    }
    private static byte[] readBounded(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(n==0)continue;if(out.size()+n>max)throw new IOException("File too large");out.write(buf,0,n);}return out.toByteArray();
    }
    private static byte[] read(File f,int max)throws IOException{try(InputStream in=new FileInputStream(f)){return readBounded(in,max);}}
    private static void validate(byte[] bytes)throws IOException{
        if(bytes.length<32768||bytes.length%16384!=0)throw new IOException("Invalid Game Boy ROM size");
        int code=bytes[0x148]&255;
        if(code>8||bytes.length!=(32768<<code))throw new IOException("Unsupported ROM size");
        if((bytes[0x143]&255)==0xc0)throw new IOException("Game Boy Color-only ROM not supported");
        int sum=0;for(int i=0x134;i<=0x14c;i++)sum=(sum-(bytes[i]&255)-1)&255;
        if(sum!=(bytes[0x14d]&255))throw new IOException("Invalid ROM header checksum");
        int cart=bytes[0x147]&255;
        if(cart!=0 && cart!=1 && cart!=2 && cart!=3 && cart!=5 && cart!=6 && cart!=8 && cart!=9 && cart!=0x11 && cart!=0x12 && cart!=0x13 && cart!=0x19 && cart!=0x1a && cart!=0x1b)throw new IOException("Unsupported cartridge type (RTC not supported)");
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
    private void showLibrary(){
        File[] fs=library.listFiles((d,n)->n.matches("[0-9a-f]{64}\\.gb"));
        if(fs==null||fs.length==0){toast("Library empty. Import a Game Boy ROM.");return;}
        Arrays.sort(fs,(a,b)->name(a).compareToIgnoreCase(name(b)));
        String[] names=new String[fs.length];for(int i=0;i<fs.length;i++)names[i]=name(fs[i]);
        new AlertDialog.Builder(this).setTitle("Your games").setItems(names,(d,i)->openGame(fs[i])).setNegativeButton("Cancel",null).show();
    }
    private void openGame(File f){
        try {
            byte[] bytes=read(f,LIMIT);validate(bytes);
            if(!hash(bytes).equals(id(f)))throw new IOException("ROM integrity check failed");
            if(loaded&&!saveGame())return;
            stopLoop();coreClose();loaded=false;gameId=id(f);
            File sf=new File(saves,gameId+".sav");
            byte[] saved=sf.isFile()?readAtomic(sf,131072):new byte[0];
            int result=coreOpen(bytes,saved);
            if(result!=0){coreClose();throw new IOException("Unsupported or damaged ROM ("+result+")");}
            loaded=true;paused=false;touchKeys=gamepadKeys=0;lastRam=coreSave();
            bitmap.eraseColor(0xffe6efba);screen.invalidate();
            pauseButton.setText("Pause");title.setText(name(f));status.setText("Game Boy • Running");
            getPreferences(0).edit().putString("last",gameId).apply();syncLoop();
        }catch(Exception e){if(!loaded){title.setText("OPEN EMU");status.setText("No game loaded");}toast("Cannot start game: "+e.getMessage());}
    }
    private boolean saveGame(){
        if(!loaded||gameId==null)return true;
        byte[] ram=coreSave();if(ram==null||ram.length==0||Arrays.equals(lastRam,ram))return true;
        try{atomicWrite(new File(saves,gameId+".sav"),ram);lastRam=ram;return true;}
        catch(IOException e){toast("Save failed: "+e.getMessage());return false;}
    }
    private static byte[] readAtomic(File f,int max)throws IOException{
        try(InputStream in=new AtomicFile(f).openRead()){return readBounded(in,max);}
    }
    private void showSaves(){
        if(!loaded){toast("Open a game first");return;}
        paused=true;pauseButton.setText("Resume");saveGame();syncLoop();
        String[] options={"Flush cartridge save","Save state","Load state","Export .sav","Import .sav","Restore previous cartridge backup"};
        new AlertDialog.Builder(this).setTitle("Saves • game paused").setItems(options,(d,i)->{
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
    private File stateFile(int slot){return new File(states,gameId+"-"+slot+".state");}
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
            byte[] data=coreSnapshot();
            if(data==null||data.length>STATE_LIMIT-32)throw new IOException("State unavailable");
            byte[] packed=new byte[data.length+32];
            System.arraycopy(stateDigest(data),0,packed,0,32);
            System.arraycopy(data,0,packed,32,data.length);
            atomicWrite(f,packed);toast("State saved");
        }catch(Exception e){toast("State save failed: "+e.getMessage());}
    }
    private void backupRam()throws IOException{
        byte[] current=coreSave();
        if(current!=null&&current.length>0)atomicWrite(new File(saves,gameId+".previous.sav"),current);
    }
    private void loadState(File f){
        try{
            byte[] packed=readAtomic(f,STATE_LIMIT);
            if(packed.length<=32)throw new IOException("Invalid state");
            byte[] data=Arrays.copyOfRange(packed,32,packed.length);
            if(!MessageDigest.isEqual(Arrays.copyOf(packed,32),stateDigest(data)))throw new IOException("State checksum mismatch");
            backupRam();
            if(!coreRestore(data,frame))throw new IOException("Incompatible state");
            touchKeys=gamepadKeys=0;
            bitmap.setPixels(frame,0,160,0,0,160,144);screen.invalidate();
            lastRam=null;
            if(saveGame())toast("State loaded. Tap Resume.");
        }catch(Exception e){toast("State load failed: "+e.getMessage());}
    }
    private void exportSave(){
        if(!saveGame())return;
        byte[] data=coreSave();
        if(data==null||data.length==0){toast("This cartridge has no RAM");return;}
        pendingGame=gameId;pendingExport=data;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_TITLE,title.getText().toString().replaceAll("[^a-zA-Z0-9._ -]","_")+".sav");
        startActivityForResult(i,EXPORT);
    }
    private void importSave(){
        if(coreSave().length==0){toast("This cartridge has no RAM");return;}
        new AlertDialog.Builder(this).setTitle("Replace cartridge save?")
            .setMessage("Choose a raw .sav for this exact game. The game will restart and the current RAM will be backed up.")
            .setPositiveButton("Choose file",(d,w)->{
                pendingGame=gameId;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i,IMPORT_SAVE);
            }).setNegativeButton("Cancel",null).show();
    }
    private void handleSaveResult(int request,int result,Intent data){
        byte[] export=pendingExport;String target=pendingGame;pendingExport=null;pendingGame=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(!loaded||!gameId.equals(target)){toast("Game changed. Repeat the operation.");return;}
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
                    if(in==null)throw new IOException("Cannot open file");imported=readBounded(in,131072);
                }
                replaceSave(imported);
            }
        }catch(Exception e){toast("Save operation failed: "+e.getMessage());}
    }
    private void replaceSave(byte[] data)throws Exception{
        byte[] old=coreSave();
        if(data.length==0||data.length!=old.length)throw new IOException("RAM size does not match this cartridge");
        File f=new File(library,gameId+".gb");
        byte[] rom=read(f,LIMIT);validate(rom);
        backupRam();
        atomicWrite(new File(saves,gameId+".sav"),data);
        stopLoop();loaded=false;
        if(coreOpen(rom,data)!=0){
            atomicWrite(new File(saves,gameId+".sav"),old);
            loaded=coreOpen(rom,old)==0;
            lastRam=old;screen.invalidate();syncLoop();
            throw new IOException("Could not restart game");
        }
        loaded=true;paused=true;lastRam=coreSave();touchKeys=gamepadKeys=0;
        bitmap.eraseColor(0xffe6efba);screen.invalidate();pauseButton.setText("Resume");syncLoop();
        toast("Cartridge save restored. Tap Resume.");
    }
    private void restoreBackup(){
        File f=new File(saves,gameId+".previous.sav");
        if(!f.exists()){toast("No previous backup");return;}
        new AlertDialog.Builder(this).setTitle("Restore previous cartridge RAM?")
            .setMessage("This restarts the game and swaps the backup with the current RAM.")
            .setPositiveButton("Restore",(d,w)->{try{replaceSave(readAtomic(f,131072));}catch(Exception e){toast("Restore failed: "+e.getMessage());}})
            .setNegativeButton("Cancel",null).show();
    }
    private void closeGame(){
        if(loaded&&!saveGame())return;
        stopLoop();coreClose();loaded=false;paused=false;gameId=null;touchKeys=gamepadKeys=0;
        getPreferences(0).edit().remove("last").apply();
        title.setText("OPEN EMU");status.setText("Import a ROM to begin");pauseButton.setText("Pause");screen.invalidate();
    }
    private void initAudio(){
        if(muted||speed!=1||audio!=null)return;
        try {
            int min=AudioTrack.getMinBufferSize(32768,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)return;
            audio=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(32768).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(min,sound.length*2*6)).setTransferMode(AudioTrack.MODE_STREAM).build();
            audio.play();
        }catch(RuntimeException e){releaseAudio();}
    }
    private void releaseAudio(){if(audio!=null){try{audio.pause();audio.flush();}catch(RuntimeException ignored){}audio.release();audio=null;}}
    private void stopLoop(){Choreographer.getInstance().removeFrameCallback(tick);releaseAudio();nextFrame=0;}
    private void syncLoop(){
        stopLoop();
        if(loaded&&foreground&&!paused){initAudio();lastSave=System.nanoTime();Choreographer.getInstance().postFrameCallback(tick);}
    }
    private void tick(long now){
        if(!loaded||!foreground||paused)return;
        long period=PERIOD/speed;
        if(nextFrame==0||now-nextFrame>period*5)nextFrame=now;
        int n=0;
        while(now>=nextFrame&&n<speed+2){
            n++;
            if(!coreFrame(touchKeys|gamepadKeys,frame,sound)){
                stopLoop();coreClose();loaded=false;status.setText("Emulation stopped: core error");screen.invalidate();return;
            }
            if(audio!=null){try{if(audio.write(sound,0,sound.length,AudioTrack.WRITE_NON_BLOCKING)<0)releaseAudio();}catch(RuntimeException e){releaseAudio();}}
            nextFrame+=period;
        }
        if(n>0){bitmap.setPixels(frame,0,160,0,0,160,144);screen.invalidate();}
        if(now-lastSave>5_000_000_000L){saveGame();lastSave=now;}
        Choreographer.getInstance().postFrameCallback(tick);
    }
    @Override protected void onResume(){super.onResume();foreground=true;syncLoop();}
    @Override protected void onPause(){foreground=false;touchKeys=gamepadKeys=0;stopLoop();saveGame();super.onPause();}
    @Override protected void onDestroy(){stopLoop();coreClose();super.onDestroy();}
    @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);if(!has)touchKeys=gamepadKeys=0;}
    private int map(int k){switch(k){
        case KeyEvent.KEYCODE_BUTTON_A:case KeyEvent.KEYCODE_Z:return 1;
        case KeyEvent.KEYCODE_BUTTON_B:case KeyEvent.KEYCODE_X:return 2;
        case KeyEvent.KEYCODE_BUTTON_SELECT:case KeyEvent.KEYCODE_SHIFT_RIGHT:return 4;
        case KeyEvent.KEYCODE_BUTTON_START:case KeyEvent.KEYCODE_ENTER:return 8;
        case KeyEvent.KEYCODE_DPAD_RIGHT:return 16;
        case KeyEvent.KEYCODE_DPAD_LEFT:return 32;
        case KeyEvent.KEYCODE_DPAD_UP:return 64;
        case KeyEvent.KEYCODE_DPAD_DOWN:return 128;
        default:return 0;}}
    @Override public boolean onKeyDown(int k,KeyEvent e){int bit=map(k);if(loaded&&bit!=0){gamepadKeys|=bit;return true;}return super.onKeyDown(k,e);}
    @Override public boolean onKeyUp(int k,KeyEvent e){int bit=map(k);if(bit!=0){gamepadKeys&=~bit;return true;}return super.onKeyUp(k,e);}
    private final class Screen extends View{
        final Paint p=new Paint();
        Screen(){super(MainActivity.this);p.setFilterBitmap(false);}
        @Override protected void onDraw(Canvas c){
            c.drawColor(BG);float scale=Math.min(getWidth()/160f,getHeight()/144f);
            float w=160*scale,h=144*scale,x=(getWidth()-w)/2,y=(getHeight()-h)/2;
            if(loaded)c.drawBitmap(bitmap,null,new RectF(x,y,x+w,y+h),p);
            else{p.setColor(0xff193b32);c.drawRect(x,y,x+w,y+h,p);p.setColor(0xffe6efba);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(14));c.drawText("NO CARTRIDGE",getWidth()/2f,getHeight()/2f,p);}
        }
    }
}
