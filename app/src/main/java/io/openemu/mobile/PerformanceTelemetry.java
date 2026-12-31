package io.openemu.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Debug;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.Locale;

/** Local telemetry; no identifiers, ROM names, paths, network or permissions.
 * History is bounded to the last 60 one-second-ish windows of the session. */
final class PerformanceTelemetry {
    private final Context context;
    private final PerformanceWindow window=new PerformanceWindow();
    private final PerformanceSession aggregate=new PerformanceSession();
    private final ArrayDeque<String> recent=new ArrayDeque<>();
    private String system="Unknown",resources="Memory / thermal pending";
    private long resourceAt;
    private volatile String overlay="Collecting performance data…";
    PerformanceTelemetry(Context c){context=c.getApplicationContext();window.reset(System.nanoTime());}
    synchronized void session(String name){
        system=name;recent.clear();aggregate.reset();resourceAt=0;resources="Memory / thermal pending";
        overlay="Collecting performance data…";window.reset(System.nanoTime());
    }
    void pause(long now){window.reset(now);}
    void input(){window.markInput(System.nanoTime());}
    void sampleInput(long now){window.sampleInput(now);}
    void step(long guestNs,long callNs){window.step(guestNs,callNs);}
    void output(){window.output();}
    String overlay(){return overlay;}
    boolean due(long now){return window.due(now);}
    // Called on the emulation producer thread, not from onDraw.
    boolean update(long now,String backend,String audio){
        PerformanceWindow.Snapshot s=window.poll(now);if(s==null)return false;
        if(resourceAt==0||now-resourceAt>=5_000_000_000L){
            resourceAt=now;resources=readResources();
        }
        String text=s.line()+"\n"+s.timing()+"\n"+resources;
        overlay=backend+"\n"+text+"\n"+audio;
        synchronized(this){
            aggregate.add(s);
            if(recent.size()==60)recent.removeFirst();
            recent.addLast(String.format(Locale.ROOT,"[%d ms] %s | %s | %s | %s | %s",s.elapsed/1_000_000,backend,s.line(),s.timing(),resources,audio));
        }
        return true;
    }
    private String readResources(){
        Runtime r=Runtime.getRuntime();long javaMb=(r.totalMemory()-r.freeMemory())/1048576;
        long nativeMb=Debug.getNativeHeapAllocatedSize()/1048576;
        String thermal="n/a";
        if(Build.VERSION.SDK_INT>=29){
            try{
                PowerManager p=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
                if(p!=null){
                    int n=p.getCurrentThermalStatus();
                    String[] levels={"none","light","moderate","severe","critical","emergency","shutdown"};
                    thermal=n>=0&&n<levels.length?levels[n]:"unknown ("+n+")";
                }
            }catch(RuntimeException ignored){}
        }
        return "Heap Java "+javaMb+" MB / native "+nativeMb+" MB | Thermal "+thermal;
    }
    synchronized String report(){
        StringBuilder b=new StringBuilder("Open Emu "+BuildConfig.VERSION_NAME+" — Performance report\n");
        b.append("System: ").append(system).append("\nAndroid API ").append(Build.VERSION.SDK_INT).append(" | ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL);
        b.append("\n\nOutput FPS = frames submitted by player, not measured display refresh. Calls/s = emulation frontend calls. Speed = guest time / wall time (100% = normal). Call time includes waits/pacing on PSP. P95 is bucketed at 1 ms. Input sample = oldest pending UI publication to next frontend sampling boundary (coalesced changes count once), mean and bucketed p95. Excludes touchscreen dispatch, native internal input polling, rendering and display latency; not input-to-photon. Java/native allocated heap excludes GPU, mapped ROM and other process memory. Thermal severity is Android's status, not a temperature. Retro worker counters are cumulative since the last loop reset: resync = wall-clock backlog rebased after a long stall, replaced = older pending frames overwritten by newer ones before UI presentation. Retro output FPS counts frames copied into the UI bitmap, not physical refresh. Refresh rate is a display mode report, not measured FPS. PSP retains native guest pacing. Audio diagnostics vary by core.\n\n");
        b.append(aggregate.summary()).append("\n\nLast 60 measurement windows:\n");
        if(recent.isEmpty())b.append("No completed measurement window. Resume the game.\n");
        for(String line:recent)b.append(line).append('\n');
        return b.toString();
    }
    static TextView attach(Activity a,FrameLayout root){
        TextView t=new TextView(a);t.setTextColor(Color.WHITE);t.setTextSize(10);
        t.setTypeface(Typeface.MONOSPACE);t.setBackground(ProductUi.shape(a,0xd0191d25,8,false));
        t.setPadding(8,5,8,5);t.setMaxLines(5);t.setClickable(false);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        float density=a.getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.LEFT);
        lp.leftMargin=Math.round(6*density);lp.rightMargin=Math.round(56*density);lp.topMargin=Math.round(6*density);
        root.addView(t,lp);t.setVisibility(View.GONE);return t;
    }
    static void display(TextView view,boolean visible,String text){
        if(view==null)return;
        if(visible){view.setText(text);view.setVisibility(View.VISIBLE);}else view.setVisibility(View.GONE);
    }
    static AlertDialog reportDialog(Activity activity,String report){
        TextView text=new TextView(activity);text.setText(report);text.setTextSize(13);text.setTextIsSelectable(true);
        int pad=Math.round(16*activity.getResources().getDisplayMetrics().density);text.setPadding(pad,pad,pad,pad);
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(text);
        return new AlertDialog.Builder(activity).setTitle("Performance report").setView(scroll)
            .setPositiveButton("Copy report",(d,w)->{
                ClipboardManager cm=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if(cm!=null)cm.setPrimaryClip(ClipData.newPlainText("Open Emu performance",report));
            }).setNegativeButton("Close",null).create();
    }
}
