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
    boolean snap(){return profile.snap(prefs.getBoolean(key(profile.baseSnap),true),supportsGame()&&prefs.contains(key(profile.gameSnap))?prefs.getBoolean(key(profile.gameSnap),true):null,hasOverride());}
    void save(LayoutProfile.Scope scope,String layout,boolean snap){
        if(scope==LayoutProfile.Scope.CANCEL)return;
        SharedPreferences.Editor edit=prefs.edit();
        if(profile.writesGame(scope))edit.putString(key(profile.gameLayout),layout).putBoolean(key(profile.gameSnap),snap);
        if(profile.writesDefault(scope))edit.putString(key(profile.baseLayout),layout).putBoolean(key(profile.baseSnap),snap);
        if(profile.clearsGame(scope))edit.remove(key(profile.gameLayout)).remove(key(profile.gameSnap));
        edit.apply();
    }
}
