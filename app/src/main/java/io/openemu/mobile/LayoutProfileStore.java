package io.openemu.mobile;
import android.content.SharedPreferences;

/** Atomic preference edit for both geometry and snap preference. */
final class LayoutProfileStore {
    private final SharedPreferences prefs;
    private final LayoutProfile profile;
    private final String prefix;
    LayoutProfileStore(SharedPreferences prefs,LayoutProfile profile){this(prefs,profile,"");}
    LayoutProfileStore(SharedPreferences prefs,LayoutProfile profile,String prefix){this.prefs=prefs;this.profile=profile;this.prefix=prefix;}
    private String key(String name){return prefix+name;}
    boolean supportsGame(){return profile.supportsGame();}
    private String local(){return supportsGame()?prefs.getString(key(profile.gameLayout),null):null;}
    boolean hasOverride(){String s=local();return s!=null&&!s.isEmpty();}
    String load(){return profile.layout(prefs.getString(key(profile.baseLayout),null),local());}
    private int readGrid(String snapKey){
        String k=key(snapKey);
        if(prefs.contains(k+"_divisions"))return LayoutEditModel.grid(prefs.getInt(k+"_divisions",LayoutEditModel.DEFAULT_GRID));
        // Older saved snap=false remains free; snap=true adopts the finer default.
        return prefs.getBoolean(k,true)?LayoutEditModel.DEFAULT_GRID:0;
    }
    int grid(){
        return hasOverride()&&(prefs.contains(key(profile.gameSnap)+"_divisions")||prefs.contains(key(profile.gameSnap)))?
            readGrid(profile.gameSnap):readGrid(profile.baseSnap);
    }
    ControlTuning tuning(){
        String base=prefs.getString(key(profile.baseLayout)+"_tuning",null);
        String local=hasOverride()?prefs.getString(key(profile.gameLayout)+"_tuning",null):null;
        return ControlTuning.decode(local!=null?local:base);
    }
    void save(LayoutProfile.Scope scope,String layout,int divisions,ControlTuning tuning){
        if(scope==LayoutProfile.Scope.CANCEL)return;
        SharedPreferences.Editor edit=prefs.edit();
        int n=LayoutEditModel.grid(divisions);
        if(profile.writesGame(scope))edit.putString(key(profile.gameLayout),layout).putBoolean(key(profile.gameSnap),n!=0).putInt(key(profile.gameSnap)+"_divisions",n).putString(key(profile.gameLayout)+"_tuning",tuning.encode());
        if(profile.writesDefault(scope))edit.putString(key(profile.baseLayout),layout).putBoolean(key(profile.baseSnap),n!=0).putInt(key(profile.baseSnap)+"_divisions",n).putString(key(profile.baseLayout)+"_tuning",tuning.encode());
        if(profile.clearsGame(scope))edit.remove(key(profile.gameLayout)).remove(key(profile.gameSnap)).remove(key(profile.gameSnap)+"_divisions").remove(key(profile.gameLayout)+"_tuning");
        edit.apply();
    }
}
