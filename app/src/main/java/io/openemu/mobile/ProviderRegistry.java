package io.openemu.mobile;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Provider selection and cache namespace, separate from emulation. */
final class ProviderRegistry {
    static final String COOL="coolrom",ROMS="romsgames";
    static String defaultId(StorePlatform p){return p==StorePlatform.PSP||p==StorePlatform.PS2?COOL:ROMS;}
    static RomProvider create(String id,StorePlatform p){return ROMS.equals(id)?new RomsGamesProvider(p):new CoolRomProvider(p);}
    static String label(RomProvider p){return ROMS.equals(p.id())?"ROMsGames":"CoolROM";}
    static File cacheFile(File root,RomProvider provider,StorePlatform p){return new File(root,provider.id()+"-"+p.id+"-catalog.html");}
    static void persist(File file,RomProvider p,String html)throws IOException{
        p.parse(html);
        byte[] bytes=html.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>CoolRomProvider.MAX_HTML)throw new IOException("Catalog too large");
        File tmp=File.createTempFile("catalog-",".tmp",file.getParentFile());
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
            if(!tmp.renameTo(file))throw new IOException("Cannot save catalog");
        }finally{if(tmp.exists())tmp.delete();}
    }
}
