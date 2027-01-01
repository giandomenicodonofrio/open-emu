package io.openemu.mobile;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.concurrent.atomic.AtomicLong;

/** First integrated PS2 player. Native EGL and VM lifecycle share one worker.
 * Stopping/backgrounding unloads the game; resume/save states are future work. */
public final class Ps2PlayerActivity extends Activity implements SurfaceHolder.Callback {
    private static final AtomicLong SEQUENCE=new AtomicLong();
    private SurfaceView video;
    private Button start;
    private TextView status;
    private long token;
    private boolean ready, running;
    private int buttons,lx,ly,rx,ry;
    private String disc;
    private final Stick[] sticks=new Stick[2];

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(!BuildConfig.DEBUG||!BuildConfig.EXPERIMENTAL_PS2){finish();return;}
        disc=getIntent().getStringExtra("disc");
        if(disc==null||!disc.matches("[0-9a-f]{64}\\.(iso|chd)")){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=column(); root.setBackgroundColor(Color.BLACK);
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setText("PS2 · Experimental GLES player");
        top.addView(status,new LinearLayout.LayoutParams(0,dp(44),1));
        start=new Button(this);start.setText("Start");start.setEnabled(false);
        start.setOnClickListener(v->{if(running)stop();else launch();});
        top.addView(start,new LinearLayout.LayoutParams(dp(96),dp(44)));
        Button close=new Button(this);close.setText("Close");close.setOnClickListener(v->finish());
        top.addView(close,new LinearLayout.LayoutParams(dp(84),dp(44)));
        root.addView(top);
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
        running=true;token=SEQUENCE.incrementAndGet();
        final long session=token;final Surface surface=video.getHolder().getSurface();
        final android.content.Context app=getApplicationContext();
        resetInput();start.setText("Stop");status.setText("Preparing BIOS, resources and game…");
        Ps2NativeProbe.WORKER.execute(()->{
            String result;
            try{
                File game=new Ps2DiscStore(Ps2NativeProbe.base(app)).resolve(disc);
                runOnUiThread(()->{if(!isDestroyed()&&token==session&&running)status.setText("PS2 · Starting (experimental)");});
                result=Ps2NativeProbe.play(app,game,surface,session);
            }catch(Exception|LinkageError e){result="PS2 failed: "+e.getMessage();}
            final String message=result;
            runOnUiThread(()->{
                if(isDestroyed()||token!=session)return;
                running=false;token=0;resetInput();
                start.setText("Start");start.setEnabled(ready);status.setText(message);
            });
        });
    }
    private void send(){if(running&&token>0)Ps2NativeProbe.input(token,buttons,lx,ly,rx,ry);}
    private void resetInput(){
        buttons=lx=ly=rx=ry=0;
        for(Stick stick:sticks)if(stick!=null)stick.clear();
        send();
    }
    private void stop(){
        if(!running)return;
        resetInput();Ps2NativeProbe.stop(token);start.setEnabled(false);status.setText("Stopping PS2…");
    }
    @Override public void surfaceCreated(SurfaceHolder holder){ready=true;if(!running)start.setEnabled(true);}
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){}
    @Override public void surfaceDestroyed(SurfaceHolder holder){ready=false;stop();start.setEnabled(false);}
    @Override protected void onPause(){super.onPause();stop();}
    @Override protected void onDestroy(){stop();super.onDestroy();}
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
