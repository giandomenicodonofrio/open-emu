package io.openemu.mobile;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.ArrayList;

/** In-APK PSP player. Native lifecycle and audio run on one worker, never the UI thread. */
public final class PspPlayerActivity extends Activity {
    private static final Object SESSION=new Object();
    private static final long IMAGE_LIMIT=4L*1024*1024*1024;
    private static native int nativeOpen(String library,String system,String saves,String game,String trace,int mode,int skip);
    private static native int nativeMode();
    private static native long nativePeriod();
    private static native int nativeFrame(int buttons,int x,int y,int[] pixels,short[] audio);
    private static native void nativeClose();
    private volatile boolean stopping,foreground,paused,focused,ready;
    private volatile int touchMask,physicalMask,touchAnalog,padAnalog;
    private volatile boolean muted,hideControls;
    private final Bitmap bitmap=Bitmap.createBitmap(480,272,Bitmap.Config.ARGB_8888);
    private final Object frameLock=new Object();
    private final java.util.HashMap<Long,Integer> heldKeys=new java.util.HashMap<>();
    private int hatMask;
    private PadView view;private TextView status;private Button menu;
    private String title,gameKey;
    private int requestedMode,skip;
    private volatile int actualMode;
    private volatile boolean showStats;
    private volatile String performanceText="Starting…";
    private static String modeName(int mode){return mode==2?"OpenGL + JIT":mode==1?"Software + JIT":"Compatibility";}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(!BuildConfig.EMBEDDED_PSP){finish();return;}
        Uri uri=getIntent().getData();String name=getIntent().getStringExtra("name");
        if(uri==null||name==null||!"content".equals(uri.getScheme())||!PspFormat.supported(name)){finish();return;}
        title=name;gameKey=getIntent().getStringExtra("gameKey");if(gameKey==null)gameKey="unknown";
        requestedMode=Math.max(0,Math.min(2,getIntent().getIntExtra("pspMode",2)));
        skip=Math.max(0,Math.min(2,getIntent().getIntExtra("pspSkip",0)));
        PspDiagnostics.trace(this).delete();PspDiagnostics.phase(this,"Player activity created");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setVolumeControlStream(AudioManager.STREAM_MUSIC);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        view=new PadView();root.addView(view,new FrameLayout.LayoutParams(-1,-1));
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(15);status.setGravity(Gravity.CENTER);
        status.setText("Preparing PSP game…");status.setBackgroundColor(0xbb101820);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);status.setPadding(dp(20),dp(12),dp(20),dp(12));root.addView(status,sp);
        menu=new Button(this);menu.setText("⋯");menu.setTextSize(23);menu.setContentDescription("PSP player menu");
        menu.setOnClickListener(v->showMenu());FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.RIGHT);root.addView(menu,mp);
        setContentView(root);immersive();
        new Thread(()->{synchronized(SESSION){runGame(uri,name);}},"psp-emulation").start();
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
            ok=true;return file;
        }finally{if(!ok)file.delete();}
    }
    private void runGame(Uri uri,String name){
        File staged=null;AudioTrack audio=null;boolean opened=false,playingAudio=false,sessionMarked=false,clean=false;
        SharedPreferences recovery=getSharedPreferences("psp_recovery_v1",MODE_PRIVATE);
        int mode=requestedMode;
        if(recovery.getBoolean("active",false)&&gameKey.equals(recovery.getString("game",""))&&requestedMode==recovery.getInt("requested",-1))mode=Math.max(0,Math.min(mode,recovery.getInt("effective",mode)-1));
        try{
            if(stopping)return;
            PspDiagnostics.phase(this,"Loading native JNI bridge");System.loadLibrary("openemu_psp_bridge");
            PspDiagnostics.phase(this,"Preparing packaged system assets");
            File system=systemDirectory(),saves=new File(getFilesDir(),"psp-native/memstick");mkdir(saves);
            PspDiagnostics.phase(this,"Staging game image");staged=stageGame(uri,name);if(stopping)return;
            updateStatus("Starting PSP core…");
            String library=new File(getApplicationInfo().nativeLibraryDir,"libppsspp_libretro.so").getAbsolutePath();
            if(!recovery.edit().putBoolean("active",true).putString("game",gameKey).putInt("requested",requestedMode).putInt("effective",mode).commit())throw new IOException("Cannot record PSP startup");
            sessionMarked=true;
            PspDiagnostics.phase(this,"Starting native PPSSPP core · "+modeName(mode)+" · frame skip "+skip);
            updateStatus("Starting "+modeName(mode)+"…");
            int result=nativeOpen(library,system.getAbsolutePath(),saves.getAbsolutePath(),staged.getAbsolutePath(),PspDiagnostics.trace(this).getAbsolutePath(),mode,skip);
            if(result!=0)throw new IOException("Native PSP initialization failed ("+result+")");
            opened=true;actualMode=nativeMode();recovery.edit().putInt("effective",actualMode).commit();
            PspDiagnostics.phase(this,"Native load accepted · "+modeName(actualMode));
            int min=AudioTrack.getMinBufferSize(44100,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            if(min>0)try{
                audio=new AudioTrack(AudioManager.STREAM_MUSIC,44100,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,8192),AudioTrack.MODE_STREAM);
                if(audio.getState()!=AudioTrack.STATE_INITIALIZED){audio.release();audio=null;}
            }catch(RuntimeException ignored){audio=null;}
            int[] pixels=new int[480*272];short[] pcm=new short[16384];
            long next=System.nanoTime(),statsStart=next;int ticks=0,rendered=0;double expected=0;
            short[] pending=new short[8192];int pendingCount=0;
            ready=true;updateStatus("");boolean first=true;
            if(actualMode!=requestedMode)runOnUiThread(()->Toast.makeText(this,"PSP fallback: "+modeName(actualMode),Toast.LENGTH_LONG).show());
            while(!stopping){
                if(!foreground||!focused||paused){
                    if(playingAudio&&audio!=null){audio.pause();audio.flush();playingAudio=false;}
                    pendingCount=0;Thread.sleep(25);next=System.nanoTime();statsStart=next;ticks=rendered=0;expected=0;continue;
                }
                if(audio!=null&&!playingAudio){audio.play();playingAudio=true;}
                int analog=touchAnalog!=0?touchAnalog:padAnalog;
                if(first)PspDiagnostics.phase(this,"Entering first emulated frame");
                int resultFrame=nativeFrame(touchMask|physicalMask,(short)(analog>>>16),(short)analog,pixels,pcm);
                if(resultFrame<0)throw new IOException("PSP core stopped ("+resultFrame+")");
                int count=resultFrame&65535;boolean fresh=(resultFrame&65536)!=0;
                if(first){first=false;PspDiagnostics.phase(this,"Running · "+modeName(actualMode));}
                if(fresh){synchronized(frameLock){bitmap.setPixels(pixels,0,480,0,0,480,272);}view.postInvalidateOnAnimation();rendered++;}
                if(audio!=null&&!muted){
                    if(count>0){
                        int take=Math.min(count,pending.length),discard=Math.max(0,pendingCount+take-pending.length);
                        if(discard>0){System.arraycopy(pending,discard,pending,0,pendingCount-discard);pendingCount-=discard;}
                        System.arraycopy(pcm,count-take,pending,pendingCount,take);pendingCount+=take;
                    }
                    if(pendingCount>0){
                        int written=audio.write(pending,0,pendingCount,AudioTrack.WRITE_NON_BLOCKING);
                        if(written>0){pendingCount-=written;System.arraycopy(pending,written,pending,0,pendingCount);}
                        else if(written<0)pendingCount=0;
                    }
                }else pendingCount=0;
                long step=nativePeriod();if(step<8000000L||step>70000000L)step=16683333L;
                ticks++;expected+=step;
                long now=System.nanoTime(),elapsed=now-statsStart;
                if(elapsed>=1000000000L){
                    double seconds=elapsed/1e9;
                    performanceText=String.format(java.util.Locale.ROOT,"%s · %.0f%% · %.1f FPS output",modeName(actualMode),100*expected/elapsed,rendered/seconds);
                    ticks=rendered=0;expected=0;statsStart=now;if(showStats)view.postInvalidateOnAnimation();
                }
                next+=step;long wait=next-now;
                if(wait>0)Thread.sleep(wait/1000000L,(int)(wait%1000000L));
                else if(wait< -step)next=now;
            }
            clean=true;
        }catch(Exception|LinkageError e){if(!stopping){PspDiagnostics.phase(this,"Player error: "+android.util.Log.getStackTraceString(e));fail(e.getMessage()==null?"Native PSP error":e.getMessage());}}
        finally{
            ready=false;
            if(audio!=null){try{audio.pause();audio.flush();}catch(RuntimeException ignored){}audio.release();}
            if(opened)nativeClose();
            if(sessionMarked&&clean)recovery.edit().putBoolean("active",false).commit();
            if(stopping)PspDiagnostics.phase(this,"Player closed normally");
            if(staged!=null)staged.delete();
        }
    }
    private void showMenu(){
        if(view.editing){view.endEdit(true);menu.setText("⋯");paused=false;return;}
        paused=true;clearInput();
        String[] labels={"Resume","Edit screen & controls",hideControls?"Show touch controls":"Hide touch controls",muted?"Unmute":"Mute",showStats?"Hide performance stats":"Show performance stats","Return to library"};
        AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setItems(labels,(dialog,i)->{
            if(i==1){view.beginEdit();menu.setText("Done");}
            else if(i==2){hideControls=!hideControls;view.invalidate();}
            else if(i==3)muted=!muted;
            else if(i==4){showStats=!showStats;view.invalidate();}
            else if(i==5)finish();
        }).create();
        d.setOnDismissListener(x->{if(!view.editing)paused=false;immersive();});d.show();
    }
    private void clearInput(){touchMask=physicalMask=touchAnalog=padAnalog=hatMask=0;heldKeys.clear();if(view!=null)view.clear();}
    @Override protected void onResume(){super.onResume();foreground=true;immersive();}
    @Override protected void onPause(){foreground=false;clearInput();super.onPause();}
    @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);focused=has;if(!has)clearInput();else immersive();}
    @Override protected void onDestroy(){stopping=true;super.onDestroy();}
    @Override public void onBackPressed(){if(view!=null&&view.editing){view.endEdit(false);menu.setText("⋯");paused=false;}else showMenu();}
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
    private void publishPhysical(){int mask=hatMask;for(int bit:heldKeys.values())mask|=bit;physicalMask=mask;}
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int bit=button(e.getKeyCode());
        if(bit!=0&&ready&&!paused&&focused){
            long k=((long)e.getDeviceId()<<32)|(e.getKeyCode()&0xffffffffL);
            if(e.getAction()==KeyEvent.ACTION_DOWN)heldKeys.put(k,bit);
            else if(e.getAction()==KeyEvent.ACTION_UP)heldKeys.remove(k);
            publishPhysical();return true;
        }
        return super.dispatchKeyEvent(e);
    }
    private static int pack(float x,float y){return ((Math.round(Math.max(-1,Math.min(1,x))*32767)&65535)<<16)|(Math.round(Math.max(-1,Math.min(1,y))*32767)&65535);}
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(ready&&!paused&&focused&&e.isFromSource(InputDevice.SOURCE_JOYSTICK)&&e.getActionMasked()==MotionEvent.ACTION_MOVE){
            float x=e.getAxisValue(MotionEvent.AXIS_X),y=e.getAxisValue(MotionEvent.AXIS_Y);
            padAnalog=pack(Math.abs(x)<.20f?0:x,Math.abs(y)<.20f?0:y);
            float hx=e.getAxisValue(MotionEvent.AXIS_HAT_X),hy=e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            hatMask=(hx>.5f?16:hx<-.5f?32:0)|(hy>.5f?128:hy<-.5f?64:0);publishPhysical();return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private final class PadView extends View {
        static final int SCREEN=-1,DPAD=-2,STICK=-3;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG),pixel=new Paint(Paint.FILTER_BITMAP_FLAG);
        final ArrayList<Control> controls=new ArrayList<>();
        boolean editing;Control selected;int drag=-1;float dx,dy;String before;
        final android.content.SharedPreferences prefs=getSharedPreferences("psp_layout_v1",MODE_PRIVATE);
        final class Control {
            final int id;final String label;final float ratio;float x,y,size;
            Control(int id,String label,float ratio,float x,float y,float size){this.id=id;this.label=label;this.ratio=ratio;this.x=x;this.y=y;this.size=size;}
            RectF box(){
                float w=getWidth(),h=getHeight(),fit=Math.min(w,h*ratio);
                float cw=id==SCREEN?fit*size:Math.min(fit,Math.min(w,h)*size),ch=cw/ratio;
                float cx=Math.max(cw/2,Math.min(w-cw/2,x*w)),cy=Math.max(ch/2,Math.min(h-ch/2,y*h));
                return new RectF(cx-cw/2,cy-ch/2,cx+cw/2,cy+ch/2);
            }
        }
        PadView(){super(PspPlayerActivity.this);setFocusable(true);defaults();decode(prefs.getString("layout",""));}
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
        void beginEdit(){before=encode();editing=true;selected=controls.get(0);clear();invalidate();
            Toast.makeText(PspPlayerActivity.this,"Drag controls. Tap the size buttons to resize. Done saves; Back cancels.",Toast.LENGTH_LONG).show();}
        void endEdit(boolean save){if(save)prefs.edit().putString("layout",encode()).apply();else{defaults();decode(before);}editing=false;selected=null;drag=-1;invalidate();}
        void clear(){drag=-1;invalidate();}
        RectF sizeBox(boolean plus){float w=getWidth()/2f;return new RectF(w+(plus?dp(12):-dp(64)),dp(4),w+(plus?dp(64):-dp(12)),dp(48));}
        void round(Canvas c,RectF r,int color){paint.setColor(color);paint.setStyle(Paint.Style.FILL);c.drawRoundRect(r,Math.min(r.width(),r.height())*.26f,Math.min(r.width(),r.height())*.26f,paint);}
        void label(Canvas c,String s,RectF r,float size){paint.setColor(Color.WHITE);paint.setTextSize(size);paint.setTextAlign(Paint.Align.CENTER);c.drawText(s,r.centerX(),r.centerY()-(paint.ascent()+paint.descent())/2,paint);}
        @Override protected void onDraw(Canvas c){
            c.drawColor(Color.BLACK);
            synchronized(frameLock){c.drawBitmap(bitmap,null,controls.get(0).box(),pixel);}
            if(!hideControls||editing)for(Control item:controls)if(item.id!=SCREEN){
                RectF r=item.box();int color=(item.id>0&&(touchMask&item.id)!=0)?0xaa739ddd:0x99232c3a;
                if(item.id==DPAD){
                    round(c,new RectF(r.left+r.width()/3,r.top,r.right-r.width()/3,r.bottom),color);
                    round(c,new RectF(r.left,r.top+r.height()/3,r.right,r.bottom-r.height()/3),color);
                }else{round(c,r,color);label(c,item.label,r,Math.min(r.height()*.39f,r.width()/(item.label.length()+.5f)));}
            }
            if(showStats&&!editing){
                RectF stats=new RectF(dp(6),dp(6),Math.min(getWidth()-dp(55),dp(265)),dp(28));
                round(c,stats,0xc0101820);label(c,performanceText,stats,dp(11));
            }
            if(editing){
                for(Control item:controls){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(item==selected?3:1);paint.setColor(item==selected?0xffa9c7ff:0x99ffffff);c.drawRect(item.box(),paint);}
                round(c,sizeBox(false),0xdd26364e);round(c,sizeBox(true),0xdd26364e);label(c,"−",sizeBox(false),dp(24));label(c,"+",sizeBox(true),dp(24));
            }
        }
        Control hit(float x,float y,boolean includeScreen){
            for(int i=controls.size()-1;i>=0;i--){Control c=controls.get(i);if((c.id!=SCREEN||includeScreen)&&c.box().contains(x,y))return c;}return null;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int a=e.getActionMasked(),i=e.getActionIndex();
            if(editing){
                if(a==MotionEvent.ACTION_DOWN){
                    if(selected!=null&&(sizeBox(true).contains(e.getX(),e.getY())||sizeBox(false).contains(e.getX(),e.getY()))){
                        boolean plus=sizeBox(true).contains(e.getX(),e.getY());
                        selected.size=Math.max(.08f,Math.min(selected.id==SCREEN?1:.65f,selected.size*(plus?1.1f:1/1.1f)));invalidate();return true;
                    }
                    selected=hit(e.getX(),e.getY(),true);
                    if(selected!=null){drag=e.getPointerId(0);RectF r=selected.box();dx=r.centerX()-e.getX();dy=r.centerY()-e.getY();invalidate();}
                }else if(a==MotionEvent.ACTION_MOVE&&selected!=null&&drag>=0){
                    int p=e.findPointerIndex(drag);if(p>=0){selected.x=Math.max(0,Math.min(1,(e.getX(p)+dx)/getWidth()));selected.y=Math.max(0,Math.min(1,(e.getY(p)+dy)/getHeight()));invalidate();}
                }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_POINTER_UP)drag=-1;
                return true;
            }
            if(a==MotionEvent.ACTION_CANCEL||hideControls||paused){touchMask=touchAnalog=0;invalidate();return true;}
            int skip=a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_POINTER_UP?i:-1,mask=0,analog=0;
            for(int p=0;p<e.getPointerCount();p++)if(p!=skip){
                float x=e.getX(p),y=e.getY(p);Control item=hit(x,y,false);if(item==null)continue;RectF r=item.box();
                float nx=(x-r.centerX())/(r.width()/2),ny=(y-r.centerY())/(r.height()/2);
                if(item.id==STICK){float len=(float)Math.hypot(nx,ny);if(len>1){nx/=len;ny/=len;}analog=pack(nx,ny);}
                else if(item.id==DPAD){if(Math.abs(nx)>.20f&&Math.abs(nx)>=Math.abs(ny)*.72f)mask|=nx>0?16:32;if(Math.abs(ny)>.20f&&Math.abs(ny)>=Math.abs(nx)*.72f)mask|=ny>0?128:64;}
                else mask|=item.id;
            }
            if((mask&48)==48)mask&=~48;if((mask&192)==192)mask&=~192;
            touchMask=mask;touchAnalog=analog;invalidate();return true;
        }
    }
}
