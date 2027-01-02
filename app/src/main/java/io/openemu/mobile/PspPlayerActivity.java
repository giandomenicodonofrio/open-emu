package io.openemu.mobile;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.hardware.input.InputManager;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.ArrayList;

/** In-APK PSP player. Native lifecycle and audio run on one worker, never the UI thread. */
public final class PspPlayerActivity extends Activity implements InputManager.InputDeviceListener {
    private static final Object SESSION=new Object();
    private static final long IMAGE_LIMIT=4L*1024*1024*1024;
    private static native int nativeOpen(String library,String system,String saves,String game,String trace,int mode,int skip,int scale,Surface initialSurface);
    private static native int nativeScale();
    private static native int nativeMode();
    private static native long nativePeriod();
    private static native long nativeGuestTime();
    private static native int nativeFrame(int buttons,int x,int y,int[] pixels,short[] audio);
    private static native void nativeClose();
    private static native void nativeSurface(Surface surface);
    private volatile boolean stopping,foreground,paused,focused,ready;
    private volatile int touchMask,physicalMask,padAnalog;
    private final InputLatch digitalInput=new InputLatch(2);
    private volatile long touchStick;
    private int touchDead=8,padDead=15;
    private int controlOpacity=65;
    private boolean precision,haptics=true;
    private InputManager inputManager;
    private volatile boolean muted,hideControls;
    private volatile PspAudioOutput sessionAudio;
    private final DisplayCadence cadence=new DisplayCadence(this);
    private volatile int displayHz=60;
    private final Bitmap bitmap=Bitmap.createBitmap(480,272,Bitmap.Config.ARGB_8888);
    private final Object frameLock=new Object();
    private final java.util.HashMap<Long,Integer> heldKeys=new java.util.HashMap<>();
    private final java.util.LinkedHashMap<Integer,Integer> padSticks=new java.util.LinkedHashMap<>();
    private final java.util.HashMap<Integer,Integer> padHats=new java.util.HashMap<>();
    private PadView view;private TextView status;private Button menu;
    private AlertDialog activePlayerMenu;
    private boolean pausedBeforeEdit;
    private LinearLayout editorBar;
    private TextureView videoView;
    private final Object surfaceLock=new Object();
    private Surface videoSurface;
    private int surfaceGeneration;
    private volatile boolean directVideo,directPreferred=true;
    private String title,gameKey;
    private int requestedMode,skip,requestedScale;
    private volatile int actualScale=1;
    private volatile int actualMode;
    private volatile boolean showStats;
    private PerformanceTelemetry telemetry;
    private TextView performanceOverlay;
    private static String modeName(int mode){return mode==3?"Vulkan + JIT (experimental)":mode==2?"OpenGL + JIT":mode==1?"Software + JIT":"Compatibility";}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(!BuildConfig.EMBEDDED_PSP){finish();return;}
        Uri uri=getIntent().getData();String name=getIntent().getStringExtra("name");
        if(uri==null||name==null||!"content".equals(uri.getScheme())||!PspFormat.supported(name)){finish();return;}
        telemetry=new PerformanceTelemetry(this);telemetry.session("PSP");
        title=name;gameKey=getIntent().getStringExtra("gameKey");if(gameKey==null)gameKey="unknown";
        requestedMode=Math.max(0,Math.min(3,getIntent().getIntExtra("pspMode",2)));
        skip=Math.max(0,Math.min(2,getIntent().getIntExtra("pspSkip",0)));
        requestedScale=Math.max(1,Math.min(4,getIntent().getIntExtra("pspScale",1)));
        SharedPreferences analogPrefs=getSharedPreferences("psp_layout_v1",MODE_PRIVATE);
        touchDead=Math.max(0,Math.min(35,analogPrefs.getInt("analog_touch_dead",8)));
        padDead=Math.max(0,Math.min(40,analogPrefs.getInt("analog_pad_dead",15)));
        precision=analogPrefs.getBoolean("analog_precision",false);
        haptics=analogPrefs.getBoolean("control_haptics",true);
        controlOpacity=Math.max(45,Math.min(100,analogPrefs.getInt("control_opacity",65)));
        // All layouts are now constrained to dedicated side rails.
        inputManager=(InputManager)getSystemService(INPUT_SERVICE);
        if(inputManager!=null)inputManager.registerInputDeviceListener(this,null);
        PspDiagnostics.trace(this).delete();PspDiagnostics.phase(this,"Player activity created");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setVolumeControlStream(AudioManager.STREAM_MUSIC);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        directPreferred=analogPrefs.getBoolean("direct_video",true);
        showStats=analogPrefs.getBoolean("show_performance",false);
        videoView=new TextureView(this);videoView.setOpaque(true);videoView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        videoView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){
                texture.setDefaultBufferSize(480*actualScale,272*actualScale);replaceSurface(new Surface(texture));
            }
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int w,int h){texture.setDefaultBufferSize(480*actualScale,272*actualScale);}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){replaceSurface(null);return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture texture){}
        });
        root.addView(videoView,new FrameLayout.LayoutParams(1,1));
        view=new PadView();root.addView(view,new FrameLayout.LayoutParams(-1,-1));
        performanceOverlay=PerformanceTelemetry.attach(this,root);
        PerformanceTelemetry.display(performanceOverlay,showStats,telemetry.overlay());
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(15);status.setGravity(Gravity.CENTER);
        status.setText("Preparing PSP game…");status.setBackgroundColor(0xbb101820);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);status.setPadding(dp(20),dp(12),dp(20),dp(12));root.addView(status,sp);
        menu=UniversalPlayerChrome.attachMenu(this,root,v->showMenu());
        setContentView(root);immersive();requestCadence();
        new Thread(()->{synchronized(SESSION){runGame(uri,name);}},"psp-emulation").start();
    }
    private void requestCadence(){cadence.request(60);displayHz=Math.round(cadence.actualHz());}
    private void replaceSurface(Surface next){
        synchronized(surfaceLock){if(videoSurface!=null)videoSurface.release();videoSurface=next;surfaceGeneration++;}
    }
    private int syncSurface(int seen){
        synchronized(surfaceLock){
            if(seen!=surfaceGeneration){nativeSurface(actualMode==2&&directPreferred?videoSurface:null);return surfaceGeneration;}
            return seen;
        }
    }
    private void updateVideoBounds(){
        if(view==null||videoView==null||view.getWidth()==0||view.getHeight()==0)return;
        RectF r=view.controls.get(0).box();FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)videoView.getLayoutParams();
        int w=Math.max(1,Math.round(r.width())),h=Math.max(1,Math.round(r.height())),x=Math.round(r.left),y=Math.round(r.top);
        if(lp.width!=w||lp.height!=h||lp.leftMargin!=x||lp.topMargin!=y){lp.width=w;lp.height=h;lp.leftMargin=x;lp.topMargin=y;videoView.setLayoutParams(lp);}
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894);}
    private void updateStatus(String text){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){status.setText(text);status.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);}});}
    private void fail(String message){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle("PSP could not start").setMessage(message).setPositiveButton("Back to library",(d,w)->finish()).setOnCancelListener(d->finish()).show();});}
    private static void mkdir(File f)throws IOException{if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Cannot create storage directory");}
    private void copyAssets(String asset,File dest)throws IOException{
        if(stopping)throw new InterruptedIOException();
        String[] children=getAssets().list(asset);
        if(children!=null&&children.length>0){
            mkdir(dest);for(String child:children)copyAssets(asset+"/"+child,new File(dest,child));return;
        }
        try(InputStream in=getAssets().open(asset);OutputStream out=new FileOutputStream(dest)){
            byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(stopping)throw new InterruptedIOException();out.write(b,0,n);}
        }
    }
    private File systemDirectory()throws IOException{
        File root=new File(getFilesDir(),"psp-native/system-v1.19.3");mkdir(root);
        File marker=new File(root,".complete");
        if(!marker.isFile()){
            copyAssets("psp-system/PPSSPP",new File(root,"PPSSPP"));
            try(FileOutputStream out=new FileOutputStream(marker)){out.write(1);}
        }
        return root;
    }
    private File stageGame(Uri uri,String name)throws IOException{
        File folder=new File(getCacheDir(),"psp-session");mkdir(folder);
        File[] old=folder.listFiles();if(old!=null)for(File f:old)if(f.isFile())f.delete();
        File file=new File(folder,"game."+PspFormat.extension(name));
        boolean ok=false;
        try{
            try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(file)){
                if(in==null)throw new IOException("Game file unavailable. Import it again.");
                long total=0;byte[] b=new byte[256*1024];int n;long next=32*1024*1024;
                while((n=in.read(b))!=-1){
                    if(stopping)throw new InterruptedIOException();
                    if(n==0)continue;total+=n;
                    if(total>IMAGE_LIMIT)throw new IOException("PSP game exceeds the 4 GiB staging limit");
                    out.write(b,0,n);
                    if(total>=next){updateStatus("Preparing game · "+(total/1024/1024)+" MiB");next=total+32*1024*1024;}
                }
                if(total==0)throw new IOException("Empty game");
            }
            try(InputStream in=new FileInputStream(file)){PspFormat.validate(name,in);}
            if(PspFormat.extension(name).equals("iso"))IsoDiscIdentity.require(()->new FileInputStream(file),IsoDiscIdentity.Kind.PSP);
            ok=true;return file;
        }finally{if(!ok)file.delete();}
    }
    private void runGame(Uri uri,String name){
        File staged=null;PspAudioOutput audio=null;boolean opened=false,sessionMarked=false,clean=false;
        SharedPreferences recovery=getSharedPreferences("psp_recovery_v1",MODE_PRIVATE);
        int mode=requestedMode,scale=requestedScale;
        if(recovery.getBoolean("active",false)&&gameKey.equals(recovery.getString("game",""))&&requestedMode==recovery.getInt("requested",-1)&&requestedScale==recovery.getInt("requestedScale",1)){
            // If high resolution caused an interrupted session, try native
            // resolution before falling back to a different emulation backend.
            if(recovery.getInt("effectiveScale",1)>1)scale=1;
            else{scale=1;mode=Math.max(0,Math.min(mode,recovery.getInt("effective",mode)-1));}
        }
        if(mode==3&&android.os.Build.VERSION.SDK_INT<24)mode=2;
        if(mode!=2)scale=1;
        try{
            if(stopping)return;
            PspDiagnostics.phase(this,"Loading native JNI bridge");System.loadLibrary("openemu_psp_bridge");
            PspDiagnostics.phase(this,"Preparing packaged system assets");
            File system=systemDirectory(),saves=new File(getFilesDir(),"psp-native/memstick");mkdir(saves);
            PspDiagnostics.phase(this,"Staging game image");staged=stageGame(uri,name);if(stopping)return;
            updateStatus("Starting PSP core…");
            String library=new File(getApplicationInfo().nativeLibraryDir,"libppsspp_libretro.so").getAbsolutePath();
            if(!recovery.edit().putBoolean("active",true).putString("game",gameKey).putInt("requested",requestedMode).putInt("effective",mode).putInt("requestedScale",requestedScale).putInt("effectiveScale",scale).commit())throw new IOException("Cannot record PSP startup");
            sessionMarked=true;
            PspDiagnostics.phase(this,"Starting native PPSSPP core · "+modeName(mode)+" · "+scale+"x · frame skip "+skip);
            updateStatus("Starting "+modeName(mode)+" · "+scale+"x…");
            Surface initial=null;int initialGeneration=-1;
            if(mode==3){
                for(int attempt=0;attempt<80&&!stopping;attempt++){
                    synchronized(surfaceLock){if(videoSurface!=null&&videoSurface.isValid()){initial=videoSurface;initialGeneration=surfaceGeneration;break;}}
                    Thread.sleep(25);
                }
                if(stopping)return;
            }
            int result=nativeOpen(library,system.getAbsolutePath(),saves.getAbsolutePath(),staged.getAbsolutePath(),PspDiagnostics.trace(this).getAbsolutePath(),mode,skip,scale,initial);
            if(result!=0)throw new IOException("Native PSP initialization failed ("+result+")"+(mode==3?". Reopen to recover with OpenGL.":""));
            opened=true;actualMode=nativeMode();actualScale=nativeScale();recovery.edit().putInt("effective",actualMode).putInt("effectiveScale",actualScale).commit();
            runOnUiThread(()->{if(videoView!=null&&videoView.isAvailable()){SurfaceTexture st=videoView.getSurfaceTexture();if(st!=null)st.setDefaultBufferSize(480*actualScale,272*actualScale);}});
            PspDiagnostics.phase(this,"Native load accepted · "+modeName(actualMode)+" · "+actualScale+"x");
            audio=new PspAudioOutput();sessionAudio=audio;
            int[] pixels=new int[480*272];short[] pcm=new short[16384];
            long lastGuest=nativeGuestTime();telemetry.pause(System.nanoTime());
            ready=true;updateStatus("");boolean first=true;
            if(actualMode!=requestedMode||actualScale!=requestedScale)runOnUiThread(()->Toast.makeText(this,"PSP fallback: "+modeName(actualMode)+" · "+actualScale+"x",Toast.LENGTH_LONG).show());
            int seenSurface=-1;
            while(!stopping){
                if(actualMode==3){
                    synchronized(surfaceLock){if(initialGeneration!=surfaceGeneration&&!stopping)throw new IOException("Vulkan surface changed. Reopen the game to recover with OpenGL.");}
                }else seenSurface=syncSurface(seenSurface);
                if(!PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping)){
                    audio.active(false);
                    Thread.sleep(25);telemetry.pause(System.nanoTime());lastGuest=nativeGuestTime();continue;
                }
                audio.active(!muted);
                int analog=PspAnalogInput.select(touchStick,padAnalog);
                if(first)PspDiagnostics.phase(this,"Entering first emulated frame");
                long callStart=System.nanoTime();telemetry.sampleInput(callStart);
                int resultFrame=nativeFrame(digitalInput.nextFrame(),(short)(analog>>>16),(short)analog,pixels,pcm);
                if(resultFrame<0)throw new IOException("PSP core stopped ("+resultFrame+")"+(actualMode==3?". Reopen to recover with OpenGL.":""));
                int count=resultFrame&65535;boolean fresh=(resultFrame&65536)!=0;
                if(first){first=false;PspDiagnostics.phase(this,"Running · "+modeName(actualMode));}
                if(fresh){
                    boolean direct=(resultFrame&131072)!=0;
                    if(!direct){synchronized(frameLock){bitmap.setPixels(pixels,0,480,0,0,480,272);}}
                    boolean changed=directVideo!=direct;directVideo=direct;
                    if(changed||!direct)view.postInvalidateOnAnimation();
                    telemetry.output();
                }
                if(count>0&&!muted&&PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping))audio.offer(pcm,count);
                long guest=nativeGuestTime();
                long now=System.nanoTime();
                telemetry.step(Math.max(0,guest-lastGuest)*1000,now-callStart);
                if(telemetry.due(now)){
                String backend=(directVideo?(actualMode==3?"Vulkan direct":"GPU direct"):modeName(actualMode))+" "+actualScale+"x · "+displayHz+" Hz (display request)";
                if(telemetry.update(now,backend,muted?"Audio muted":audio.stats())&&showStats)
                    runOnUiThread(()->{if(!isDestroyed()&&showStats&&!view.editing)PerformanceTelemetry.display(performanceOverlay,true,telemetry.overlay());});
                }
                // The native guest clock is the only speed limiter. Do not
                // pace by video callback count; the render thread can finish
                // before the CPU's paced slice. Yield briefly on no progress.
                if(guest==0)Thread.sleep(8);
                else if(guest==lastGuest&&!fresh)Thread.sleep(1);
                lastGuest=guest;
            }
            clean=true;
        }catch(Exception|LinkageError e){if(!stopping){PspDiagnostics.phase(this,"Player error: "+android.util.Log.getStackTraceString(e));fail(e.getMessage()==null?"Native PSP error":e.getMessage());}}
        finally{
            ready=false;
            sessionAudio=null;if(audio!=null)audio.close();
            if(opened)nativeClose();
            if(sessionMarked&&clean)recovery.edit().putBoolean("active",false).commit();
            if(stopping)PspDiagnostics.phase(this,"Player closed normally");
            if(staged!=null)staged.delete();
        }
    }
    private void finishEditor(LayoutProfile.Scope scope){
        if(view==null||!view.editing)return;
        view.endEdit(scope);
        if(editorBar!=null){((FrameLayout)view.getParent()).removeView(editorBar);editorBar=null;}
        menu.setVisibility(View.VISIBLE);
        paused=pausedBeforeEdit;PerformanceTelemetry.display(performanceOverlay,showStats,telemetry.overlay());immersive();
    }
    private void showMenu(){
        if(view==null){finish();return;}
        if(view.editing)return;
        if(activePlayerMenu!=null||isFinishing())return;
        final boolean wasPaused=paused;
        PlayerMenuModel.State state=new PlayerMenuModel.State(true,ready,wasPaused,hideControls,muted,showStats,true,true,1,actualMode,directPreferred);
        paused=true;silenceAudio();clearInput();
        activePlayerMenu=UniversalPlayerChrome.menu(this,title,"PSP",state,action->{
            activePlayerMenu=null;if(stopping||isFinishing())return;
            paused=PlayerMenuModel.restorePaused(wasPaused,action);
            switch(action){
                case RESUME:case PAUSE:case CANCEL:break;
                case EDIT:
                    pausedBeforeEdit=wasPaused;paused=true;view.beginEdit();menu.setVisibility(View.GONE);PerformanceTelemetry.display(performanceOverlay,false,"");
                    editorBar=LayoutEditorChrome.attach(this,(FrameLayout)view.getParent(),new LayoutEditorChrome.Target(){
                        public String[] names(){return view.elementNames();}
                        public void select(int i){view.selectElement(i);}
                        public void resize(float factor){view.resizeSelected(factor);}
                        public void maximizeVideo(){view.maximizeVideo();}
                        public void nudge(int dx,int dy){view.nudge(dx,dy);}
                        public ControlTuning tuning(){return view.tuning;}
                        public void tuning(ControlTuning value){view.applyTuning(value);}
                        public boolean preview(){return view.preview;}
                        public void preview(boolean enabled){view.preview=enabled;view.invalidate();}
                        public void align(int axis,int alignment){view.alignSelected(axis,alignment);}
                        public int grid(){return view.grid;}
                        public void grid(int divisions){view.gesture.finish();view.grid=LayoutEditModel.grid(divisions);view.invalidate();}
                        public void undo(){view.undoLayout(false);}
                        public void redo(){view.undoLayout(true);}
                        public void reset(){view.resetLayout();}
                        public boolean gameProfileAvailable(){return view.store().supportsGame();}
                        public boolean customLayout(){return view.store().hasOverride();}
                        public void finish(LayoutProfile.Scope scope){finishEditor(scope);}
                    });break;
                case SETTINGS:paused=true;showAnalogSettings(wasPaused);break;
                case TOUCH:hideControls=!hideControls;clearInput();view.invalidateGeometry();break;

                case AUDIO:muted=!muted;if(muted)silenceAudio();break;
                case STATS:
                    showStats=!showStats;getSharedPreferences("psp_layout_v1",MODE_PRIVATE).edit().putBoolean("show_performance",showStats).apply();
                    PerformanceTelemetry.display(performanceOverlay,showStats,telemetry.overlay());break;
                case VIDEO:
                    directPreferred=!directPreferred;
                    getSharedPreferences("psp_layout_v1",MODE_PRIVATE).edit().putBoolean("direct_video",directPreferred).apply();
                    synchronized(surfaceLock){surfaceGeneration++;}break;
                case REPORT:{
                    paused=true;AlertDialog report=PerformanceTelemetry.reportDialog(this,telemetry.report());
                    report.setOnDismissListener(d->{paused=wasPaused;immersive();});report.show();break;
                }
                case EXIT:finish();break;
                default:break;
            }
            immersive();
        });
        activePlayerMenu.show();
    }
    private SeekBar deadZoneControl(LinearLayout form,String label,int value,int max){
        TextView text=new TextView(this);text.setTextColor(Color.WHITE);text.setTextSize(15);
        text.setText(label+" · "+value+"%");form.addView(text);
        SeekBar slider=new SeekBar(this);slider.setMax(max);slider.setProgress(value);form.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){text.setText(label+" · "+n+"%");}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });return slider;
    }
    private void showAnalogSettings(boolean wasPaused){
        LinearLayout form=SettingsUi.form(this);
        SettingsUi.section(form,"Analog response");
        TextView detail=ProductUi.text(this,"",13,DesignTokens.SECONDARY,false);
        detail.setText("Adjust the central dead zone. Precision mode gives finer control at small deflections. Full stick travel is always available.");
        form.addView(detail);
        SeekBar touch=deadZoneControl(form,"Touch dead zone",touchDead,35);
        SeekBar pad=deadZoneControl(form,"Controller dead zone",padDead,40);
        Switch fine=new Switch(this);fine.setText("Precision response");fine.setTextColor(Color.WHITE);fine.setChecked(precision);form.addView(fine);
        SettingsUi.section(form,"Touch appearance");
        TextView opacityLabel=ProductUi.text(this,"Control opacity · "+controlOpacity+"%",15,DesignTokens.TEXT,true);form.addView(opacityLabel);
        SeekBar opacity=new SeekBar(this);opacity.setMax(55);opacity.setProgress(controlOpacity-45);opacity.setContentDescription("Control opacity");form.addView(opacity,new LinearLayout.LayoutParams(-1,dp(48)));
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int n,boolean user){opacityLabel.setText("Control opacity · "+(45+n)+"%");}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        Switch vibration=new Switch(this);vibration.setText("Haptic feedback");vibration.setTextColor(DesignTokens.TEXT);vibration.setChecked(haptics);vibration.setMinHeight(dp(48));form.addView(vibration);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Controls & appearance").setView(SettingsUi.scroll(form))
            .setNeutralButton("Reset defaults",(x,y)->{applyAnalog(8,15,false);applyOpacity(65);applyHaptics(true);})
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Apply",(x,y)->{applyAnalog(touch.getProgress(),pad.getProgress(),fine.isChecked());applyOpacity(45+opacity.getProgress());applyHaptics(vibration.isChecked());}).create();
        d.setOnDismissListener(x->{paused=wasPaused;immersive();});d.show();
    }
    private void applyHaptics(boolean enabled){haptics=enabled;getSharedPreferences("psp_layout_v1",MODE_PRIVATE).edit().putBoolean("control_haptics",enabled).apply();}
    private void applyOpacity(int value){controlOpacity=Math.max(45,Math.min(100,value));getSharedPreferences("psp_layout_v1",MODE_PRIVATE).edit().putInt("control_opacity",controlOpacity).apply();if(view!=null)view.invalidate();}
    private void applyAnalog(int touch,int pad,boolean fine){
        touchDead=touch;padDead=pad;precision=fine;clearInput();
        getSharedPreferences("psp_layout_v1",MODE_PRIVATE).edit().putInt("analog_touch_dead",touch).putInt("analog_pad_dead",pad).putBoolean("analog_precision",fine).apply();
    }
    private void silenceAudio(){PspAudioOutput output=sessionAudio;if(output!=null)output.active(false);}
    private void clearInput(){
        touchMask=physicalMask=padAnalog=0;touchStick=0;digitalInput.reset();
        heldKeys.clear();padSticks.clear();padHats.clear();if(view!=null)view.clear();
    }
    public void onInputDeviceAdded(int id){}
    public void onInputDeviceChanged(int id){onInputDeviceRemoved(id);}
    public void onInputDeviceRemoved(int id){
        java.util.Iterator<Long> keys=heldKeys.keySet().iterator();while(keys.hasNext())if((int)(keys.next()>>>32)==id)keys.remove();
        padSticks.remove(id);padHats.remove(id);publishPhysical();digitalInput.resetTo(PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping)?touchMask|physicalMask:0);if(view!=null)view.invalidate();
    }
    @Override protected void onResume(){super.onResume();requestCadence();foreground=true;immersive();}
    @Override protected void onPause(){foreground=false;silenceAudio();clearInput();cadence.restore();super.onPause();}
    @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);focused=has;if(!has){silenceAudio();clearInput();}else immersive();}
    @Override protected void onDestroy(){stopping=true;silenceAudio();cadence.restore();replaceSurface(null);if(inputManager!=null)inputManager.unregisterInputDeviceListener(this);clearInput();super.onDestroy();}
    @Override public void onBackPressed(){if(view!=null&&view.editing)finishEditor(LayoutProfile.Scope.CANCEL);else showMenu();}
    private static int button(int key){
        switch(key){
            case KeyEvent.KEYCODE_BUTTON_A:return 2; // Cross
            case KeyEvent.KEYCODE_BUTTON_B:return 1; // Circle
            case KeyEvent.KEYCODE_BUTTON_X:return 2048;
            case KeyEvent.KEYCODE_BUTTON_Y:return 1024;
            case KeyEvent.KEYCODE_BUTTON_L1:return 256;
            case KeyEvent.KEYCODE_BUTTON_R1:return 512;
            case KeyEvent.KEYCODE_BUTTON_SELECT:return 4;
            case KeyEvent.KEYCODE_BUTTON_START:return 8;
            case KeyEvent.KEYCODE_DPAD_RIGHT:return 16;
            case KeyEvent.KEYCODE_DPAD_LEFT:return 32;
            case KeyEvent.KEYCODE_DPAD_UP:return 64;
            case KeyEvent.KEYCODE_DPAD_DOWN:return 128;
            default:return 0;
        }
    }
    private void publishDigital(){if(PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping))digitalInput.update(touchMask|physicalMask);else digitalInput.reset();}
    private void publishPhysical(){
        int oldMask=physicalMask,oldAnalog=padAnalog;
        int mask=0;for(int bit:padHats.values())mask|=bit;for(int bit:heldKeys.values())mask|=bit;physicalMask=mask;
        int analog=0;for(int value:padSticks.values())if(value!=0)analog=value;padAnalog=analog;
        if(oldMask!=mask||oldAnalog!=analog){telemetry.input();publishDigital();if(view!=null)view.invalidate();}
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int bit=button(e.getKeyCode());
        if(bit!=0&&PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping)){
            long k=((long)e.getDeviceId()<<32)|(e.getKeyCode()&0xffffffffL);
            if(e.getAction()==KeyEvent.ACTION_DOWN)heldKeys.put(k,bit);
            else if(e.getAction()==KeyEvent.ACTION_UP)heldKeys.remove(k);
            publishPhysical();return true;
        }
        return super.dispatchKeyEvent(e);
    }
    private static InputDevice.MotionRange range(MotionEvent e,int axis){
        InputDevice device=e.getDevice();if(device==null)return null;
        InputDevice.MotionRange r=device.getMotionRange(axis,e.getSource());
        return r==null?device.getMotionRange(axis):r;
    }
    private static float normalized(MotionEvent e,int axis){
        InputDevice.MotionRange r=range(e,axis);return r==null?0:PspAnalogInput.axis(e.getAxisValue(axis),r.getMin(),r.getMax());
    }
    private static float flat(MotionEvent e,int axis){
        InputDevice.MotionRange r=range(e,axis);
        if(r==null||r.getMin()>=0||r.getMax()<=0)return 0;
        return PspAnalogInput.clamp(r.getFlat()/Math.min(-r.getMin(),r.getMax()),0,.7f);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping)&&e.isFromSource(InputDevice.SOURCE_JOYSTICK)&&e.getActionMasked()==MotionEvent.ACTION_MOVE){
            float dead=Math.max(padDead/100f,Math.max(flat(e,MotionEvent.AXIS_X),flat(e,MotionEvent.AXIS_Y)));
            int value=PspAnalogInput.radial(normalized(e,MotionEvent.AXIS_X),normalized(e,MotionEvent.AXIS_Y),dead,precision);
            int id=e.getDeviceId();padSticks.remove(id);padSticks.put(id,value);
            float hx=normalized(e,MotionEvent.AXIS_HAT_X),hy=normalized(e,MotionEvent.AXIS_HAT_Y);
            padHats.put(id,(hx>.5f?16:hx<-.5f?32:0)|(hy>.5f?128:hy<-.5f?64:0));
            publishPhysical();if(view!=null)view.invalidate();return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private final class PadView extends View {
        static final int SCREEN=-1,DPAD=-2,STICK=-3;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG),pixel=new Paint(Paint.FILTER_BITMAP_FLAG);
        final ArrayList<Control> controls=new ArrayList<>();
        final PspAnalogInput.Touch analogTouch=new PspAnalogInput.Touch();
        boolean editing,custom,preview;ControlTuning tuning=ControlTuning.DEFAULT;Control selected;String before;
        PspSeparatedLayout.Rect[] separated;int geometryW,geometryH;boolean geometryHidden;
        final android.content.SharedPreferences prefs=getSharedPreferences("psp_layout_v1",MODE_PRIVATE);
        LayoutProfileStore store(){return new LayoutProfileStore(prefs,new LayoutProfile("psp",gameKey,true),"separated_");}
        int grid=store().grid();
        final ControlFeedback feedback=new ControlFeedback();
        final TouchHaptics touchHaptics=new TouchHaptics();
        final SmartTouch smartTouch=new SmartTouch();
        SmartTouch.Target[] cachedTargets;
        PlayerZones cachedTouchZones;
        RectF cachedStickBox;
        void clearTouchGeometry(){cachedTargets=null;cachedTouchZones=null;cachedStickBox=null;}
        void prepareTouchGeometry(){
            if(cachedTargets!=null)return;
            PspSeparatedLayout.Rect[] boxes=touchBoxes();
            cachedTouchZones=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent);
            cachedTargets=new SmartTouch.Target[controls.size()-1];
            for(int k=1;k<controls.size();k++){
                PspSeparatedLayout.Rect b=boxes[k];int id=controls.get(k).id;
                cachedTargets[k-1]=new SmartTouch.Target(id,b);
                if(id==STICK)cachedStickBox=new RectF(b.left,b.top,b.right,b.bottom);
            }
        }
        final LayoutEditModel.History history=new LayoutEditModel.History();
        final LayoutGesture gesture=new LayoutGesture(new LayoutGesture.Target(){
            public boolean select(float x,float y){Control item=hit(x,y,true);if(item==null)return false;selected=item;invalidate();return true;}
            public float centerX(){return selected.box().centerX();}
            public float centerY(){return selected.box().centerY();}
            public void move(float x,float y){moveSelected(x,y,true);}
            public void resize(float factor){resizeRaw(factor);}
            public String snapshot(){return draft();}
            public void commit(String old){history.commit(old,draft());}
        });
        final class Control {
            final int id,index;final String label;final float ratio;float x,y,size;
            Control(int id,String label,float ratio,float x,float y,float size){this.id=id;this.index=controls.size();this.label=label;this.ratio=ratio;this.x=x;this.y=y;this.size=size;}
            RectF box(){
                if(!editing&&(!custom||hideControls&&id==SCREEN)){PspSeparatedLayout.Rect r=geometry(hideControls)[index];return new RectF(r.left,r.top,r.right,r.bottom);}
                PspSeparatedLayout.Rect r=project(new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent));
                return new RectF(r.left,r.top,r.right,r.bottom);
            }
            PspSeparatedLayout.Rect project(PlayerZones zones){
                float w=zones.width,h=zones.height,fit=Math.min(w,h*ratio);
                float cw=id==SCREEN?fit*size:Math.min(fit,Math.min(w,h)*size),ch=cw/ratio;
                float cx=Math.max(cw/2,Math.min(w-cw/2,x*w)),cy=Math.max(ch/2,Math.min(h-ch/2,y*h));
                return id==SCREEN?PlayerZones.fit(zones.center,ratio,cw):PlayerZones.constrain(zones.side(id==DPAD||id==STICK||id==256||id==4),ratio,cw,cx,cy);
            }
        }
        PadView(){super(PspPlayerActivity.this);setFocusable(true);reloadLayout();}
        PspSeparatedLayout.Rect[] geometry(boolean hidden){
            int w=getWidth(),h=getHeight();
            if(separated==null||w!=geometryW||h!=geometryH||hidden!=geometryHidden){geometryW=w;geometryH=h;geometryHidden=hidden;separated=PspSeparatedLayout.calculate(w,h,dp(56),hidden,tuning.railPercent);}
            return separated;
        }
        void invalidateGeometry(){clearTouchGeometry();separated=null;updateVideoBounds();invalidate();}
        void reloadLayout(){clearTouchGeometry();defaults();tuning=store().tuning();String data=store().load();custom=data!=null&&!data.isEmpty();decode(data);separated=null;}
        void seedSeparated(){
            if(getWidth()<=0||getHeight()<=0)return;
            PspSeparatedLayout.Rect[] rects=geometry(false);
            for(Control c:controls){PspSeparatedLayout.Rect r=rects[c.index];c.x=r.cx()/getWidth();c.y=r.cy()/getHeight();float base=c.id==SCREEN?Math.min(getWidth(),getHeight()*c.ratio):Math.min(getWidth(),getHeight());c.size=r.width()/Math.max(1,base);}
        }
        void add(int id,String label,float ratio,float x,float y,float size){controls.add(new Control(id,label,ratio,x,y,size));}
        void defaults(){
            controls.clear();add(SCREEN,"Screen",480f/272,.5f,.5f,1);
            add(DPAD,"D-pad",1,.10f,.49f,.31f);add(STICK,"Analog",1,.10f,.84f,.24f);
            add(1024,"△",1,.88f,.34f,.13f);add(2048,"□",1,.80f,.50f,.13f);add(1,"○",1,.96f,.50f,.13f);add(2,"×",1,.88f,.66f,.13f);
            add(256,"L",2.5f,.12f,.10f,.25f);add(512,"R",2.5f,.88f,.10f,.25f);
            add(4,"SELECT",2.6f,.40f,.95f,.20f);add(8,"START",2.6f,.60f,.95f,.20f);
        }
        String encode(){StringBuilder s=new StringBuilder();for(Control c:controls)s.append(c.x).append(',').append(c.y).append(',').append(c.size).append(';');return s.toString();}
        void decode(String data){
            if(data==null||data.isEmpty())return;
            try{
                String[] rows=data.split(";");if(rows.length!=controls.size())throw new IllegalArgumentException();
                for(int i=0;i<rows.length;i++){
                    String[] a=rows[i].split(",");if(a.length!=3)throw new IllegalArgumentException();
                    float x=Float.parseFloat(a[0]),y=Float.parseFloat(a[1]),s=Float.parseFloat(a[2]);
                    if(Float.isNaN(x)||Float.isNaN(y)||Float.isNaN(s)||Float.isInfinite(x)||Float.isInfinite(y)||Float.isInfinite(s))throw new IllegalArgumentException();
                    Control c=controls.get(i);c.x=Math.max(0,Math.min(1,x));c.y=Math.max(0,Math.min(1,y));c.size=Math.max(.08f,Math.min(c.id==SCREEN?1:.65f,s));
                }
            }catch(RuntimeException ignored){defaults();}
        }
        void beginEdit(){if(!custom)seedSeparated();before=encode();history.clear();editing=true;selected=controls.get(0);clear();updateVideoBounds();
            Toast.makeText(PspPlayerActivity.this,"Drag or pinch. Swipe the toolbar for grid, alignment, undo and reset.",Toast.LENGTH_LONG).show();}
        void endEdit(LayoutProfile.Scope scope){
            gesture.finish();LayoutProfileStore source=store();source.save(scope,encode(),grid,tuning);
            reloadLayout();grid=source.grid();
            editing=false;preview=false;selected=null;before=null;history.clear();invalidateGeometry();
        }
        String[] elementNames(){String[] names=new String[controls.size()];for(int i=0;i<names.length;i++)names[i]=controls.get(i).label;return names;}
        void selectElement(int i){if(editing&&i>=0&&i<controls.size()){gesture.finish();selected=controls.get(i);invalidate();}}
        void moveSelected(float x,float y,boolean useSnap){
            if(selected==null||selected.id==SCREEN)return;RectF r=selected.box();
            PlayerZones z=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent);
            PspSeparatedLayout.Rect placed=PlayerZones.constrain(z.side(selected.id==DPAD||selected.id==STICK||selected.id==256||selected.id==4),selected.ratio,r.width(),LayoutEditModel.position(x,z.width,r.width(),useSnap?grid:0),LayoutEditModel.position(y,z.height,r.height(),useSnap?grid:0));
            selected.x=placed.cx()/z.width;selected.y=placed.cy()/z.height;
            updateVideoBounds();invalidate();
        }
        String draft(){return ControlTuning.snapshot(encode(),tuning);}
        void reflow(ControlTuning value){
            PlayerZones from=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent),to=new PlayerZones(getWidth(),getHeight(),dp(56),value.railPercent);
            if(value.railPercent!=tuning.railPercent){
                for(Control item:controls){
                    RectF b=item.box();
                    if(item.id==SCREEN){
                        float before=from.videoCapacity(item.ratio,false),after=to.videoCapacity(item.ratio,false);
                        item.size=Math.min(1,b.width()/Math.max(.001f,before)*after/Math.min(to.width,to.height*item.ratio));
                    }else{
                        boolean left=item.id==DPAD||item.id==STICK||item.id==256||item.id==4;
                        PspSeparatedLayout.Rect r=PlayerZones.reflow(new PspSeparatedLayout.Rect(b.centerX(),b.centerY(),b.width(),b.height()),from.side(left),to.side(left),item.ratio);
                        item.x=r.cx()/to.width;item.y=r.cy()/to.height;item.size=r.width()/Math.min(to.width,to.height);
                    }
                }
            }
            tuning=value;separated=null;
        }
        void maximizeVideo(){if(!editing)return;gesture.finish();String old=draft();selected=controls.get(0);resizeRaw(100f);history.commit(old,draft());invalidate();}
        void applyTuning(ControlTuning value){if(!editing)return;gesture.finish();String old=draft();reflow(value);history.commit(old,draft());invalidateGeometry();}
        void nudge(int dx,int dy){if(!editing||selected==null||selected.id==SCREEN)return;gesture.finish();String old=draft();RectF b=selected.box();float density=getResources().getDisplayMetrics().density;moveSelected(b.centerX()+dx*density,b.centerY()+dy*density,false);history.commit(old,draft());}
        void resizeRaw(float factor){
            if(selected==null||Float.isNaN(factor)||Float.isInfinite(factor)||factor<=0)return;PlayerZones z=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent);RectF b=selected.box();
            boolean display=selected.id==SCREEN;
            if(display&&factor>1){
                final PlayerZones original=z;
                int rail=PlayerZones.railForVideo(z.width,z.height,z.pause,tuning.railPercent,selected.ratio,false,b.width()*factor,candidate->{
                    for(Control item:controls)if(item.id!=SCREEN){
                        PspSeparatedLayout.Rect before=item.project(original),after=item.project(candidate);
                        if(!PlayerZones.sameControl(before,after))return false;
                        boolean left=item.id==DPAD||item.id==STICK||item.id==256||item.id==4;
                        float reach=SmartTouch.maximumReach(new SmartTouch.Target(item.id,before),tuning,getResources().getDisplayMetrics().density);
                        if(!PlayerZones.preservesTouchSpace(original,candidate,before,left,reach))return false;
                        if(item.id==DPAD&&tuning.floatingDpad||item.id==STICK&&tuning.floatingStick)return false;
                    }
                    return true;
                });
                if(rail!=tuning.railPercent){tuning=tuning.withRail(rail);clearTouchGeometry();separated=null;z=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent);}
            }
            PspSeparatedLayout.Rect lane=display?z.center:z.side(selected.id==DPAD||selected.id==STICK||selected.id==256||selected.id==4);
            float base=display?Math.min(z.width,z.height*selected.ratio):Math.min(z.width,z.height);
            selected.size=PlayerZones.resizedWidth(lane,selected.ratio,b.width(),factor,base,.08f,display?1:.65f)/base;
            if(display){updateVideoBounds();invalidate();}else moveSelected(b.centerX(),b.centerY(),false);
        }
        void resizeSelected(float factor){if(editing&&selected!=null){gesture.finish();String old=draft();resizeRaw(factor);history.commit(old,draft());}}
        void alignSelected(int axis,int alignment){
            if(!editing||selected==null)return;gesture.finish();String old=draft();RectF r=selected.box();
            if(selected.id==SCREEN)return;PlayerZones z=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent);
            PspSeparatedLayout.Rect lane=z.side(selected.id==DPAD||selected.id==STICK||selected.id==256||selected.id==4);
            moveSelected(axis==1?r.centerX():lane.left+LayoutEditModel.align(alignment,lane.width(),r.width()),axis==0?r.centerY():lane.top+LayoutEditModel.align(alignment,lane.height(),r.height()),false);
            history.commit(old,draft());
        }
        void resetLayout(){if(!editing)return;gesture.finish();String old=draft();defaults();seedSeparated();selected=controls.get(0);history.commit(old,draft());updateVideoBounds();invalidate();}
        void undoLayout(boolean redo){if(!editing)return;gesture.finish();int id=selected==null?SCREEN:selected.id;String data=redo?history.redo(draft()):history.undo(draft());tuning=ControlTuning.options(data);separated=null;defaults();decode(ControlTuning.geometry(data));selected=controls.get(0);for(Control item:controls)if(item.id==id)selected=item;updateVideoBounds();invalidate();}
        void clear(){clearTouchGeometry();gesture.finish();touchHaptics.reset();smartTouch.clear();feedback.clear();analogTouch.clear();touchMask=0;touchStick=0;digitalInput.resetTo(PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping)?physicalMask:0);invalidate();}
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){super.onSizeChanged(w,h,oldW,oldH);clear();separated=null;post(()->updateVideoBounds());}
        Control stickControl(){for(Control c:controls)if(c.id==STICK)return c;return null;}
        float stickTravel(RectF r){return Math.max(1,r.width()*.34f);}
        PspSeparatedLayout.Rect[] touchBoxes(){
            if(!custom)return geometry(false);
            PspSeparatedLayout.Rect[] boxes=new PspSeparatedLayout.Rect[controls.size()];
            for(Control item:controls){RectF r=item.box();boxes[item.index]=new PspSeparatedLayout.Rect(r.centerX(),r.centerY(),r.width(),r.height());}
            return boxes;
        }
        Control touchHit(PspSeparatedLayout.Rect[] boxes,float x,float y){
            PlayerZones z=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent);
            if(y<z.top||y>z.height-z.gap||x<z.gap||x>z.width-z.gap||(x>z.left.right&&x<z.right.left))return null;
            int index=PspTouchTargets.pick(boxes,x,y,dp(tuning.hitDp),true,getWidth(),getHeight(),dp(56));
            return index<0?null:controls.get(index);
        }
        void drawStick(Canvas c,RectF r){
            float cx=r.centerX(),cy=r.centerY(),radius=r.width()/2,knob=radius*.32f,travel=stickTravel(r);
            int value=editing?0:PspAnalogInput.select(touchStick,padAnalog);
            boolean held=!editing&&(PspAnalogInput.active(touchStick)||value!=0);
            paint.setStyle(Paint.Style.FILL);paint.setColor(ControlAppearance.alpha(DesignTokens.BACKGROUND,editing?85:controlOpacity));c.drawCircle(cx,cy,radius,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(dp(1),radius*.055f));paint.setColor(ControlAppearance.stroke(held,editing?85:controlOpacity));c.drawCircle(cx,cy,radius-paint.getStrokeWidth()/2,paint);
            paint.setStrokeWidth(dp(1));paint.setColor(0x457a8aa0);c.drawCircle(cx,cy,travel,paint);
            float x=cx+PspAnalogInput.x(value)*travel,y=cy+PspAnalogInput.y(value)*travel;
            paint.setStyle(Paint.Style.FILL);paint.setColor(0x90202936);c.drawCircle(x,y+dp(1),knob+dp(1),paint);
            paint.setColor(ControlAppearance.alpha(held?DesignTokens.ACCENT:DesignTokens.SECONDARY,held?95:Math.max(60,controlOpacity)));c.drawCircle(x,y,knob,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(dp(1),knob*.10f));paint.setColor(0xbde2e8f0);c.drawCircle(x,y,knob-paint.getStrokeWidth()/2,paint);
            paint.setStyle(Paint.Style.FILL);
        }
        void round(Canvas c,RectF r,boolean pressed){float radius=Math.min(r.width(),r.height())*.32f;int opacity=editing?85:controlOpacity;paint.setColor(ControlAppearance.fill(pressed,opacity));paint.setStyle(Paint.Style.FILL);c.drawRoundRect(r,radius,radius,paint);paint.setColor(ControlAppearance.stroke(pressed,opacity));paint.setStrokeWidth(dp(1));paint.setStyle(Paint.Style.STROKE);c.drawRoundRect(r,radius,radius,paint);paint.setStyle(Paint.Style.FILL);}
        void label(Canvas c,String s,RectF r,float size,boolean pressed){paint.setColor(ControlAppearance.label(pressed));paint.setTextSize(size);paint.setTextAlign(Paint.Align.CENTER);c.drawText(s,r.centerX(),r.centerY()-(paint.ascent()+paint.descent())/2,paint);}
        @Override protected void onDraw(Canvas c){
            if(!directVideo){c.drawColor(Color.BLACK);synchronized(frameLock){c.drawBitmap(bitmap,null,controls.get(0).box(),pixel);}}
            if(!editing&&!hideControls){
                RectF screen=controls.get(0).box();paint.setStyle(Paint.Style.FILL);paint.setColor(DesignTokens.BACKGROUND);
                c.drawRect(0,0,screen.left,getHeight(),paint);c.drawRect(screen.right,0,getWidth(),getHeight(),paint);
            }
            int visualMask=editing?0:feedback.visual(touchMask,android.os.SystemClock.uptimeMillis())|physicalMask;
            if(!hideControls||editing)for(Control item:controls)if(item.id!=SCREEN){
                RectF r=item.box();
                if(!editing&&(item.id==DPAD||item.id==STICK)){PspSeparatedLayout.Rect floating=smartTouch.visualBox(item.id);if(floating!=null)r=new RectF(floating.left,floating.top,floating.right,floating.bottom);}
                int mask=visualMask;boolean pressed=item.id>0&&(mask&item.id)!=0;
                if(item.id==DPAD){
                    float w=r.width()/3,h=r.height()/3;
                    round(c,new RectF(r.left+w,r.top,r.right-w,r.bottom),false);
                    round(c,new RectF(r.left,r.top+h,r.right,r.bottom-h),false);
                    RectF[] dirs={new RectF(r.left+w,r.top,r.right-w,r.top+h),new RectF(r.left+w,r.bottom-h,r.right-w,r.bottom),new RectF(r.left,r.top+h,r.left+w,r.bottom-h),new RectF(r.right-w,r.top+h,r.right,r.bottom-h)};
                    int[] bits={64,128,32,16};String[] arrows={"▲","▼","◀","▶"};
                    for(int i=0;i<4;i++){boolean on=(mask&bits[i])!=0;if(on)round(c,dirs[i],true);label(c,arrows[i],dirs[i],w*.37f,on);}
                }else if(item.id==STICK)drawStick(c,r);
                else{round(c,r,pressed);label(c,item.label,r,Math.min(r.height()*.39f,r.width()/(item.label.length()+.5f)),pressed);}
            }
            if(editing){
                RectF r=selected==null?null:selected.box();LayoutEditorChrome.grid(c,paint,getWidth(),getHeight(),grid,r==null?-1:r.centerX(),r==null?-1:r.centerY());
                for(Control item:controls){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(item==selected?3:1);paint.setColor(item==selected?0xffa9c7ff:0x99ffffff);c.drawRect(item.box(),paint);
                    if(preview&&item.id!=SCREEN){RectF b=item.box();PlayerZones z=new PlayerZones(getWidth(),getHeight(),dp(56),tuning.railPercent);LayoutEditorChrome.hitGuide(c,paint,new PspSeparatedLayout.Rect(b.centerX(),b.centerY(),b.width(),b.height()),z.side(item.id==DPAD||item.id==STICK||item.id==256||item.id==4),dp(tuning.hitDp),getResources().getDisplayMetrics().density,item.id==STICK);}}
                paint.setStyle(Paint.Style.FILL);
            }
        }
        Control hit(float x,float y,boolean includeScreen){
            for(int i=controls.size()-1;i>=0;i--){Control c=controls.get(i);if((c.id!=SCREEN||includeScreen)&&c.box().contains(x,y))return c;}return null;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int a=e.getActionMasked(),i=e.getActionIndex();
            if(editing)return gesture.handle(e);
            if(a==MotionEvent.ACTION_CANCEL||hideControls||!PlayerMenuModel.canRun(ready,foreground,focused,paused,stopping)){clear();return true;}
            prepareTouchGeometry();
            RectF stickBox=cachedStickBox;
            PlayerZones z=cachedTouchZones;
            float density=getResources().getDisplayMetrics().density,margin=tuning.hitDp*density;
            SmartTouch.Target[] targets=cachedTargets;
            if(a==MotionEvent.ACTION_DOWN){analogTouch.clear();smartTouch.clear();requestUnbufferedDispatch(e);}
            if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN){
                int target=smartTouch.begin(e.getPointerId(i),targets,z,e.getX(i),e.getY(i),margin,density,tuning,
                    e.getToolType(i)==MotionEvent.TOOL_TYPE_FINGER?e.getTouchMinor(i):0,
                    e.getToolType(i)==MotionEvent.TOOL_TYPE_FINGER?e.getTouchMajor(i):0);
                if(target==STICK&&stickBox!=null&&!analogTouch.capture(e.getPointerId(i)))smartTouch.release(e.getPointerId(i));
            }
            int skip=a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_POINTER_UP?i:-1,mask=0;
            if(skip>=0){analogTouch.release(e.getPointerId(skip));smartTouch.release(e.getPointerId(skip));}
            int owner=analogTouch.owner();
            if(owner>=0){
                int index=e.findPointerIndex(owner);
                if(index<0||index==skip||stickBox==null){analogTouch.clear();smartTouch.release(owner);}
                else{
                    float travel=stickTravel(stickBox);
                    // Preserve direction even when the finger leaves the circle:
                    // normalize the vector BEFORE clipping each component.
                    float x=(e.getX(index)-smartTouch.originX(owner,stickBox.centerX()))/travel,y=(e.getY(index)-smartTouch.originY(owner,stickBox.centerY()))/travel;
                    float len=(float)Math.hypot(x,y);if(len>1){x/=len;y/=len;}
                    analogTouch.move(owner,x,y,touchDead/100f,precision);
                }
            }
            for(int k=0;k<e.getPointerCount();k++)if(k!=skip&&!analogTouch.owns(e.getPointerId(k)))
                mask|=smartTouch.move(e.getPointerId(k),targets,z,e.getX(k),e.getY(k),margin,density,tuning);
            if((mask&48)==48)mask&=~48;if((mask&192)==192)mask&=~192;
            long stickState=analogTouch.snapshot();boolean changed=touchMask!=mask||touchStick!=stickState;
            long now=android.os.SystemClock.uptimeMillis();int previous=touchMask;
            boolean stickBefore=PspAnalogInput.active(touchStick),stickAfter=PspAnalogInput.active(stickState);
            boolean pressed=feedback.press(previous,mask,now,tuning.flashMs);
            touchMask=mask;touchStick=stickState;if(changed){telemetry.input();publishDigital();}
            if(changed||tuning.floatingDpad||tuning.floatingStick)invalidate();
            if(pressed)postInvalidateDelayed(tuning.flashMs+1);
            TouchHapticUi.play(this,touchHaptics.event(haptics,tuning.hapticMode,tuning.hapticRelease,previous,mask,stickBefore,stickAfter,a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN,skip>=0,now));
            return true;
        }
    }
}
