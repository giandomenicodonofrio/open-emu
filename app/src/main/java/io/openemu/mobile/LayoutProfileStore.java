package io.openemu.mobile;
import android.content.SharedPreferences;

/** Atomic preference edit for both geometry and snap preference. */
final class LayoutProfileStore {
    private final SharedPreferences prefs;
    private final LayoutProfile profile;
    LayoutProfileStore(SharedPreferences prefs,LayoutProfile profile){this.prefs=prefs;this.profile=profile;}
    boolean supportsGame(){return profile.supportsGame();}
    private String local(){return supportsGame()?prefs.getString(profile.gameLayout,null):null;}
    boolean hasOverride(){String s=local();return s!=null&&!s.isEmpty();}
    String load(){return profile.layout(prefs.getString(profile.baseLayout,null),local());}
    boolean snap(){return profile.snap(prefs.getBoolean(profile.baseSnap,true),supportsGame()&&prefs.contains(profile.gameSnap)?prefs.getBoolean(profile.gameSnap,true):null,hasOverride());}
    void save(LayoutProfile.Scope scope,String layout,boolean snap){
        if(scope==LayoutProfile.Scope.CANCEL)return;
        SharedPreferences.Editor edit=prefs.edit();
        if(profile.writesGame(scope))edit.putString(profile.gameLayout,layout).putBoolean(profile.gameSnap,snap);
        if(profile.writesDefault(scope))edit.putString(profile.baseLayout,layout).putBoolean(profile.baseSnap,snap);
        if(profile.clearsGame(scope))edit.remove(profile.gameLayout).remove(profile.gameSnap);
        edit.apply();
    }
}
