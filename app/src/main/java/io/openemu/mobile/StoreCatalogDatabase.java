package io.openemu.mobile;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.io.*;
import java.util.*;

/** A bounded, rebuildable local index of observed catalog metadata. No file
 * download URLs or session data are stored here. All calls are worker-side. */
final class StoreCatalogDatabase extends SQLiteOpenHelper {
    private static final String DB="store-catalog-v1.db";
    static final class Hit {
        final String provider,title,artwork,sourceUrl;
        final StorePlatform platform;
        final long seen;
        Hit(String provider,String title,String artwork,String sourceUrl,StorePlatform platform,long seen){
            this.provider=provider;this.title=title;this.artwork=artwork;this.sourceUrl=sourceUrl;this.platform=platform;this.seen=seen;
        }
    }
    StoreCatalogDatabase(Context context){super(context.getApplicationContext(),DB,null,2);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE catalog (provider TEXT NOT NULL, platform TEXT NOT NULL, entry_id TEXT NOT NULL, title TEXT NOT NULL, search_title TEXT NOT NULL, artwork TEXT NOT NULL, source_url TEXT NOT NULL DEFAULT '', seen INTEGER NOT NULL, PRIMARY KEY(provider,platform,entry_id))");
        db.execSQL("CREATE INDEX catalog_title ON catalog(search_title,provider,platform,entry_id)");
        db.execSQL("CREATE INDEX catalog_scope_seen ON catalog(provider,platform,seen,entry_id)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion==1&&newVersion==2){db.execSQL("ALTER TABLE catalog ADD COLUMN source_url TEXT NOT NULL DEFAULT ''");return;}
        throw new IllegalStateException("Unsupported catalog schema");
    }
    void merge(String provider,StorePlatform platform,List<RomProvider.Entry> entries,long seen)throws IOException{
        if(!CatalogIndexPolicy.provider(provider)||entries==null||entries.isEmpty()||entries.size()>CoolRomProvider.MAX_ENTRIES)
            throw new IOException("Invalid catalog page");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(RomProvider.Entry e:entries){
                if(e==null||!platform.name().equals(e.platform)||e.id==null||e.id.isEmpty()||e.id.length()>512||
                    e.title==null||e.title.trim().isEmpty()||e.title.length()>200||e.artworkUrl==null||e.artworkUrl.length()>4096||e.sourceUrl==null||e.sourceUrl.length()>4096)
                    throw new IOException("Invalid catalog entry");
                ContentValues values=new ContentValues();
                values.put("provider",provider);values.put("platform",platform.name());values.put("entry_id",e.id);
                values.put("title",e.title);values.put("search_title",CatalogIndexPolicy.normalize(e.title));
                values.put("artwork",e.artworkUrl);values.put("source_url",e.sourceUrl);values.put("seen",seen);
                // Old HTML snapshots must not replace more recent metadata.
                int changed=db.update("catalog",values,"provider=? AND platform=? AND entry_id=? AND seen<=?",
                    new String[]{provider,platform.name(),e.id,Long.toString(seen)});
                if(changed==0){
                    try(Cursor existing=db.rawQuery("SELECT 1 FROM catalog WHERE provider=? AND platform=? AND entry_id=?",new String[]{provider,platform.name(),e.id})){
                        if(!existing.moveToFirst())db.insertOrThrow("catalog",null,values);
                    }
                }
            }
            db.execSQL("DELETE FROM catalog WHERE provider=? AND platform=? AND entry_id NOT IN (SELECT entry_id FROM catalog WHERE provider=? AND platform=? ORDER BY seen DESC,entry_id ASC LIMIT "+CatalogIndexPolicy.MAX_PER_SCOPE+")",
                new Object[]{provider,platform.name(),provider,platform.name()});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    boolean hasScope(String provider,StorePlatform p){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT 1 FROM catalog WHERE provider=? AND platform=? LIMIT 1",new String[]{provider,p.name()})){return c.moveToFirst();}
    }
    /** Seed previous last-page HTML caches without replacing newer index entries.
     * Each cache is independent: a malformed page does not hide other consoles. */
    int seed(File root){
        int failures=0;
        for(StorePlatform p:StorePlatform.values())for(String id:new String[]{ProviderRegistry.COOL,ProviderRegistry.ROMS}){
            RomProvider provider=ProviderRegistry.create(id,p);File file=ProviderRegistry.cacheFile(root,provider,p);
            if(!file.isFile())continue;
            try{
                if(hasScope(id,p))continue;
                try(InputStream in=new FileInputStream(file)){merge(id,p,provider.parse(CoolRomProvider.read(in)),file.lastModified());}
            }catch(IOException|RuntimeException e){failures++;}
        }
        return failures;
    }
    List<Hit> search(String text,String provider,StorePlatform platform,int offset){
        String q=CatalogIndexPolicy.query(text);
        List<String> conditions=new ArrayList<>(),args=new ArrayList<>();
        if(provider!=null){if(!CatalogIndexPolicy.provider(provider))throw new IllegalArgumentException("Invalid provider");conditions.add("provider=?");args.add(provider);}
        if(platform!=null){conditions.add("platform=?");args.add(platform.name());}
        if(!q.isEmpty())for(String term:q.split(" ")){conditions.add("instr(search_title,?)>0");args.add(term);}
        String where=conditions.isEmpty()?"":(" WHERE "+android.text.TextUtils.join(" AND ",conditions));
        args.add(Integer.toString(CatalogIndexPolicy.PAGE_SIZE+1));args.add(Integer.toString(Math.max(0,offset)));
        String sql="SELECT provider,platform,title,artwork,seen,source_url FROM catalog"+where+
            " ORDER BY search_title,provider,platform,entry_id LIMIT ? OFFSET ?";
        List<Hit> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery(sql,args.toArray(new String[0]))){
            while(c.moveToNext())result.add(new Hit(c.getString(0),c.getString(2),c.getString(3),c.getString(5),StorePlatform.valueOf(c.getString(1)),c.getLong(4)));
        }
        return result;
    }
    static void index(Context c,RomProvider provider,StorePlatform platform,List<RomProvider.Entry> entries,long seen)throws IOException{
        try(StoreCatalogDatabase db=new StoreCatalogDatabase(c)){db.merge(provider.id(),platform,entries,seen);}
        catch(android.database.SQLException e){throw new IOException("Catalog index update failed",e);}
    }
}
