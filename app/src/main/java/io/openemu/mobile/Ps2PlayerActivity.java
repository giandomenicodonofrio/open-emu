package io.openemu.mobile;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.concurrent.atomic.AtomicLong;

/** First integrated PS2 player. Native EGL and VM lifecycle share one worker.
 * Stopping/backgrounding unloads the game; explicit quick save/load is available. */
public final class Ps2PlayerActivity extends Activity implements SurfaceHolder.Callback, android.hardware.input.InputManager.InputDeviceListener {
    private static final AtomicLong SEQUENCE=new AtomicLong();
    private SurfaceView video;
    private Button start;
    private TextView status;
    private long token;
    private boolean ready, running, hle, resumed, autoStart=true;
    private int buttons,lx,ly,rx,ry;
    private int physicalButtons,hatButtons,triggerButtons,plx,ply,prx,pry,deviceId=-1;
    private Button quickSave,quickLoad;
    private android.hardware.input.InputManager inputManager;
    private final android.os.Handler stateHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean statePending, stopping;
    private long phaseSince;
    private int lastPhase=-1;
    private final Runnable phasePoll=new Runnable(){
        @Override public void run(){
            if(!running||!hle||isDestroyed())return;
            int phase=Ps2NativeProbe.playPhase(token);
            long now=android.os.SystemClock.elapsedRealtime();
            if(phase!=lastPhase){lastPhase=phase;phaseSince=now;}
            String[] labels={"Waiting for PS2 worker","Loading Play! library","Creating GLES context","Initializing HLE VM","Loading game image","Initializing renderer","Waiting for first frame","Play! · Frame delivered","Closing Play! session"};
            String label=phase>=0&&phase<labels.length?labels[phase]:"Play! · Unknown phase";
            if(stopping)label="Stopping · "+label;
            if(phase!=7&&now-phaseSince>=15000)label+=" · still waiting";
            status.setText(label);
            stateHandler.postDelayed(this,500);
        }
    };
    private final Runnable statePoll=new Runnable(){
        public void run(){
            if(!running||!statePending)return;
            int code=Ps2NativeProbe.stateStatus(token);
            if(code>=1&&code<=3){stateHandler.postDelayed(this,150);return;}
            statePending=false;
            quickSave.setEnabled(true);quickLoad.setEnabled(true);
            status.setText(code==4?"Quick state saved":code==5?"Quick state restored":"State operation failed or session ended");
        }
    };
    private String disc;
    private final Stick[] sticks=new Stick[2];

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2){finish();return;}
        String core=getIntent().getStringExtra("core");
        if(core!=null&&!core.equals("armsx2")&&!core.equals("play")){finish();return;}
        hle="play".equals(core);
        if(hle&&!Ps2NativeProbe.playBundled(this)){finish();return;}
        disc=getIntent().getStringExtra("disc");
        if(disc==null||!disc.matches("[0-9a-f]{64}\\.(iso|chd)")){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=column(); root.setBackgroundColor(Color.BLACK);
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setText(hle?"Play! · HLE experimental player":"ARMSX2 · Experimental GLES player");
        top.addView(status,new LinearLayout.LayoutParams(0,dp(44),1));
        start=new Button(this);start.setText("Start");start.setEnabled(false);
        start.setOnClickListener(v->{if(running)stop();else launch();});
        top.addView(start,new LinearLayout.LayoutParams(dp(96),dp(44)));
        Button close=new Button(this);close.setText("Close");close.setOnClickListener(v->finish());
        top.addView(close,new LinearLayout.LayoutParams(dp(84),dp(44)));
        root.addView(top);
        LinearLayout tools=row();
        quickSave=new Button(this);quickSave.setText("Quick save");
        quickLoad=new Button(this);quickLoad.setText("Quick load");
        quickSave.setEnabled(false);quickLoad.setEnabled(false);
        quickSave.setOnClickListener(v->state(false));
        quickLoad.setOnClickListener(v->new android.app.AlertDialog.Builder(this)
            .setTitle("Restore quick state?").setMessage("Current unsaved progress will be replaced.")
            .setPositiveButton("Restore",(dialog,which)->state(true)).setNegativeButton("Cancel",null).show());
        tools.addView(quickSave,new LinearLayout.LayoutParams(0,dp(40),1));
        tools.addView(quickLoad,new LinearLayout.LayoutParams(0,dp(40),1));
        root.addView(tools);
        if(hle)tools.setVisibility(View.GONE);
        LinearLayout center=row();center.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left=column(),right=column();
        left.setGravity(Gravity.CENTER);right.setGravity(Gravity.CENTER);
        left.addView(padRow("L1",10,"L2",12,"L3",14));
        left.addView(padRow("",-1,"↑",4,"",-1));
        left.addView(padRow("←",6,"↓",5,"→",7));
        sticks[0]=new Stick(false);left.addView(sticks[0],new LinearLayout.LayoutParams(dp(84),dp(84)));
        left.addView(padRow("Select",2));
        right.addView(padRow("R1",11,"R2",13,"R3",15));
        right.addView(padRow("",-1,"△",9,"",-1));
        right.addView(padRow("□",1,"×",0,"○",8));
        sticks[1]=new Stick(true);right.addView(sticks[1],new LinearLayout.LayoutParams(dp(84),dp(84)));
        right.addView(padRow("Start",3));
        center.addView(left,new LinearLayout.LayoutParams(dp(144),-1));
        video=new SurfaceView(this);
        video.getHolder().addCallback(this);
        center.addView(video,new LinearLayout.LayoutParams(0,-1,1));
        center.addView(right,new LinearLayout.LayoutParams(dp(144),-1));
        root.addView(center,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        inputManager=(android.hardware.input.InputManager)getSystemService(INPUT_SERVICE);
        if(inputManager!=null)inputManager.registerInputDeviceListener(this,stateHandler);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout padRow(Object... entries){
        LinearLayout l=row();l.setGravity(Gravity.CENTER);
        for(int i=0;i<entries.length;i+=2){
            String label=(String)entries[i];int id=(Integer)entries[i+1];
            if(id<0){l.addView(new View(this),new LinearLayout.LayoutParams(dp(44),dp(42)));continue;}
            Button b=new Button(this);b.setText(label);b.setTextSize(12);b.setAllCaps(false);
            b.setMinWidth(0);b.setMinHeight(0);b.setMinimumWidth(0);b.setMinimumHeight(0);b.setPadding(0,0,0,0);
            b.setOnTouchListener((v,e)->{
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN: buttons|=1<<id;send();v.setPressed(true);return true;
                    case MotionEvent.ACTION_UP: v.performClick();
                    case MotionEvent.ACTION_CANCEL: buttons&=~(1<<id);send();v.setPressed(false);return true;
                    default:return true;
                }
            });
            l.addView(b,new LinearLayout.LayoutParams(dp(entries.length==2?88:44),dp(42)));
        }
        return l;
    }
    private void launch(){
        if(!ready||running||!video.getHolder().getSurface().isValid())return;
        autoStart=false;
        running=true;token=SEQUENCE.incrementAndGet();
        final long session=token;final Surface surface=video.getHolder().getSurface();
        final android.content.Context app=getApplicationContext();
        stopping=false;lastPhase=-1;phaseSince=android.os.SystemClock.elapsedRealtime();
        if(hle)stateHandler.postDelayed(phasePoll,500);
        resetInput();quickSave.setEnabled(!hle);quickLoad.setEnabled(!hle);start.setText("Stop");status.setText(hle?"Preparing Play! HLE (no BIOS)…":"Preparing BIOS, resources and game…");
        Ps2NativeProbe.WORKER.execute(()->{
            String result;
            try{
                runOnUiThread(()->{if(!isDestroyed()&&token==session&&running)status.setText(hle?"Play! · Starting HLE":"ARMSX2 · Starting (experimental)");});
                if(hle)result=Ps2NativeProbe.playHle(app,disc,surface,session);
                else{
                    File game=new Ps2DiscStore(Ps2NativeProbe.base(app)).resolve(disc);
                    result=Ps2NativeProbe.play(app,game,surface,session);
                }
            }catch(Exception|LinkageError e){result="PS2 failed: "+e.getMessage();}
            final String message=result;
            runOnUiThread(()->{
                if(isDestroyed()||token!=session)return;
                running=false;stopping=false;stateHandler.removeCallbacks(phasePoll);token=0;resetInput();clearStateUi();
                start.setText("Start");start.setEnabled(ready);status.setText(message);
                if(message.startsWith("PS2 failed:")&&!isFinishing()&&resumed)new android.app.AlertDialog.Builder(this)
                    .setTitle("PS2 launch failed").setMessage(message).setPositiveButton("OK",null)
                    .setNeutralButton("Copy",(d,w)->{android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(c!=null)c.setPrimaryClip(android.content.ClipData.newPlainText("PS2 failure",message));}).show();
            });
        });
    }
    private void state(boolean load){
        if(hle||!running||statePending)return;
        if(!Ps2NativeProbe.requestState(token,load)){
            status.setText("State unavailable: wait for the first rendered frame");return;
        }
        statePending=true;quickSave.setEnabled(false);quickLoad.setEnabled(false);
        status.setText(load?"Restoring quick state…":"Saving quick state…");
        stateHandler.postDelayed(statePoll,150);
    }
    private void clearStateUi(){
        stateHandler.removeCallbacks(statePoll);statePending=false;
        quickSave.setEnabled(false);quickLoad.setEnabled(false);
    }
    private void send(){
        if(running&&token>0)Ps2NativeProbe.input(token,buttons|physicalButtons|hatButtons|triggerButtons,
            Ps2PadInput.mergeAxis(lx,plx),Ps2PadInput.mergeAxis(ly,ply),
            Ps2PadInput.mergeAxis(rx,prx),Ps2PadInput.mergeAxis(ry,pry));
    }
    private void clearPhysical(){
        physicalButtons=hatButtons=triggerButtons=plx=ply=prx=pry=0;deviceId=-1;send();
    }
    private boolean useDevice(int id){
        if(!running||id<0)return false;
        if(deviceId!=id){clearPhysical();deviceId=id;}
        return true;
    }
    private static int keyBit(int key){
        switch(key){
            case KeyEvent.KEYCODE_BUTTON_A:return 0;
            case KeyEvent.KEYCODE_BUTTON_X:return 1;
            case KeyEvent.KEYCODE_BUTTON_SELECT:return 2;
            case KeyEvent.KEYCODE_BUTTON_START:return 3;
            case KeyEvent.KEYCODE_DPAD_UP:return 4;
            case KeyEvent.KEYCODE_DPAD_DOWN:return 5;
            case KeyEvent.KEYCODE_DPAD_LEFT:return 6;
            case KeyEvent.KEYCODE_DPAD_RIGHT:return 7;
            case KeyEvent.KEYCODE_BUTTON_B:return 8;
            case KeyEvent.KEYCODE_BUTTON_Y:return 9;
            case KeyEvent.KEYCODE_BUTTON_L1:return 10;
            case KeyEvent.KEYCODE_BUTTON_R1:return 11;
            case KeyEvent.KEYCODE_BUTTON_L2:return 12;
            case KeyEvent.KEYCODE_BUTTON_R2:return 13;
            case KeyEvent.KEYCODE_BUTTON_THUMBL:return 14;
            case KeyEvent.KEYCODE_BUTTON_THUMBR:return 15;
            default:return -1;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int bit=keyBit(event.getKeyCode());
        int source=event.getSource();
        if(bit>=0&&((source&InputDevice.SOURCE_GAMEPAD)==InputDevice.SOURCE_GAMEPAD||
            (source&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK||
            ((source&InputDevice.SOURCE_DPAD)==InputDevice.SOURCE_DPAD&&event.getDevice()!=null&&event.getDevice().supportsSource(InputDevice.SOURCE_GAMEPAD)))&&useDevice(event.getDeviceId())){
            if(event.getAction()==KeyEvent.ACTION_DOWN)physicalButtons|=1<<bit;
            else if(event.getAction()==KeyEvent.ACTION_UP)physicalButtons&=~(1<<bit);
            send();return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private static boolean hasAxis(MotionEvent e,int axis){
        return e.getDevice()!=null&&e.getDevice().getMotionRange(axis,e.getSource())!=null;
    }
    private static int axis(MotionEvent e,int axis){
        InputDevice.MotionRange range=e.getDevice()==null?null:e.getDevice().getMotionRange(axis,e.getSource());
        return range==null?0:Ps2PadInput.axis(e.getAxisValue(axis),Math.max(.15f,range.getFlat()));
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event){
        if((event.getSource()&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK&&
           event.getActionMasked()==MotionEvent.ACTION_MOVE&&useDevice(event.getDeviceId())){
            plx=axis(event,MotionEvent.AXIS_X);ply=axis(event,MotionEvent.AXIS_Y);
            prx=axis(event,hasAxis(event,MotionEvent.AXIS_Z)?MotionEvent.AXIS_Z:MotionEvent.AXIS_RX);
            pry=axis(event,hasAxis(event,MotionEvent.AXIS_RZ)?MotionEvent.AXIS_RZ:MotionEvent.AXIS_RY);
            hatButtons=Ps2PadInput.hat(event.getAxisValue(MotionEvent.AXIS_HAT_X),event.getAxisValue(MotionEvent.AXIS_HAT_Y));
            triggerButtons=0;
            if(Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),event.getAxisValue(MotionEvent.AXIS_BRAKE))>.5f)triggerButtons|=1<<12;
            if(Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),event.getAxisValue(MotionEvent.AXIS_GAS))>.5f)triggerButtons|=1<<13;
            send();return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }
    @Override public void onInputDeviceAdded(int id){}
    @Override public void onInputDeviceChanged(int id){if(id==deviceId)clearPhysical();}
    @Override public void onInputDeviceRemoved(int id){if(id==deviceId)clearPhysical();}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(!focus)resetInput();}
    private void resetInput(){
        buttons=lx=ly=rx=ry=0;
        clearPhysical();
        for(Stick stick:sticks)if(stick!=null)stick.clear();
        send();
    }
    private void stop(){
        if(!running)return;
        stopping=true;resetInput();clearStateUi();Ps2NativeProbe.stop(token);start.setEnabled(false);status.setText("Stopping PS2…");
    }
    private void maybeStart(){
        if(autoStart&&resumed&&ready&&!running&&video!=null&&video.getHolder().getSurface().isValid()){
            autoStart=false;launch();
        }
    }
    @Override protected void onResume(){super.onResume();resumed=true;maybeStart();}
    @Override public void surfaceCreated(SurfaceHolder holder){ready=true;if(!running)start.setEnabled(true);maybeStart();}
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){}
    @Override public void surfaceDestroyed(SurfaceHolder holder){ready=false;stop();start.setEnabled(false);}
    @Override protected void onPause(){resumed=false;super.onPause();stop();}
    @Override protected void onDestroy(){stop();stateHandler.removeCallbacksAndMessages(null);if(inputManager!=null)inputManager.unregisterInputDeviceListener(this);super.onDestroy();}
    private final class Stick extends View {
        private final boolean right;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x,y;
        private int pointer=-1;
        Stick(boolean right){super(Ps2PlayerActivity.this);this.right=right;setContentDescription(right?"Right analog stick":"Left analog stick");}
        void clear(){pointer=-1;x=y=0;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)*0.92f;
            paint.setColor(0xff343b48);canvas.drawCircle(cx,cy,r,paint);
            paint.setColor(0xffa4acc0);canvas.drawCircle(cx+x*r*0.58f,cy+y*r*0.58f,r*0.38f,paint);
        }
        private void update(float px,float py){
            float radius=Math.max(1f,Math.min(getWidth(),getHeight())/2f);
            x=(px-getWidth()/2f)/radius;y=(py-getHeight()/2f)/radius;
            float length=(float)Math.sqrt(x*x+y*y);
            if(length>1){x/=length;y/=length;}
            publish();
        }
        private void publish(){
            if(right){rx=Math.round(x*32767);ry=Math.round(y*32767);}
            else{lx=Math.round(x*32767);ly=Math.round(y*32767);}
            invalidate();send();
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked(),index=e.getActionIndex();
            if(action==MotionEvent.ACTION_DOWN){pointer=e.getPointerId(index);update(e.getX(index),e.getY(index));return true;}
            if(action==MotionEvent.ACTION_MOVE){int p=e.findPointerIndex(pointer);if(p>=0)update(e.getX(p),e.getY(p));return true;}
            if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP||
              (action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(index)==pointer)){
                clear();publish();performClick();return true;
            }
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
