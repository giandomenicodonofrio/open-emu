package io.openemu.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.input.InputManager;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Collections;

/** Android input devices, profiles and transient per-device state. Main thread only. */
final class ControllerHub implements InputManager.InputDeviceListener {
    interface Listener {void changed(int mask,boolean resetPending);}
    private final InputManager manager;
    private final SharedPreferences prefs;
    private final Listener listener;
    private final HashMap<Integer,ControllerProfile.Held> held=new HashMap<>();
    private final HashMap<Integer,ControllerProfile> cache=new HashMap<>();
    private ConsoleSystem current;
    private PlayerProfile legacy;
    ControllerHub(Context context,SharedPreferences prefs,Listener listener){
        manager=(InputManager)context.getSystemService(Context.INPUT_SERVICE);
        this.prefs=prefs;this.listener=listener;
        if(manager!=null)manager.registerInputDeviceListener(this,null);
    }
    void close(){if(manager!=null)manager.unregisterInputDeviceListener(this);clear();}
    static boolean isController(InputDevice d){
        return d!=null&&!d.isVirtual()&&(d.supportsSource(InputDevice.SOURCE_GAMEPAD)||d.supportsSource(InputDevice.SOURCE_JOYSTICK));
    }
    ArrayList<InputDevice> devices(){
        ArrayList<InputDevice> out=new ArrayList<>();
        for(int id:InputDevice.getDeviceIds()){
            InputDevice d=InputDevice.getDevice(id);if(isController(d))out.add(d);
        }
        Collections.sort(out,(a,b)->a.getName().compareToIgnoreCase(b.getName()));return out;
    }
    static String identity(InputDevice d){
        String descriptor=d.getDescriptor();
        return descriptor!=null&&!descriptor.isEmpty()?descriptor:d.getVendorId()+":"+d.getProductId()+":"+d.getName();
    }
    private String key(ConsoleSystem s,InputDevice d){return "controller_v1_"+s.id+"_"+identity(d);}
    static int[] defaults(PlayerProfile legacy){
        int[] a={KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BUTTON_SELECT,KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_L1,KeyEvent.KEYCODE_BUTTON_R1,KeyEvent.KEYCODE_BUTTON_X,KeyEvent.KEYCODE_BUTTON_Y};
        if(legacy.swapAB){int t=a[0];a[0]=a[1];a[1]=t;}
        if(legacy.swapXY){int t=a[10];a[10]=a[11];a[11]=t;}
        return a;
    }
    ControllerProfile load(ConsoleSystem s,InputDevice d,PlayerProfile legacy){return ControllerProfile.decode(prefs.getString(key(s,d),null),defaults(legacy));}
    void save(ConsoleSystem s,InputDevice d,ControllerProfile p){
        prefs.edit().putString(key(s,d),p.encode()).apply();clear();
    }
    void clear(){held.clear();cache.clear();current=null;legacy=null;}
    private void select(ConsoleSystem s,PlayerProfile p){
        if(current!=s||legacy!=p){clear();current=s;legacy=p;}
    }
    private ControllerProfile profile(InputDevice d){
        ControllerProfile p=cache.get(d.getId());
        if(p==null){p=load(current,d,legacy);cache.put(d.getId(),p);}
        return p;
    }
    private ControllerProfile.Held state(int id){
        ControllerProfile.Held s=held.get(id);
        if(s==null){s=new ControllerProfile.Held();held.put(id,s);}
        return s;
    }
    private void publish(boolean resetPending){
        int mask=0;for(ControllerProfile.Held s:held.values())mask|=s.mask();
        listener.changed(mask,resetPending);
    }
    static boolean bindable(int k){
        switch(k){
            case KeyEvent.KEYCODE_UNKNOWN:case KeyEvent.KEYCODE_BACK:case KeyEvent.KEYCODE_HOME:
            case KeyEvent.KEYCODE_POWER:case KeyEvent.KEYCODE_VOLUME_UP:case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:case KeyEvent.KEYCODE_MENU:case KeyEvent.KEYCODE_APP_SWITCH:
                return false;
            default:return k>0&&k<=65535;
        }
    }
    boolean keyEvent(KeyEvent e,ConsoleSystem system,PlayerProfile p,int keyboardBit){
        if(e.getAction()!=KeyEvent.ACTION_DOWN&&e.getAction()!=KeyEvent.ACTION_UP)return false;
        int code=e.getKeyCode();if(!bindable(code))return false;
        select(system,p);
        InputDevice device=e.getDevice();boolean controller=isController(device);
        int bit=controller?profile(device).bitFor(code):p.mapController(keyboardBit);
        bit&=ControllerProfile.supported(system);
        ControllerProfile.Held s=held.get(e.getDeviceId());
        if(e.getAction()==KeyEvent.ACTION_UP){
            boolean removed=s!=null&&s.up(code);
            if(removed)publish(false);
            return removed||bit!=0||(controller&&KeyEvent.isGamepadButton(code));
        }
        if(bit==0)return controller&&KeyEvent.isGamepadButton(code);
        // Ignore keyboard autorepeat, but accept a held key after focus has been restored.
        state(e.getDeviceId()).down(code,bit);publish(false);return true;
    }
    private static InputDevice.MotionRange range(InputDevice d,MotionEvent e,int axis){
        InputDevice.MotionRange r=d.getMotionRange(axis,e.getSource());
        return r==null?d.getMotionRange(axis):r;
    }
    private static float axis(InputDevice d,MotionEvent e,int axis,boolean centered){
        InputDevice.MotionRange r=range(d,e,axis);
        if(r==null||r.getMin()>=0||r.getMax()<=0)return 0;
        float value=e.getAxisValue(axis);
        if(Float.isNaN(value)||Float.isInfinite(value))return 0;
        if(Math.abs(value)<=r.getFlat())return 0;
        float extent=value<0?-r.getMin():r.getMax();
        return Math.max(-1,Math.min(1,value/extent));
    }
    private static boolean centered(InputDevice d,MotionEvent e,int axis){
        InputDevice.MotionRange r=range(d,e,axis);return r!=null&&r.getMin()<0&&r.getMax()>0;
    }
    boolean motion(MotionEvent e,ConsoleSystem system,PlayerProfile p){
        InputDevice d=e.getDevice();
        if(!isController(d)||!e.isFromSource(InputDevice.SOURCE_JOYSTICK)||e.getActionMasked()!=MotionEvent.ACTION_MOVE)return false;
        select(system,p);ControllerProfile cfg=profile(d);ControllerProfile.Held s=state(d.getId());
        float x=0,y=0;
        if(cfg.stick==ControllerProfile.LEFT){x=axis(d,e,MotionEvent.AXIS_X,true);y=axis(d,e,MotionEvent.AXIS_Y,true);}
        else if(cfg.stick==ControllerProfile.RIGHT){
            boolean z=centered(d,e,MotionEvent.AXIS_Z)&&centered(d,e,MotionEvent.AXIS_RZ);
            x=axis(d,e,z?MotionEvent.AXIS_Z:MotionEvent.AXIS_RX,true);y=axis(d,e,z?MotionEvent.AXIS_RZ:MotionEvent.AXIS_RY,true);
        }
        s.stick=cfg.stick==ControllerProfile.OFF?0:ControllerProfile.directions(x,y,cfg.deadZone/100f,s.stick);
        s.hat=ControllerProfile.directions(axis(d,e,MotionEvent.AXIS_HAT_X,true),axis(d,e,MotionEvent.AXIS_HAT_Y,true),.5f,s.hat);
        publish(false);return true;
    }
    public void onInputDeviceAdded(int id){}
    public void onInputDeviceChanged(int id){onInputDeviceRemoved(id);}
    public void onInputDeviceRemoved(int id){held.remove(id);cache.remove(id);publish(true);}
}
