package io.openemu.mobile;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Isolated, opt-in driver test. Never launches a ROM or touches save data. */
public final class PspVulkanProbeActivity extends Activity {
    private static native String nativeProbe(Surface surface);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TextView report;private Button copy;
    private volatile boolean running,finished;
    private boolean started;
    private final Runnable timeout=()->{
        if(running&&!isDestroyed()){
            report.setText("Vulkan diagnostic did not finish. Close this test and continue using OpenGL ES. A stuck Vulkan driver cannot be cancelled safely in-process.");
        }
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(18),dp(18),dp(12));root.setBackgroundColor(0xff141b24);
        TextView heading=new TextView(this);heading.setText("PSP · Vulkan diagnostic");heading.setTextColor(Color.WHITE);heading.setTextSize(21);root.addView(heading);
        TextView detail=new TextView(this);detail.setText("Tests the actual Vulkan driver, graphics queue and Android swapchain. This is not a game benchmark.");detail.setTextColor(0xffc7d0de);detail.setPadding(0,dp(8),0,dp(10));root.addView(detail);
        SurfaceView preview=new SurfaceView(this);preview.setBackgroundColor(Color.BLACK);
        LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,dp(150));vp.gravity=Gravity.CENTER;root.addView(preview,vp);
        report=new TextView(this);report.setTextColor(0xffe2e8f0);report.setTextSize(14);report.setText("Preparing Android surface…");report.setPadding(0,dp(12),0,dp(8));report.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(this);scroll.addView(report);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        copy=new Button(this);copy.setText("Copy report");copy.setEnabled(false);copy.setOnClickListener(v->{
            ClipboardManager manager=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if(manager!=null)manager.setPrimaryClip(ClipData.newPlainText("Open Emu Vulkan diagnostic",report.getText()));
        });root.addView(copy);
        Button close=new Button(this);close.setText("Close");close.setOnClickListener(v->finish());root.addView(close);
        setContentView(root);
        if(Build.VERSION.SDK_INT<24||!BuildConfig.EMBEDDED_PSP){
            complete("Vulkan diagnostic unavailable on this build or Android version. OpenGL ES remains available.");return;
        }
        preview.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder holder){}
            public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){
                if(started||finished||width<=0||height<=0)return;started=true;running=true;
                Surface target=holder.getSurface();
                report.setText("Testing Vulkan driver…");handler.postDelayed(timeout,12000);
                new Thread(()->{
                    String result;
                    try{System.loadLibrary("openemu_vulkan_probe");result=nativeProbe(target);}
                    catch(RuntimeException|LinkageError e){result="Vulkan diagnostic: NOT PASSED\n"+e;}
                    final String output=result;
                    runOnUiThread(()->complete(output));
                },"vulkan-probe").start();
            }
            public void surfaceDestroyed(SurfaceHolder holder){}
        });
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private void complete(String value){
        running=false;finished=true;handler.removeCallbacks(timeout);
        if(isDestroyed()||isFinishing())return;
        report.setText("Open Emu "+BuildConfig.VERSION_NAME+" · Android API "+Build.VERSION.SDK_INT+"\n\n"+value);
        copy.setEnabled(true);
    }
    @Override protected void onDestroy(){
        handler.removeCallbacks(timeout);super.onDestroy();
        // This activity has its own private process. A stalled driver must
        // not block later gameplay or keep an abandoned native worker alive.
        if(running)android.os.Process.killProcess(android.os.Process.myPid());
    }
}
