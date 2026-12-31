package io.openemu.mobile;

import android.app.Activity;
import android.view.Display;
import android.view.WindowManager;

/** Advisory refresh preference, never a resolution change. API 23+. */
final class DisplayCadence {
    private final Activity activity;
    private int previous=-1;
    DisplayCadence(Activity activity){this.activity=activity;}
    float actualHz(){
        try{return activity.getWindowManager().getDefaultDisplay().getRefreshRate();}
        catch(RuntimeException ignored){return 60f;}
    }
    void request(double guestHz){
        if(previous!=-1)return;
        try{
            Display display=activity.getWindowManager().getDefaultDisplay();
            Display.Mode current=display.getMode();
            java.util.ArrayList<Display.Mode> same=new java.util.ArrayList<>();
            same.add(current);
            for(Display.Mode mode:display.getSupportedModes()){
                if(mode.getModeId()!=current.getModeId()&&mode.getPhysicalWidth()==current.getPhysicalWidth()&&mode.getPhysicalHeight()==current.getPhysicalHeight())same.add(mode);
            }
            float[] rates=new float[same.size()];
            for(int i=0;i<rates.length;i++)rates[i]=same.get(i).getRefreshRate();
            int choice=FramePacer.chooseRefresh(rates,0,guestHz);
            if(choice<=0)return;
            WindowManager.LayoutParams attrs=activity.getWindow().getAttributes();
            previous=attrs.preferredDisplayModeId;
            attrs.preferredDisplayModeId=same.get(choice).getModeId();
            activity.getWindow().setAttributes(attrs);
        }catch(RuntimeException ignored){}
    }
    void restore(){
        if(previous<0)return;
        try{
            WindowManager.LayoutParams attrs=activity.getWindow().getAttributes();
            attrs.preferredDisplayModeId=previous;activity.getWindow().setAttributes(attrs);
        }catch(RuntimeException ignored){}finally{previous=-1;}
    }
}
