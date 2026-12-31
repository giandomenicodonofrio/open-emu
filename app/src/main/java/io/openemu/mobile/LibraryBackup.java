package io.openemu.mobile;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Versioned, streaming backup format. Only app-owned library paths may be restored. */
final class LibraryBackup {
    static final long TOTAL_LIMIT=8L*1024*1024*1024;
    static final int MAX_ENTRIES=10000, META_LIMIT=4*1024*1024;
    static final String META="preferences.bin", MANIFEST="manifest.bin";
    private static final String HASH="[0-9a-f]{64}";
    private static final String SYSTEM="(?:gb|gbc|gba|nds|nes|snes)";
    interface Progress {void update(int count);}
    interface Validator {void validate(String path,File file)throws IOException;}
    static final class Result {int restored,skipped,preferences,preferencesSkipped;}
    private static final class Digest {
        final long size;final byte[] hash;
        Digest(long size,byte[] hash){this.size=size;this.hash=hash;}
        boolean same(Digest d){return d!=null&&size==d.size&&MessageDigest.isEqual(hash,d.hash);}
    }
    private static MessageDigest sha(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b){s.append(Character.forDigit((v>>>4)&15,16));s.append(Character.forDigit(v&15,16));}return s.toString();}
    private static long limit(String path){
        if(path.equals(META)||path.equals(MANIFEST))return META_LIMIT;
        String[] parts=path.split("/",-1);
        if(parts.length<2||parts.length>3)return -1;
        String kind=parts[0],name=parts[parts.length-1],sys=parts.length==2?"gb":parts[1];
        ConsoleSystem system=null;for(ConsoleSystem s:ConsoleSystem.values())if(s.id.equals(sys))system=s;
        if(system==null||parts.length==3&&system==ConsoleSystem.GAME_BOY)return -1;
        switch(kind){
            case "roms":return system.isStoredRom(name)?128L*1024*1024:-1;
            case "saves":return name.matches(HASH+"(?:[.]previous)?[.]sav")?(system==ConsoleSystem.NINTENDO_DS?8L*1024*1024:256*1024):-1;
            case "states":return name.matches(HASH+"-[0-2][.]state")&&system!=ConsoleSystem.NINTENDO_DS?2*1024*1024+32:-1;
            case "covers":return name.matches(HASH+"[.]jpg")?1024*1024:-1;
            default:return -1;
        }
    }
    private static int preferenceType(String k){
        if(k.startsWith("separated_")&&k.endsWith("_tuning")){
            String base=k.substring(10,k.length()-7);
            return (base.matches("layout_v1_"+SYSTEM+"_(?:portrait|landscape)")||base.matches("layout_game_v1_"+SYSTEM+"_"+HASH+"_(?:portrait|landscape)"))?1:0;
        }
        if(k.startsWith("separated_")&&k.endsWith("_divisions")){
            String snapKey=k.substring(10,k.length()-10);
            return (snapKey.matches("layout_snap_"+SYSTEM)||snapKey.matches("layout_game_snap_v1_"+SYSTEM+"_"+HASH+"_(?:portrait|landscape)"))?3:0;
        }
        if(k.startsWith("separated_")){String original=k.substring(10);if(original.startsWith("layout_v1_")||original.startsWith("layout_game_v1_")||original.startsWith("layout_snap_")||original.startsWith("layout_game_snap_v1_"))return preferenceType(original);return 0;}
        if(k.matches("name_"+HASH)||k.matches("layout_v1_"+SYSTEM+"_(?:portrait|landscape)")||
           k.matches("layout_game_v1_"+SYSTEM+"_"+HASH+"_(?:portrait|landscape)")||
           k.matches("controller_v1_"+SYSTEM+"_.{1,1024}")||k.equals("last")||k.equals("last_system"))return 1;
        if(k.matches("(?:played|recent)_"+SYSTEM+"_"+HASH))return 2;
        if(k.matches("sessions_"+SYSTEM+"_"+HASH)||k.matches("profile_"+SYSTEM+"_(?:theme|size|opacity|filter)")||k.equals("library_sort")||k.equals("display_style_gb"))return 3;
        if(k.matches("favorite_"+SYSTEM+"_"+HASH)||k.matches("profile_"+SYSTEM+"_(?:left|haptics|ab|xy)")||
           k.matches(SYSTEM+"_landscape")||k.matches("hide_controls_"+SYSTEM)||k.matches("layout_snap_"+SYSTEM)||
           k.matches("layout_game_snap_v1_"+SYSTEM+"_"+HASH+"_(?:portrait|landscape)")||k.equals("player_immersive")||k.equals("library_grid")||k.equals("reduce_motion"))return 4;
        return 0;
    }
    private static boolean validPreference(String key,Object value){
        int type=preferenceType(key);
        if(type==1){
            if(!(value instanceof String))return false;
            String s=(String)value;
            if(key.endsWith("_tuning"))return ControlTuning.valid(s);
            if(key.equals("last"))return s.matches(HASH);
            if(key.equals("last_system"))return s.matches(SYSTEM);
            return s.length()<=4096;
        }
        if(type==2)return value instanceof Long&&(Long)value>=0;
        if(type==3){
            if(!(value instanceof Integer))return false;
            int n=(Integer)value;
            if(key.endsWith("_divisions"))return n==0||n==20||n==50||n==100||n==200;
            if(key.startsWith("sessions_"))return n>=0;
            if(key.endsWith("_size"))return n>=80&&n<=125;
            if(key.endsWith("_opacity"))return n>=45&&n<=100;
            if(key.endsWith("_theme"))return n>=0&&n<=3;
            if(key.endsWith("_filter")||key.equals("display_style_gb"))return n>=0&&n<=4;
            return n>=0&&n<=2;
        }
        return type==4&&value instanceof Boolean;
    }
    static Map<String,Object> allowedPreferences(Map<String,?> all){
        Map<String,Object> out=new TreeMap<>();
        for(Map.Entry<String,?> e:all.entrySet())if(validPreference(e.getKey(),e.getValue()))out.put(e.getKey(),e.getValue());
        return out;
    }
    private static byte[] encodePreferences(Map<String,?> all)throws IOException{
        Map<String,Object> map=allowedPreferences(all);
        if(map.size()>MAX_ENTRIES*8)throw new IOException("Too many preferences");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeUTF("OPENEMU-PREFS-1");out.writeInt(map.size());
            for(Map.Entry<String,Object> e:map.entrySet()){
                String k=e.getKey();Object value=e.getValue();int type=preferenceType(k);
                out.writeUTF(k);out.writeByte(type);
                switch(type){case 1:out.writeUTF((String)value);break;case 2:out.writeLong((Long)value);break;case 3:out.writeInt((Integer)value);break;case 4:out.writeBoolean((Boolean)value);break;default:throw new IOException("Invalid preference");}
                if(bytes.size()>META_LIMIT)throw new IOException("Preferences too large");
            }
        }
        return bytes.toByteArray();
    }
    private static Map<String,Object> readPreferences(File f)throws IOException{
        Map<String,Object> map=new TreeMap<>();
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
            if(!in.readUTF().equals("OPENEMU-PREFS-1"))throw new IOException("Unsupported preferences");
            int count=in.readInt();if(count<0||count>MAX_ENTRIES*8)throw new IOException("Invalid preference count");
            for(int i=0;i<count;i++){
                String key=in.readUTF();int type=in.readUnsignedByte();Object value;
                switch(type){case 1:value=in.readUTF();break;case 2:value=in.readLong();break;case 3:value=in.readInt();break;case 4:value=in.readBoolean();break;default:throw new IOException("Unknown preference type");}
                if(type!=preferenceType(key)||!validPreference(key,value)||map.put(key,value)!=null)throw new IOException("Invalid preference entry");
            }
            if(in.read()!=-1)throw new IOException("Extra preference data");
        }
        return map;
    }
    private static Digest copy(InputStream in,OutputStream out,long max)throws IOException{
        MessageDigest sha=sha();byte[] buffer=new byte[65536];long n=0;int count;
        while((count=in.read(buffer))!=-1){if(count==0)continue;n+=count;if(n>max)throw new IOException("Backup size limit exceeded");sha.update(buffer,0,count);out.write(buffer,0,count);}
        return new Digest(n,sha.digest());
    }
    private static TreeMap<String,File> collect(File root,boolean roms)throws IOException{
        TreeMap<String,File> files=new TreeMap<>();
        for(String kind:new String[]{"roms","saves","states","covers"}){
            if(!roms&&kind.equals("roms"))continue;
            for(ConsoleSystem system:ConsoleSystem.values()){
                String prefix=kind+"/"+(system==ConsoleSystem.GAME_BOY?"":system.id+"/");
                File folder=new File(root,prefix);if(!folder.exists())continue;
                File[] children=folder.listFiles();if(children==null)throw new IOException("Cannot read "+prefix);
                for(File file:children){
                    String path=prefix+file.getName();
                    if(file.isFile()&&limit(path)>=0)files.put(path,file);
                    // Do not silently omit interrupted AtomicFile writes.
                    if(file.isFile()&&(path.endsWith(".bak")||path.endsWith(".new"))&&limit(path.substring(0,path.length()-4))>=0)
                        throw new IOException("Unfinished file write: "+path);
                }
            }
        }
        return files;
    }
    private static byte[] manifest(Map<String,Digest> records)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeUTF("OPENEMU-BACKUP-1");out.writeInt(records.size());
            for(Map.Entry<String,Digest> e:records.entrySet()){out.writeUTF(e.getKey());out.writeLong(e.getValue().size);out.write(e.getValue().hash);}
        }
        if(bytes.size()>META_LIMIT)throw new IOException("Manifest too large");
        return bytes.toByteArray();
    }
    static int exportArchive(File root,Map<String,?> prefs,boolean roms,OutputStream output,Progress progress)throws IOException{
        TreeMap<String,File> files=collect(root,roms);
        if(files.size()+2>MAX_ENTRIES)throw new IOException("Too many backup files");
        byte[] metadata=encodePreferences(prefs);long total=metadata.length;
        for(Map.Entry<String,File> e:files.entrySet()){
            long n=e.getValue().length();if(n<=0||n>limit(e.getKey())||n>TOTAL_LIMIT-total)throw new IOException("Invalid backup file size: "+e.getKey());total+=n;
        }
        TreeMap<String,Digest> records=new TreeMap<>();int done=0;long written=0;
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(output))){
            zip.setLevel(1);
            for(Map.Entry<String,File> e:files.entrySet()){
                String path=e.getKey();zip.putNextEntry(new ZipEntry(path));
                Digest d;try(InputStream in=new FileInputStream(e.getValue())){d=copy(in,zip,Math.min(limit(path),TOTAL_LIMIT-written));}
                if(d.size<=0)throw new IOException("Empty backup file: "+path);
                written+=d.size;records.put(path,d);zip.closeEntry();if(progress!=null)progress.update(++done);
            }
            zip.putNextEntry(new ZipEntry(META));records.put(META,copy(new ByteArrayInputStream(metadata),zip,Math.min(META_LIMIT,TOTAL_LIMIT-written)));zip.closeEntry();
            byte[] index=manifest(records);zip.putNextEntry(new ZipEntry(MANIFEST));zip.write(index);zip.closeEntry();zip.finish();
        }
        return files.size();
    }
    private static void verifyManifest(File manifest,Map<String,Digest> records)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(manifest)))){
            if(!in.readUTF().equals("OPENEMU-BACKUP-1"))throw new IOException("Unsupported backup version");
            int n=in.readInt();if(n!=records.size())throw new IOException("Incomplete backup");
            HashSet<String> seen=new HashSet<>();
            for(int i=0;i<n;i++){
                String path=in.readUTF();long size=in.readLong();byte[] hash=new byte[32];in.readFully(hash);
                if(!seen.add(path)||!new Digest(size,hash).same(records.get(path)))throw new IOException("Backup integrity check failed");
            }
            if(in.read()!=-1)throw new IOException("Extra manifest data");
        }
    }
    private static void validateFile(String path,File file,Digest digest)throws IOException{
        if(digest.size<=0)throw new IOException("Empty file: "+path);
        String name=fileName(path);
        if(path.startsWith("roms/")){
            if(!hex(digest.hash).equals(name.substring(0,64)))throw new IOException("ROM hash mismatch");
            if(path.startsWith("roms/")&&path.split("/").length==2){
                if(file.length()>8*1024*1024)throw new IOException("Invalid legacy ROM");
                byte[] bytes=new byte[(int)file.length()];
                try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(bytes);}
                RomHeader.validateLegacyDmg(bytes);
            }else{
                ConsoleSystem system=RomHeader.detectFile(file);
                if(!path.equals("roms/"+system.id+"/"+name)||!system.isStoredRom(name))throw new IOException("ROM system mismatch");
            }
        }else if(path.startsWith("states/")){
            MessageDigest state=sha();state.update(name.substring(0,64).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
                byte[] expected=new byte[32];in.readFully(expected);byte[] b=new byte[65536];int n;long size=0;
                while((n=in.read(b))!=-1){state.update(b,0,n);size+=n;}
                if(size==0||!MessageDigest.isEqual(expected,state.digest()))throw new IOException("Save state checksum mismatch");
            }
        }
    }
    private static String fileName(String path){return path.substring(path.lastIndexOf('/')+1);}
    static final class Staged implements Closeable {
        private final File directory;
        private final TreeMap<String,File> files;
        final Map<String,Object> preferences;
        private final ArrayList<File> installed=new ArrayList<>();
        Staged(File dir,TreeMap<String,File> files,Map<String,Object> prefs){directory=dir;this.files=files;preferences=prefs;}
        int count(){return files.size();}
        Result install(File root)throws IOException{
            Result r=new Result();
            try{
                for(Map.Entry<String,File> e:files.entrySet()){
                    File dst=new File(root,e.getKey());
                    if(dst.exists()||new File(dst.getPath()+".bak").exists()||new File(dst.getPath()+".new").exists()){r.skipped++;continue;}
                    File parent=dst.getParentFile();
                    if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create library folder");
                    if(!e.getValue().renameTo(dst))throw new IOException("Cannot restore "+e.getKey());
                    installed.add(dst);r.restored++;
                }
                return r;
            }catch(IOException failure){rollback();throw failure;}
        }
        void rollback(){for(File file:installed)file.delete();installed.clear();}
        void closeDirectory(){File[] children=directory.listFiles();if(children!=null)for(File file:children)file.delete();directory.delete();}
        public void close(){closeDirectory();}
    }
    static Staged stage(InputStream input,File staging,Validator validator,Progress progress)throws IOException{
        if(input==null)throw new IOException("Cannot open backup");
        if(!staging.isDirectory()&&!staging.mkdirs())throw new IOException("Cannot create staging folder");
        File dir=File.createTempFile("restore-",".tmp",staging);
        if(!dir.delete()||!dir.mkdir())throw new IOException("Cannot create restore directory");
        TreeMap<String,File> files=new TreeMap<>();TreeMap<String,Digest> records=new TreeMap<>();
        File prefs=null,index=null;boolean success=false;int count=0;long total=0;
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input))){
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null){
                String path=entry.getName();long max=limit(path);
                if(++count>MAX_ENTRIES||index!=null||entry.isDirectory()||max<0||records.containsKey(path))throw new IOException("Invalid backup entry: "+path);
                File file=new File(dir,Integer.toString(count));Digest digest;
                try(OutputStream out=new FileOutputStream(file)){digest=copy(zip,out,Math.min(max,TOTAL_LIMIT-total));}
                zip.closeEntry();total+=digest.size;
                if(path.equals(MANIFEST)){index=file;continue;}
                records.put(path,digest);
                if(path.equals(META))prefs=file;
                else{
                    validateFile(path,file,digest);
                    if(validator!=null)validator.validate(path,file);
                    files.put(path,file);
                }
                if(progress!=null)progress.update(count);
            }
            if(index==null||prefs==null)throw new IOException("Incomplete Open Emu backup");
            verifyManifest(index,records);
            Map<String,Object> values=readPreferences(prefs);
            success=true;return new Staged(dir,files,values);
        }finally{
            if(!success){File[] children=dir.listFiles();if(children!=null)for(File file:children)file.delete();dir.delete();}
        }
    }
}
