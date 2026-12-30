package io.openemu.mobile;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

/** Local-only crash breadcrumbs. No ROM content, upload or additional permissions. */
final class PspDiagnostics {
    static File folder(Context c){return new File(c.getFilesDir(),"psp-native");}
    static File trace(Context c){return new File(folder(c),"native-trace.txt");}
    static void phase(Context c,String phase){
        File dir=folder(c);dir.mkdirs();
        AtomicFile file=new AtomicFile(new File(dir,"last-phase.txt"));
        FileOutputStream out=null;
        try{
            out=file.startWrite();
            out.write(("Open Emu "+BuildConfig.VERSION_NAME+"\n"+new Date()+"\n"+phase).getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        }catch(IOException e){if(out!=null)file.failWrite(out);}
    }
    private static String read(File f){
        try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while(out.size()<128*1024&&(n=in.read(b,0,Math.min(b.length,128*1024-out.size())))!=-1)out.write(b,0,n);
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }catch(IOException e){return "(not available)";}
    }
    static String report(Context c){
        StringBuilder text=new StringBuilder("PSP diagnostic report\n");
        text.append("Android API ").append(Build.VERSION.SDK_INT).append(" · ").append(Build.MODEL).append("\n\nLast player phase:\n").append(read(new File(folder(c),"last-phase.txt")));
        if(Build.VERSION.SDK_INT>=30){
            try{
                ActivityManager manager=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
                if(manager!=null){
                    List<ApplicationExitInfo> exits=manager.getHistoricalProcessExitReasons(c.getPackageName(),0,16);
                    for(ApplicationExitInfo info:exits)if((c.getPackageName()+":psp").equals(info.getProcessName())){
                        text.append("\n\nMost recent PSP process exit: ").append(new Date(info.getTimestamp())).append("\nReason ").append(info.getReason()).append(" / status ").append(info.getStatus()).append("\n").append(info.getDescription());
                        break;
                    }
                }
            }catch(RuntimeException ignored){}
        }
        text.append("\n\nNative trace (first 128 KiB):\n").append(read(trace(c)));
        return text.toString();
    }
}
