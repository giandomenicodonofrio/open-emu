package io.openemu.mobile;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import java.io.*;
import java.security.*;
import java.util.*;

/** PSP uses the official external PPSSPP Android frontend API, not an embedded core. */
final class PspLinks {
    static final String[] PACKAGES={"org.ppsspp.ppsspp","org.ppsspp.ppssppgold","org.ppsspp.ppsspplegacy"};
    static final String[] LABELS={"PPSSPP","PPSSPP Gold","PPSSPP Legacy"};
    private final Context context;
    private final SharedPreferences prefs;
    static final class Game {
        final String id,name;final Uri uri;final boolean favorite;final long recent;
        Game(String id,String name,Uri uri,boolean favorite,long recent){this.id=id;this.name=name;this.uri=uri;this.favorite=favorite;this.recent=recent;}
        String title(){return name.replaceFirst("(?i)[.](iso|cso|pbp)$","");}
    }
    PspLinks(Context c){context=c;prefs=c.getSharedPreferences("psp_links_v1",Context.MODE_PRIVATE);}
    private static String key(Uri uri){
        try{
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(uri.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder s=new StringBuilder();for(byte b:bytes){s.append(Character.forDigit((b>>>4)&15,16));s.append(Character.forDigit(b&15,16));}return s.toString();
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    boolean add(Uri uri,String name)throws IOException{
        if(!"content".equals(uri.getScheme()))throw new IOException("Select a file through Android's document picker");
        String id=key(uri);
        if(prefs.contains("uri_"+id)&&hasGrant(uri))return false;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){PspFormat.validate(name,in);}
        try{context.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException e){throw new IOException("This storage provider does not allow persistent read access. Choose a local file.",e);}
        if(!prefs.edit().putString("uri_"+id,uri.toString()).putString("name_"+id,name).commit())throw new IOException("Cannot store PSP library entry");
        return true;
    }
    boolean hasGrant(Uri uri){
        for(UriPermission grant:context.getContentResolver().getPersistedUriPermissions())if(grant.isReadPermission()&&grant.getUri().equals(uri))return true;
        return false;
    }
    ArrayList<Game> games(){
        ArrayList<Game> games=new ArrayList<>();
        for(String key:prefs.getAll().keySet())if(key.startsWith("uri_")){
            String id=key.substring(4),value=prefs.getString(key,null);if(value==null)continue;
            games.add(new Game(id,prefs.getString("name_"+id,"PSP game"),Uri.parse(value),prefs.getBoolean("favorite_"+id,false),prefs.getLong("recent_"+id,0)));
        }
        return games;
    }
    void favorite(Game game){prefs.edit().putBoolean("favorite_"+game.id,!game.favorite).apply();}
    void remove(Game game){
        prefs.edit().remove("uri_"+game.id).remove("name_"+game.id).remove("favorite_"+game.id).remove("recent_"+game.id).apply();
        try{context.getContentResolver().releasePersistableUriPermission(game.uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
    }
    ArrayList<Integer> installed(){
        ArrayList<Integer> list=new ArrayList<>();
        for(int i=0;i<PACKAGES.length;i++)try{context.getPackageManager().getActivityInfo(component(i),0);list.add(i);}catch(PackageManager.NameNotFoundException ignored){}
        return list;
    }
    private static ComponentName component(int i){return new ComponentName(PACKAGES[i],"org.ppsspp.ppsspp.PpssppActivity");}
    int preferred(){return prefs.getInt("edition",0);}
    void setPreferred(int i){prefs.edit().putInt("edition",i).apply();}
    Intent launch(Game game,int edition)throws IOException{
        if(!hasGrant(game.uri))throw new IOException("File access expired. Import this file again.");
        // Confirm that the provider still exposes the document.
        try(android.os.ParcelFileDescriptor fd=context.getContentResolver().openFileDescriptor(game.uri,"r")){if(fd==null)throw new IOException("File unavailable");}
        Intent intent=new Intent(Intent.ACTION_VIEW);
        intent.setComponent(component(edition));intent.addCategory(Intent.CATEGORY_DEFAULT);
        intent.setDataAndType(game.uri,"application/octet-stream");
        intent.setClipData(ClipData.newRawUri("PSP game",game.uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra("org.ppsspp.ppsspp.Args","--pause-menu-exit");
        return intent;
    }
    void launched(Game game){prefs.edit().putLong("recent_"+game.id,System.currentTimeMillis()).apply();}
}
