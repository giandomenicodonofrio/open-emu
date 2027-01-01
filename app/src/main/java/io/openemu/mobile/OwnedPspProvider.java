package io.openemu.mobile;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

/** Private same-app, read-only access for the isolated PSP player process. */
public final class OwnedPspProvider extends ContentProvider {
    static Uri uri(Context c,String name){return Uri.parse("content://"+c.getPackageName()+".ownedpsp/"+name);}
    static File resolve(Context c,Uri uri){
        if(uri==null||!"content".equals(uri.getScheme())||
            !(c.getPackageName()+".ownedpsp").equals(uri.getAuthority())||
            uri.getPathSegments().size()!=1||uri.getQuery()!=null||uri.getFragment()!=null)return null;
        String name=uri.getLastPathSegment();
        if(name==null||!name.matches("[0-9a-f]{64}\\.(iso|cso|pbp)"))return null;
        try{
            File root=new File(c.getFilesDir(),"psp-owned").getCanonicalFile();
            File file=new File(root,name);
            return file.getCanonicalFile().equals(file)?file:null;
        }catch(IOException e){return null;}
    }
    @Override public boolean onCreate(){return true;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        File file=resolve(getContext(),uri);
        if(!"r".equals(mode)||file==null||!file.isFile())throw new FileNotFoundException("Unavailable PSP image");
        return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri){return "application/octet-stream";}
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String sort){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
