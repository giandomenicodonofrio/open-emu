package io.openemu.mobile;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.security.*;
import java.util.*;

/** Persistent document references for the internal PSP player. */
final class PspLinks {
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
        if(PspFormat.extension(name).equals("iso"))IsoDiscIdentity.require(()->context.getContentResolver().openInputStream(uri),IsoDiscIdentity.Kind.PSP);
        if(prefs.contains("uri_"+id)&&hasGrant(uri))return false;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){PspFormat.validate(name,in);}
        try{context.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException e){throw new IOException("This storage provider does not allow persistent read access. Choose a local file.",e);}
        if(!prefs.edit().putString("uri_"+id,uri.toString()).putString("name_"+id,name).commit())throw new IOException("Cannot store PSP library entry");
        return true;
    }
    /** Only remove a previous external link AFTER the same URI has been copied
     * successfully to the PS2 library. Never delete original/owned game bytes. */
    boolean removeExternalMisclassification(Uri uri)throws IOException{
        if(OwnedPspProvider.resolve(context,uri)!=null)return false;
        Game game=find(key(uri));
        if(game==null||!game.uri.equals(uri))return false;
        remove(game);return true;
    }
    boolean addOwned(File source,String title)throws IOException{
        if(!UniversalRomDownload.stored(StorePlatform.PSP,source.getName())||!AuthorizedRomDownload.hash(source).equals(source.getName().substring(0,64)))throw new IOException("PSP download integrity mismatch");
        UniversalRomDownload.screen(StorePlatform.PSP,source,PspFormat.extension(source.getName()));
        Uri uri=OwnedPspProvider.uri(context,source.getName());File dest=OwnedPspProvider.resolve(context,uri);
        if(dest==null)throw new IOException("Invalid private PSP path");
        File dir=dest.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Cannot create PSP storage");
        String id=key(uri);boolean moved=false;
        if(dest.exists()){
            if(!dest.isFile()||!AuthorizedRomDownload.hash(dest).equals(source.getName().substring(0,64)))throw new IOException("Existing PSP image integrity mismatch");
        }else{if(!source.renameTo(dest))throw new IOException("Cannot store PSP image");moved=true;}
        String name=title.replaceAll("[\\p{Cntrl}]"," ").trim();if(name.isEmpty())name=source.getName();
        String ext=PspFormat.extension(source.getName());if(!PspFormat.extension(name).equals(ext))name+="."+ext;
        if(!prefs.edit().putString("uri_"+id,uri.toString()).putString("name_"+id,name).commit()){
            if(moved)dest.renameTo(source);throw new IOException("Cannot register PSP library image");
        }
        if(!moved)source.delete();return true;
    }
    boolean hasGrant(Uri uri){
        File owned=OwnedPspProvider.resolve(context,uri);if(owned!=null)return owned.isFile();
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
    Game find(String id){for(Game game:games())if(game.id.equals(id))return game;return null;}
    boolean contains(Game game){return game!=null&&game.uri.toString().equals(prefs.getString("uri_"+game.id,null));}
    void favorite(Game game){prefs.edit().putBoolean("favorite_"+game.id,!game.favorite).apply();}
    void remove(Game game)throws IOException{
        File owned=OwnedPspProvider.resolve(context,game.uri);
        if(owned!=null&&owned.exists()&&!owned.delete())throw new IOException("Cannot delete the local PSP image");
        if(!prefs.edit().remove("uri_"+game.id).remove("name_"+game.id).remove("favorite_"+game.id).remove("recent_"+game.id).commit())throw new IOException("Cannot remove library entry");
        if(owned!=null)return;
        try{context.getContentResolver().releasePersistableUriPermission(game.uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
    }
    void launched(Game game){prefs.edit().putLong("recent_"+game.id,System.currentTimeMillis()).apply();}
}
